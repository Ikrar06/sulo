package dev.ikrar.sulo.core.sipakamase

import dev.ikrar.sulo.core.calendar.AcademicEvent
import dev.ikrar.sulo.core.calendar.EventCategory
import dev.ikrar.sulo.core.mkpk.MkpkNotice
import dev.ikrar.sulo.core.mkpk.MkpkNoticeKind
import dev.ikrar.sulo.core.mkpk.readMkpkTranscript
import dev.ikrar.sulo.core.mkpk.runMkpkNotices
import dev.ikrar.sulo.core.neosia.CAPTURE_TYPE
import dev.ikrar.sulo.core.neosia.NeosiaInbox
import dev.ikrar.sulo.core.neosia.NeosiaModule
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.platform.HttpClient
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.remote.SipakamaseSwitches
import dev.ikrar.sulo.core.request.TestClock
import dev.ikrar.sulo.core.secret.SecretKeeper
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.MemoryVault
import dev.ikrar.sulo.core.support.NAMES
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.text
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

private const val NOW = 1_800_000_000L

class SipakamaseReadsTest {
    private val pages = coreVectors("sipakamase").getValue("bases")
    private val store = MemoryStore(mapOf("global:currentUser" to "5"))
    private val clock = TestClock(NOW)
    private val turn = StoreTurn()
    private val module = SipakamaseModule(store, clock, turn)
    private var asked = 0
    private var whileAsking: suspend () -> Unit = {}
    private var changes: (String) -> String = { it }

    private val site = object : HttpClient {
        override suspend fun send(request: HttpRequest): HttpReply {
            asked += 1
            whileAsking()
            val fragment = Fragment.entries.single { it.url == request.url }
            return HttpReply(HttpReplyKind.ANSWER, 200, body = changes(pages[fragment.name.lowercase()].text))
        }
    }
    private val reads = SipakamaseReads(Scheduler(site, store, clock, { 1.0 }), store, clock, turn)

    @Test
    fun nothingSecretIsKept() = runBlocking<Unit> {
        module.connect()
        assertEquals(5, reads.refresh().pages)
        val stored = store.data.filterKeys { it.startsWith(SIPAKAMASE_DATA_PREFIX) }.values.joinToString()
        for (secret in listOf("90.00", "84.25", "88.50", "Dosen Pendamping", "hx-get", "/caktifitas", "MTA.", "http")) assertFalse(secret in stored, secret)
        assertTrue("Lomba Esai Lingkungan Kampus" in stored)
    }

    @Test
    fun anAnswerThatComesAfterDisconnectingIsDropped() = runBlocking<Unit> {
        module.connect()
        whileAsking = { module.disconnect(SecretKeeper(MemoryVault())) }
        reads.refresh()
        assertEquals(emptyList(), store.keys(SIPAKAMASE_DATA_PREFIX))
        assertEquals(Connection.OFF, readConnection(store))
    }

    @Test
    fun anAnswerForAnotherAccountIsDropped() = runBlocking<Unit> {
        module.connect()
        whileAsking = { store.set("global:currentUser", "6") }
        reads.refresh()
        assertEquals(SipakamaseData.EMPTY, readSipakamaseData(store))
    }

    @Test
    fun nothingIsAskedWhileAnotherAccountWaits() = runBlocking<Unit> {
        module.connect()
        reads.refresh()
        asked = 0
        clock.now += 86_400
        assertNotNull(readKeepPlan(store, clock))
        store.set("global:accountPending", """{"userId":6,"detectedAt":1,"lastCheckAt":1,"deferredAt":null}""")
        assertEquals(KeepWait.OFF, reads.keep().wait)
        assertEquals(RefreshKind.OFF, reads.refresh().kind)
        assertNull(readKeepPlan(store, clock))
        assertEquals(0, asked)
    }

    @Test
    fun aTableThatReadsDifferentlyIsNoLoginPage() {
        val table = pages["running"].text.replace("<td>1</td>", "")
        assertEquals(ReadKind.CHANGED, readPage(Fragment.RUNNING, "$table<input type=password>").kind)
        assertEquals(ReadKind.LOGIN, readPage(Fragment.RUNNING, "<p>Masuk</p><input type=password>").kind)
    }

    @Test
    fun aDashMeansNothingIsThere() {
        val running = assertNotNull(readPage(Fragment.RUNNING, pages["running"].text.replace("<td>- </td>", "<td>–</td>")).parts.running)
        assertEquals(listOf<Boolean?>(false, true), running.map { it.hasCompanion })
        val claim = readPage(Fragment.CLAIM, pages["claim"].text.replace("<td>Belum</td>", "<td>-</td>")).parts.claim
        assertEquals(listOf<Boolean?>(true, false), claim?.passed?.map { it.inNeosia })
    }

    @Test
    fun whatIsUnknownIsStillWaitedFor() {
        fun data(inNeosia: Boolean?) = SipakamaseData.EMPTY.copy(parts = SipakamaseParts(running = emptyList(), claim = Claim(listOf(ClaimCourse(null, "X", 2.0, inNeosia)), emptyList())))
        assertEquals(listOf(true, true, false), listOf(null, false, true).map { data(it).isWaiting })
        val kept = ConnectionState.entries.filter { Connection(it, 0, null).isKept }
        assertEquals(listOf(ConnectionState.LIVE, ConnectionState.BROKEN), kept)
    }

    @Test
    fun theTenthReadOfADayIsTheLast() {
        val live = Connection(ConnectionState.LIVE, 0, null)
        val switches = SipakamaseSwitches(enabled = true, keep = true, keepIntervalMinutes = 180)
        fun wait(count: Int, today: String = "d") = keepWait(KeeperState(0, "d", count, null, null), live, switches, NOW, today)
        assertNull(wait(9))
        assertEquals(KeepWait.DAILY_MAX, wait(10))
        assertNull(wait(10, today = "e"))
    }

    @Test
    fun dataOfAnotherVersionIsNotRead() = runBlocking<Unit> {
        module.connect()
        reads.refresh()
        assertNotNull(readSipakamaseData(store).parts.running)
        store.set("sipakamase:data", store.data.getValue("sipakamase:data").replace("\"v\":1", "\"v\":2"))
        assertEquals(SipakamaseData.EMPTY, readSipakamaseData(store))
    }

    @Test
    fun onlyTheNewestNewsWaits() = runBlocking<Unit> {
        writeNews(store, List(25) { StatusNews("$it", "", "", 1) })
        assertEquals((5..24).map { "$it" }, readNews(store).map { it.name })
    }

    @Test
    fun theWorkerTakesTurnsWithTheApp() {
        fun plan(interval: Int = 180, next: Int = 0, used: Int = 0, last: Long = 0) = KeepPlan(interval, next, used, "d", last)
        assertNull(workerRead(null, true, WorkerKeep(), 1000, "d"))
        assertNull(workerRead(plan(), false, WorkerKeep(), 1000, "d"))
        assertNull(workerRead(plan(interval = 60), true, WorkerKeep(), 1000, "d"), "never faster than three hours, whatever the plan says")
        val soon = plan(last = 10_000)
        assertNull(workerRead(soon, true, WorkerKeep(), 10_000 + 10_499, "d"))
        assertEquals(Fragment.RUNNING, workerRead(soon, true, WorkerKeep(), 10_000 + 10_500, "d"))
        assertNull(workerRead(soon, true, WorkerKeep(lastAt = 20_000), 10_000 + 10_800, "d"))

        val busy = plan(next = 3, used = 6)
        assertEquals(Fragment.CLAIM, workerRead(busy, true, WorkerKeep(), 1, "d"))
        val after = afterWorkerRead(busy, WorkerKeep(), Fragment.CLAIM, ReadKind.OK, 1, "d")
        assertEquals(Fragment.CONVERSIONS, workerRead(busy, true, after.copy(lastAt = 0), 1, "d"))
        assertNull(workerRead(busy, true, WorkerKeep(date = "d", count = 4), 1, "d"))
        assertEquals(Fragment.CLAIM, workerRead(busy, true, WorkerKeep(date = "d", count = 4), 1, "e"), "a new day")
        assertEquals(Fragment.RUNNING, workerRead(plan(next = 5), true, WorkerKeep(), 1, "d"))
    }

    @Test
    fun theWorkerRemembersOnlyWhatAnAnswerMeant() {
        val plan = KeepPlan(180, 0, 0, "d", 0)
        val before = WorkerKeep(date = "d", count = 2, loginAt = 5, okAt = 9)
        fun after(answer: ReadKind) = afterWorkerRead(plan, before, Fragment.CONVERSIONS, answer, 77, "d")
        assertEquals(77L to 9L, after(ReadKind.LOGIN).run { loginAt to okAt })
        assertEquals(5L to 77L, after(ReadKind.OK).run { loginAt to okAt })
        assertEquals(5L to 77L, after(ReadKind.CHANGED).run { loginAt to okAt })
        assertEquals(5L to 9L, after(ReadKind.FAILED).run { loginAt to okAt })
        assertEquals(3, after(ReadKind.FAILED).count)
        assertEquals(1, afterWorkerRead(plan, before, Fragment.CLAIM, ReadKind.OK, 77, "e").count)

        fun answer(status: Int, body: String = "") = sipakamaseAnswer(Fragment.RUNNING, HttpReply(HttpReplyKind.ANSWER, status, body = body))
        assertEquals(ReadKind.OK, answer(200, pages["running"].text))
        assertEquals(ReadKind.LOGIN, answer(200, pages["login"].text))
        assertEquals(ReadKind.LOGIN, answer(302))
        assertEquals(ReadKind.CHANGED, answer(200, pages["running"].text + " ".repeat(512 * 1024)))
        assertEquals(ReadKind.FAILED, answer(500))
        assertEquals(ReadKind.FAILED, sipakamaseAnswer(Fragment.RUNNING, HttpReply(HttpReplyKind.TIMEOUT)))
    }

    @Test
    fun onlyTheCookiesAgeIsRead() = runBlocking<Unit> {
        assertNull(cookieLife(listOf("other=1; Max-Age=5"), 3))
        assertEquals(CookieLife(false, null, 3), cookieLife(listOf("other=1", " session=expires=x; Path=/; HttpOnly"), 3))
        val life = assertNotNull(cookieLife(listOf("session=abc; Expires=Wed; MAX-AGE= 60"), 3))
        assertEquals(CookieLife(true, 60, 3), life)
        reads.noteCookie(life)
        assertNull(readSipakamaseSessionLog(store).cookie, "not connected")
        module.connect()
        reads.noteCookie(life)
        assertEquals(life, readSipakamaseSessionLog(store).cookie)
    }

    @Test
    fun aChangedStatusIsToldOnceAndWaitsForTheQuietHours() = runBlocking<Unit> {
        module.connect()
        reads.refresh()
        val told = mutableListOf<MkpkNotice>()
        suspend fun run(events: List<AcademicEvent> = emptyList()) = runMkpkNotices(store, turn, clock, events, NAMES) { told += it }
        assertEquals(0, run(), "the first read is no news")
        changes = { it.replace("Terlaksana<br>", "Selesai<br>") }
        clock.now += 600
        reads.refresh()
        store.set("global:prefs", """{"reminders":{"quiet":{"enabled":true,"startMin":0,"endMin":1439}}}""")
        assertEquals(0, run())
        store.set("global:prefs", "{}")
        assertEquals(1, run())
        assertEquals(listOf(Triple(MkpkNoticeKind.STATUS_CHANGED, "Lomba Esai Lingkungan Kampus", "Selesai")), told.map { Triple(it.kind, it.name, it.status) })
        assertEquals(0, run())

        changes = { it }
        clock.now += 600
        reads.refresh()
        store.set("global:prefs", """{"mkpkReminders":false}""")
        assertEquals(0, run())
        store.set("global:prefs", "{}")
        assertEquals(0, run(), "what nobody wanted to hear does not wait")
    }

    @Test
    fun aCourseOutsideTheKrsIsToldOnceForAWindow() = runBlocking<Unit> {
        module.connect()
        changes = { it.replace("Kepemimpinan Inovatif (2)", "Empati Sosial (2)") }
        reads.refresh()
        val window = AcademicEvent(id = "krs", category = EventCategory.KRS, title = "", start = "2027-01-10", end = "2027-01-20")
        val told = mutableListOf<MkpkNotice>()
        assertEquals(0, runMkpkNotices(store, turn, clock, listOf(window), NAMES) { error("no permission") })
        assertEquals(0, runMkpkNotices(store, turn, clock, listOf(window), NAMES) { told += it }, "noted before it was shown")
        store.remove(listOf("sipakamase:noticeSent"))
        assertEquals(1, runMkpkNotices(store, turn, clock, listOf(window), NAMES) { told += it })
        assertEquals("c:2027-01-10:Empati Sosial", told.single().key)
    }

    @Test
    fun theTranscriptLeavesASummaryWithoutGrades() = runBlocking<Unit> {
        NeosiaModule(store, clock, turn).connect()
        val row = """{"id_semester":1,"kode_mata_kuliah":"23U02130102","nama_mata_kuliah":"X","sks":2,"nilai_huruf":"A-","is_used":true}"""
        val message = """{"type":"$CAPTURE_TYPE","v":2,"endpoint":"getTranskripMahasiswa","status":"ok","at":1,"data":{"transkrip":[$row]}}"""
        assertEquals(1, NeosiaInbox(store, clock, turn).take(listOf(message)).size)
        val key = "neosia:mkpk:transcript"
        assertFalse("A-" in store.data.getValue(key))
        val summary = assertNotNull(readMkpkTranscript(store))
        assertEquals(listOf("23U02130102"), summary.passed.map { it.code })
        store.remove(listOf(key))
        assertEquals(summary, readMkpkTranscript(store), "made again from the transcript")
        assertTrue(key in store.data)
        NeosiaModule(store, clock, turn).disconnect(SecretKeeper(MemoryVault()))
        assertNull(readMkpkTranscript(store))
    }

    @Test
    fun theInviteRemembersNantiSaja() = runBlocking<Unit> {
        assertNull(readSipakamaseInvite(store))
        dismissSipakamaseInvite(store, NOW)
        assertEquals(NOW, readSipakamaseInvite(store))
    }
}
