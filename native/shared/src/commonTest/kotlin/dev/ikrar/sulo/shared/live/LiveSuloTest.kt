package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.check.PhoneState
import dev.ikrar.sulo.core.courses.parseCourseName
import dev.ikrar.sulo.core.model.Change
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.model.ChangeLogEntry
import dev.ikrar.sulo.core.model.CourseRecord
import dev.ikrar.sulo.core.neosia.NeosiaPage
import dev.ikrar.sulo.core.platform.FileFolder
import dev.ikrar.sulo.core.platform.FileShelf
import dev.ikrar.sulo.core.platform.HttpClient
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.prefs.AppChoices
import dev.ikrar.sulo.core.prefs.changeAppChoices
import dev.ikrar.sulo.core.prefs.readPrefs
import dev.ikrar.sulo.core.presensi.ScanAnswer
import dev.ikrar.sulo.core.presensi.ScanResult
import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.secret.SecretSlot
import dev.ikrar.sulo.core.secret.SecretVault
import dev.ikrar.sulo.core.signin.NeosiaClient
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.UserEdits
import dev.ikrar.sulo.core.tasks.OwnTask
import dev.ikrar.sulo.core.tasks.of
import dev.ikrar.sulo.core.time.Clock
import dev.ikrar.sulo.shared.CalendarFilter
import dev.ikrar.sulo.shared.DoorAnswer
import dev.ikrar.sulo.shared.GradeCover
import dev.ikrar.sulo.shared.NewsShow
import dev.ikrar.sulo.shared.NewsStore
import dev.ikrar.sulo.shared.SampleStart
import dev.ikrar.sulo.shared.ScanSheetKind
import dev.ikrar.sulo.shared.StudyShow
import dev.ikrar.sulo.shared.StudyStore
import dev.ikrar.sulo.shared.Account
import dev.ikrar.sulo.core.notify.ChannelKind
import dev.ikrar.sulo.shared.AutoStep
import dev.ikrar.sulo.shared.AccountStatus
import dev.ikrar.sulo.shared.NewsCategory
import dev.ikrar.sulo.shared.PhoneKind
import dev.ikrar.sulo.shared.SuloStores
import dev.ikrar.sulo.shared.ThemeChoice
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.TimeZone
import dev.ikrar.sulo.shared.WelcomeLook

private const val NOW = 1_795_000_000L

/** Without a single event, but one the core takes. */
private const val CALENDAR =
    """{"skema":1,"tahun_ajaran":"2026/2027","revisi":1,"diperbarui":"2026-07-01","diverifikasi_pada":"2026-07-01","berlaku_mulai":"2026-07-01","berlaku_sampai":"2027-06-30","zona_waktu":"Asia/Makassar","sumber":{"judul":"Contoh","sk":"1/CONTOH/2026","pdf_url":"https://contoh.test/a.pdf","pdf_sha256":"0000000000000000000000000000000000000000000000000000000000000000","halaman_url":"https://contoh.test/","ics_diunduh_pada":"2026-07-01"},"kegiatan":[],"libur_nasional":[],"pekan":{"awal":null,"akhir":null}}"""

/** The phone's storage, which can be slow or full. */
private class Shelf(user: String? = "7") : KeyValueStore {
    private val all = mutableMapOf<String, String>().apply { user?.let { put("global:currentUser", it) } }
    var isFull = false
    var hold: CompletableDeferred<Unit>? = null
    var reading: CompletableDeferred<Unit>? = null
    override suspend fun get(key: String): String? {
        val value = all[key]
        // The last thing read about the tasks, so all of them are in hand by then.
        if (key == "u:7:sync") reading?.await()
        return value
    }

    /** Every check begins with a note that Sulo is open. */
    var checks = 0
    override suspend fun set(key: String, value: String) {
        if (key == "global:lastOpenedAt") checks += 1
        hold?.await()
        check(!isFull) { "full" }
        all[key] = value
    }
    override suspend fun remove(keys: List<String>) { all -= keys.toSet() }
    override suspend fun keys(prefix: String): List<String> = all.keys.filter { it.startsWith(prefix) }
}

private object NoFiles : FileShelf {
    override suspend fun read(folder: FileFolder, name: String): ByteArray? = null
    override suspend fun names(folder: FileFolder): List<String> = emptyList()
    override suspend fun remove(folder: FileFolder, names: List<String>) = Unit
}

private object NoVault : SecretVault {
    override suspend fun read(slot: SecretSlot): Secret? = null
    override suspend fun write(slot: SecretSlot, secret: Secret) = Unit
    override suspend fun remove(slots: List<SecretSlot>) = Unit
}

private class Sessions : SiteSessions {
    var isForgotten = false
    override suspend fun sesskey(): String? = null
    override suspend fun keepSesskey(sesskey: Secret) = Unit
    var isSikolaForgotten = false
    var isStuck = false
    override suspend fun forgetSikola() {
        check(!isStuck) { "stuck" }
        isSikolaForgotten = true
    }
    var isNeosiaForgotten = false
    var isSipakamaseForgotten = false
    override suspend fun forgetNeosia() { isNeosiaForgotten = true }
    override suspend fun forgetSipakamase() { isSipakamaseForgotten = true }
    override suspend fun forgetAll() { isForgotten = true }
}

/** A phone without a network, so nothing here depends on what a site answers. */
@OptIn(ExperimentalCoroutinesApi::class)
class LiveSuloTest {
    private val store = Shelf()
    private val sessions = Sessions()

    /** Requests to a campus site; Sulo's own public files do not count. */
    private var sent = 0
    private var beforeAnswer: suspend () -> Unit = {}
    private var time = NOW

    private fun TestScope.sulo(store: KeyValueStore = this@LiveSuloTest.store, client: NeosiaClient = NeosiaClient("2", Secret("JEBAKAN-klien"))) = LiveSulo(
        PhoneParts(
            http = object : HttpClient {
                override suspend fun send(request: HttpRequest): HttpReply {
                    if ("unhas.ac.id" in request.url) sent += 1
                    beforeAnswer()
                    return HttpReply(HttpReplyKind.NETWORK_ERROR)
                }
            },
            store = store, vault = NoVault, files = NoFiles, sessions = sessions,
            clock = object : Clock {
                override fun nowSeconds(): Long = time
                override fun timeZone(): String = "UTC"
            },
            random = { ByteArray(it) { index -> index.toByte() } },
            calendar = CALENDAR, neosia = client, versionCode = 1,
        ),
        backgroundScope, TimeZone.UTC,
    )

    @AfterTest
    fun tidy() = Dispatchers.resetMain()

    private suspend fun keepOne() {
        UserEdits(store, StoreTurn()).ownTasks { listOf(OwnTask(-5, "Baca bab 3", courseId = null, dueAt = NOW + 90_000, createdAt = NOW)) }
    }

    private class Board : NoticeBoard {
        override var isOpen = false
        val shown = mutableListOf<PhoneNotice>()
        val woken = mutableListOf<Long?>()
        override suspend fun show(notice: PhoneNotice) { shown += notice }
        override fun wakeAt(at: Long?) { woken += at }
        override fun remove(isOver: (id: String) -> Boolean) { shown.removeAll { isOver(it.id) } }
    }

    private suspend fun keepDue(inSeconds: Long) {
        UserEdits(store, StoreTurn()).ownTasks { listOf(OwnTask(-5, "Baca bab 3", courseId = null, dueAt = NOW + inSeconds, createdAt = NOW - 90_000)) }
    }

    @Test
    fun theNextReminderIsWaitedForAndSaidInTime() = runTest {
        keepDue(4 * 3_600L)
        val sulo = sulo()
        val board = Board().also { sulo.board = it }
        sulo.remind()
        val at = board.woken.last()
        assertTrue(at != null && at > NOW && at < NOW + 4 * 3_600L, "waits until $at")
        assertEquals(0, sent)
    }

    @Test
    fun aTickOnTheNotificationIsKeptAndTakesItAway() = runTest {
        keepDue(3 * 3_600L)
        val sulo = sulo()
        val board = Board().also { sulo.board = it }
        sulo.remind()
        val said = PhoneNotice("task|-5|x", ChannelKind.DUE, "Tenggat", emptyList(), taskId = "-5")
        board.shown += said
        sulo.snoozeTask(-5)
        assertEquals(NOW + 3_600, sulo.tasks.find("-5")?.snoozedUntil)
        assertTrue(said in board.shown)
        sulo.tickTask(-5)
        assertEquals(true, sulo.tasks.find("-5")?.done)
        assertEquals(emptyList(), board.shown)
        assertEquals(0, sent)
    }

    @Test
    fun aLaterReminderTakesThePlaceOfTheEarlier() = runTest {
        keepDue(3 * 3_600L)
        val sulo = sulo()
        val board = Board().also { sulo.board = it }
        sulo.remind()
        // Snoozed until a moment ago, so it is due again now.
        board.shown += PhoneNotice("task|-5|t:-5:4320:1", ChannelKind.DUE, "Lama", emptyList(), taskId = "-5")
        UserEdits(store, StoreTurn()).taskState { mapOf("-5" to it.of(-5).copy(snoozedUntil = NOW - 60)) }
        sulo.remind()
        assertEquals(1, board.shown.count { it.taskId == "-5" })
        assertTrue(board.shown.none { it.title == "Lama" })
    }

    @Test
    fun nothingIsLeftOfWhoeverLeft() = runTest {
        keepDue(3 * 3_600L)
        val sulo = sulo()
        val board = Board().also { sulo.board = it }
        board.shown += PhoneNotice("task|-5|x", ChannelKind.DUE, "Tenggat", emptyList(), taskId = "-5")
        assertTrue(sulo.wipe(stopSchedules = {}, clearNotifications = {}))
        runCurrent()
        assertEquals(emptyList(), board.shown)
        assertNull(board.woken.last())
    }

    /** An iPhone: given everything ahead, never woken. */
    private class Ahead(private val board: Board = Board(), var takes: Boolean = true) : PlanningBoard, NoticeBoard by board {
        val shown get() = board.shown
        var planned = emptyList<PlannedNotice>()
        override suspend fun plan(notices: List<PlannedNotice>): Boolean {
            planned = if (takes) notices else emptyList()
            return takes
        }
        fun tasks() = planned.filter { it.notice.taskId == "-5" }
    }

    @Test
    fun aPhoneThatIsNeverWokenKnowsAllThatComes() = runTest {
        keepDue(2 * 86_400L)
        val sulo = sulo()
        val board = Ahead().also { sulo.board = it }
        sulo.remind()
        val times = board.tasks().map { it.at }
        assertTrue(times.size >= 2, "only $times")
        assertEquals(times.sorted(), times)
        assertTrue(times.all { it > NOW && it < NOW + 2 * 86_400L })
        // Only thought through: nothing counts as told before its time has come.
        time = NOW + 60
        sulo.remind()
        assertEquals(times, board.tasks().map { it.at })
        assertEquals(0, sent)
    }

    @Test
    fun whatThePhoneSaidItselfIsNotSaidAgain() = runTest {
        keepDue(2 * 86_400L)
        val sulo = sulo()
        val board = Ahead().also { sulo.board = it }
        sulo.remind()
        val (first, second) = board.tasks().map { it.at }
        board.shown.clear()
        time = first + 600
        sulo.remind()
        assertEquals(emptyList(), board.shown.filter { it.taskId == "-5" }.map { it.id })
        assertEquals(second, board.tasks().first().at)
    }

    @Test
    fun whatThePhoneRefusedIsStillSaidLater() = runTest {
        keepDue(2 * 86_400L)
        val sulo = sulo()
        val board = Ahead(takes = false).also { sulo.board = it }
        sulo.remind()
        val at = board.also { it.takes = true }.let { sulo.remind(); it.tasks().first().at }
        board.takes = false
        sulo.remind()
        board.shown.clear()
        time = at + 600
        sulo.remind()
        assertEquals(1, board.shown.count { it.taskId == "-5" })
    }

    @Test
    fun aTaskThatIsDoneIsTakenOutOfWhatComes() = runTest {
        keepDue(2 * 86_400L)
        val sulo = sulo()
        val board = Ahead().also { sulo.board = it }
        sulo.remind()
        assertTrue(board.tasks().isNotEmpty())
        sulo.tickTask(-5)
        assertEquals(emptyList(), board.tasks().map { it.at })
    }

    @Test
    fun nothingComesAnyMoreAfterSigningOut() = runTest {
        keepDue(2 * 86_400L)
        val sulo = sulo()
        val board = Ahead().also { sulo.board = it }
        sulo.remind()
        assertTrue(sulo.wipe(stopSchedules = {}, clearNotifications = {}))
        runCurrent()
        assertEquals(emptyList(), board.planned)
        assertNull(store.get("global:noticePlan"))
    }

    private suspend fun allowScan(isOn: Boolean) = store.set(
        "global:remoteConfig",
        """{"enabled":true,"minIntervalMinutes":180,"message":"","fetchedAt":$NOW,"mobile":{"attendanceScan":{"enabled":true}},"write":{"attendance":{"enabled":$isOn}}}""",
    )

    @Test
    fun scanningIsThereOnlyWhenBothSwitchesAreOn() = runTest {
        for (isOn in listOf(true, false)) {
            allowScan(isOn)
            val sulo = sulo()
            sulo.start()
            assertEquals(isOn, sulo.courses.current().scanOn)
        }
    }

    @Test
    fun theFirstExplanationIsReadOnce() = runTest {
        allowScan(true)
        val first = sulo()
        first.start()
        first.scan.scan()
        assertEquals(ScanSheetKind.INTRO, first.scan.current().sheet?.kind)
        first.scan.proceed()
        runCurrent()
        val next = sulo()
        next.start()
        next.scan.scan()
        assertTrue(next.scan.current().camera != null)
    }

    @Test
    fun everyAnswerOfTheCoreHasItsOwnOnTheScreen() {
        assertEquals(ScanResult.entries.size, ScanResult.entries.map { doorAnswerOf(ScanAnswer(it, courseId = 3)) }.toSet().size)
        assertEquals(DoorAnswer.Unsure, doorAnswerOf(ScanAnswer(ScanResult.SENT)))
    }

    @Test
    fun whatIsOnThePhoneIsThereWithoutANetwork() = runTest {
        keepOne()
        val sulo = sulo()
        assertTrue(sulo.isKnown())
        assertTrue(sulo.tasks.isLoading())
        sulo.start()
        sulo.opened()
        assertEquals("Baca bab 3", sulo.tasks.detail("-5")!!.name)
        assertFalse(sulo.read { _, _ -> error("nothing was read") })
    }

    @Test
    fun aTickIsStillThereTheNextTime() = runTest {
        keepOne()
        val sulo = sulo().apply { start() }
        sulo.tasks.toggleDone("-5")
        runCurrent()
        assertTrue(sulo().apply { start() }.tasks.detail("-5")!!.done)
    }

    @Test
    fun readingDoesNotUndoATapThatIsStillBeingWritten() = runTest {
        keepOne()
        val sulo = sulo().apply { start() }
        val slow = CompletableDeferred<Unit>().also { store.hold = it }
        sulo.tasks.toggleDone("-5")
        runCurrent()
        val again = launch { sulo.start() }
        runCurrent()
        assertTrue(sulo.tasks.detail("-5")!!.done)
        store.hold = null
        slow.complete(Unit)
        runCurrent()
        assertTrue(again.isCompleted)
        assertTrue(sulo.tasks.detail("-5")!!.done)
    }

    @Test
    fun whatCouldNotBeStoredIsNotShownAsDone() = runTest {
        keepOne()
        val sulo = sulo().apply { start() }
        store.isFull = true
        sulo.tasks.toggleDone("-5")
        assertTrue(sulo.tasks.detail("-5")!!.done)
        runCurrent()
        assertFalse(sulo.tasks.detail("-5")!!.done)
    }

    @Test
    fun wipingLeavesNobodyBehind() = runTest {
        keepOne()
        val sulo = sulo().apply { start() }
        assertTrue(sulo.wipe(stopSchedules = {}, clearNotifications = {}))
        assertTrue(sessions.isForgotten)
        assertFalse(sulo.isKnown())
    }

    private fun course(id: Long, isFollowed: Boolean) =
        CourseRecord(id, "STATIKA A", "STATIKA A", 0, 0, parseCourseName("STATIKA A"), inProgress = false, past = true, 0, emptyList(), activePin = isFollowed, null, null)

    @Test
    fun aCourseIsReadOnceItIsFollowed() = runTest {
        UserEdits(store, StoreTurn()).courses { listOf(course(1, isFollowed = false), course(2, isFollowed = false)) }
        val sulo = sulo().apply { start() }
        sulo.courses.follow("1", true)
        advanceTimeBy(2_000)
        sulo.courses.follow("2", true)
        advanceTimeBy(2_000)
        assertEquals(0, store.checks, "the ticks are not over yet")
        advanceTimeBy(1_000)
        assertEquals(1, store.checks)
    }

    @Test
    fun nothingIsReadForACourseThatIsLeftAlone() = runTest {
        UserEdits(store, StoreTurn()).courses { listOf(course(1, isFollowed = true)) }
        val sulo = sulo().apply { start() }
        sulo.courses.follow("1", false)
        advanceTimeBy(5_000)
        assertFalse(sulo.courses.all().single().followed)
        assertEquals(0, store.checks)
    }

    /** The screen that asked is gone at once, as when Sulo is swept away. */
    @Test
    fun aWipeOutlivesTheScreenThatAskedForIt() = runTest {
        keepOne()
        val sulo = sulo().apply { start() }
        val slow = CompletableDeferred<Unit>()
        val screen = launch { sulo.wipe(stopSchedules = { slow.await() }, clearNotifications = {}) }
        runCurrent()
        screen.cancel()
        assertFalse(sulo.isKnown())
        slow.complete(Unit)
        runCurrent()
        assertTrue(store.keys("").isEmpty())
        assertNull(sulo.tasks.detail("-5"))
    }

    @Test
    fun aWipeCutShortIsFinishedAtTheNextStart() = runTest {
        keepOne()
        store.set("global:wiping", "true")
        val sulo = sulo()
        assertFalse(sulo.isKnown())
        sulo.start()
        assertTrue(store.keys("").isEmpty() && sessions.isForgotten)
        assertNull(sulo.tasks.detail("-5"))
    }

    @Test
    fun whatWasReadBeforeLeavingIsNotShownAfter() = runTest {
        keepOne()
        val sulo = sulo().apply { start() }
        store.reading = CompletableDeferred()
        val late = launch { sulo.start() }
        runCurrent()
        val slow = store.reading!!.also { store.reading = null }
        assertTrue(sulo.wipe(stopSchedules = {}, clearNotifications = {}))
        slow.complete(Unit)
        late.join()
        assertNull(sulo.tasks.detail("-5"))
    }

    private suspend fun keepNeosia() {
        UserEdits(store, StoreTurn()).courses { listOf(course(1, isFollowed = true)) }
        store.set("global:neosia", """{"enabled":true,"changedAt":1}""")
        store.set("neosia:snap:belanja_krs", """{"endpoint":"belanja_krs","v":2,"changedAt":1,"seenAt":1,"unknownShapeAt":null,"data":
            {"kartu_rencana_studi":{"is_approved":false,"is_current":true,"kelas_kuliahs":[{"nama":"B","sks":2,"mata_kuliah":{"kode":"23D01110502","nama_resmi":"GEOLOGI"},
            "jadwal_kuliahs":[{"day_of_week":1,"start_time":"13:00:00","end_time":"14:40:00","ruang":null}]}]}}}""")
    }

    @Test
    fun aClassLinkedToACourseIsStillThereTheNextTime() = runTest {
        keepNeosia()
        val sulo = sulo().apply { start() }
        assertTrue(sulo.courses.all().single().slots.isEmpty())
        sulo.calendar.link("23D01110502", "1")
        runCurrent()
        assertEquals("""{"23D01110502":1}""", store.get("neosia:courseMap"))
        assertEquals(1, sulo().apply { start() }.courses.all().single().slots.size)
    }

    @Test
    fun aWipeTakesWhatNeosiaSaidAsWell() = runTest {
        keepNeosia()
        val sulo = sulo().apply { start() }
        assertTrue(sulo.wipe(stopSchedules = {}, clearNotifications = {}))
        assertTrue(store.keys("neosia:").isEmpty())
        assertTrue(sulo.courses.all().isEmpty())
    }

    private suspend fun TestScope.kamu(sulo: LiveSulo) = sulo.you(
        SuloStores(sulo.tasks, sulo.courses, sulo.calendar, sulo.news, sulo.today(null), sulo.study, sulo.cover), PhoneKind.ANDROID, isKnown = true, sulo.settings(),
    )

    @Test
    fun whatWasChosenIsStillChosenTheNextTime() = runTest {
        val sulo = sulo().apply { start() }
        val you = kamu(sulo)
        you.theme(ThemeChoice.DARK)
        you.lock(true)
        you.quiet(false)
        sulo.news.notify(NewsCategory.GRADES, false)
        runCurrent()
        val again = sulo()
        val settings = kamu(again).state.value.settings
        assertEquals(ThemeChoice.DARK, settings.theme)
        assertTrue(settings.lock)
        assertFalse(settings.reminders.quiet)
        assertEquals(setOf(NewsCategory.GRADES), silentIn(readPrefs(store).news))
    }

    @Test
    fun sikolasNameStandsUntilTheStudentTypesOneAndGoesWithEverything() = runTest {
        store.set("u:7:studentName", "\"Andi Contoh\"")
        val sulo = sulo()
        val you = kamu(sulo)
        sulo.start()
        assertEquals("Andi Contoh", you.current().name)
        assertFalse(you.report("Android 16").any { "Andi" in it })
        you.saveProfile("Didi", year = null)
        assertEquals("Didi", you.current().name)
        assertTrue(sulo.wipe(stopSchedules = {}, clearNotifications = {}))
        assertNull(store.get("u:7:studentName"))
    }

    @Test
    fun disconnectingDeletesWhatNeosiaSaidAndNothingElse() = runTest {
        keepNeosia()
        val sulo = sulo().apply { start() }
        kamu(sulo).disconnect(Account.NEOSIA)
        runCurrent()
        assertTrue(store.keys("neosia:").isEmpty())
        assertTrue(sessions.isNeosiaForgotten)
        assertFalse(sessions.isSipakamaseForgotten)
        assertEquals("1", sulo.courses.all().single().id)
    }

    @Test
    fun disconnectingSipakamaseForgetsItsSession() = runTest {
        keepNeosia()
        val sulo = sulo().apply { start() }
        kamu(sulo).disconnect(Account.SIPAKAMASE)
        runCurrent()
        assertTrue(sessions.isSipakamaseForgotten)
        assertTrue(store.keys("neosia:").isNotEmpty())
    }

    private suspend fun allowAuto(isOn: Boolean) = store.set(
        "global:remoteConfig",
        """{"enabled":true,"minIntervalMinutes":180,"message":"","fetchedAt":$NOW,"sources":{"sikola":{"autoSignIn":$isOn}}}""",
    )

    @Test
    fun signingInByItselfIsThereForWhatIsConnectedAndSwitchedOn() = runTest {
        allowAuto(isOn = true)
        val sulo = sulo().apply { start() }
        sulo.auto.refresh()
        assertEquals(listOf(Account.SIKOLA), sulo.auto.current().rows.filter { it.isAllowed }.map { it.account })
        sulo.neosiaSignedIn()
        sulo.auto.refresh()
        assertTrue(sulo.auto.current().row(Account.NEOSIA).isAllowed)
        allowAuto(isOn = false)
        sulo.auto.refresh()
        assertFalse(sulo.auto.current().row(Account.SIKOLA).isAllowed)
    }

    @Test
    fun aVersionWithoutNeosiasKeyDoesNotOfferIt() = runTest {
        allowAuto(isOn = true)
        val sulo = sulo(client = NeosiaClient("", Secret(""))).apply { start() }
        sulo.neosiaSignedIn()
        sulo.auto.refresh()
        assertFalse(sulo.auto.current().row(Account.NEOSIA).isAllowed)
        assertTrue(sulo.auto.current().row(Account.SIKOLA).isAllowed)
    }

    @Test
    fun aPasswordTypedWithoutANetworkIsWrittenNowhere() = runTest {
        allowAuto(isOn = true)
        val sulo = sulo().apply { start() }
        sulo.neosiaSignedIn()
        sulo.auto.refresh()
        sulo.auto.open(Account.NEOSIA)
        sulo.auto.save("JEBAKAN-nama", "JEBAKAN-sandi")
        sulo.auto.state.first { it.step != AutoStep.TRYING }
        assertEquals(AutoStep.AWAY, sulo.auto.current().step)
        assertFalse(sulo.auto.current().row(Account.NEOSIA).on)
        store.keys("").forEach { key -> assertFalse("JEBAKAN" in store.get(key).orEmpty(), key) }
    }

    @Test
    fun aSessionThatLeavesNobodyBehindIsAskedOnlyWithoutNeosia() = runTest {
        var forgotten = 0
        val sulo = sulo().apply { start() }
        sulo.neosiaBegins { forgotten += 1 }
        assertEquals(1, forgotten)
        sulo.neosiaSignedIn()
        sulo.neosiaLeft { forgotten += 1 }
        runCurrent()
        assertEquals(1, forgotten)
    }

    @Test
    fun nothingOfNeosiaIsKeptBeforeTheStudentSignedInThere() = runTest {
        val message = """{"type":"sulo:capture:v1","endpoint":"maks_sks","status":"ok","data":{"maks_sks":24}}"""
        val sulo = sulo().apply { start() }
        sulo.neosiaTold(NeosiaPage.KRS, message)
        assertTrue(store.keys("neosia:snap:").isEmpty())
        val you = kamu(sulo)
        sulo.neosiaSignedIn()
        assertEquals(NeosiaPage.HOME, sulo.neosiaPage(emptySet()))
        assertEquals(NeosiaPage.KRS, sulo.neosiaPage(setOf(NeosiaPage.HOME, NeosiaPage.GRADES)))
        assertNull(sulo.neosiaPage(NeosiaPage.CHECKLIST.toSet()))
        sulo.showRead()
        assertEquals(AccountStatus.CONNECTED, you.state.value.row(Account.NEOSIA).status)
    }

    @Test
    fun withoutAnAnswerSipakamaseIsNotSaidToBeConnected() = runTest {
        val sulo = sulo().apply { start() }
        val you = kamu(sulo)
        assertEquals(SignedIn.LATER, sulo.sipakamaseSignedIn())
        assertEquals(AccountStatus.ENDED, you.state.value.row(Account.SIPAKAMASE).status)
    }

    @Test
    fun aWipeForgetsTheChoicesToo() = runTest {
        val sulo = sulo().apply { start() }
        kamu(sulo).lock(true)
        runCurrent()
        assertTrue(sulo.wipe(stopSchedules = {}, clearNotifications = {}))
        assertFalse(sulo().settings().lock)
    }

    /** The phone's own key can fail for a while: SIKOLA's pages go on without it. */
    @Test
    fun whatCannotBeOpenedDoesNotTakeTheOtherPagesAlong() = runTest {
        keepOne()
        keepNeosia()
        val locked = object : KeyValueStore by store {
            override suspend fun get(key: String): String? = if (key.startsWith("neosia:")) error("locked") else store.get(key)
        }
        val sulo = sulo(locked).apply { start() }
        assertEquals("Baca bab 3", sulo.tasks.detail("-5")!!.name)
    }

    private suspend fun ask(): Unit = store.set("global:accountPending", """{"userId":8,"detectedAt":1,"lastCheckAt":1,"deferredAt":null}""")

    @Test
    fun theOtherAccountSeesNoNotificationOfTheFirst() = runTest {
        keepOne()
        val sulo = sulo().apply { start() }
        val board = Board().also { sulo.board = it }
        ask()
        board.shown += PhoneNotice("changes|x", ChannelKind.NEWS, "Nilai baru keluar", listOf("Kuis"))
        assertTrue(sulo.useOther())
        assertEquals(emptyList(), board.shown)
    }

    @Test
    fun takingTheOtherAccountEmptiesWhatIsShown() = runTest {
        keepOne()
        val sulo = sulo().apply { start() }
        ask()
        assertTrue(sulo.useOther())
        assertNull(sulo.tasks.detail("-5"))
    }

    @Test
    fun theOtherAccountDoesNotSeeWhatNeosiaSaidOfTheFirst() = runTest {
        keepNeosia()
        val sulo = sulo().apply { start() }
        ask()
        assertTrue(sulo.useOther())
        runCurrent()
        assertTrue(store.keys("neosia:").isEmpty() && store.get("global:neosia") == null)
        assertTrue(sessions.isSipakamaseForgotten && !sessions.isForgotten, "the new account's own session stays")
    }

    /** Sulo stayed open in the background, or the first try failed. */
    @Test
    fun anotherSessionIsClearedWheneverSuloIsOpened() = runTest {
        keepOne()
        ask()
        sessions.isStuck = true
        val sulo = sulo().apply { start() }
        assertTrue(sulo.tasks.isLoading(), "nothing is shown while another's session is here")
        sessions.isStuck = false
        sulo.opened()
        assertTrue(sessions.isSikolaForgotten)
        assertEquals("Baca bab 3", sulo.tasks.detail("-5")!!.name)
    }

    @Test
    fun afterALongTimeAwayTheWelcomeWaitsForTheLookOfThatOpening() = runTest {
        store.set("global:lastOpenedAt", (NOW - 17 * 86_400L).toString())
        val sulo = sulo().apply { start() }
        val you = kamu(sulo)
        val stores = SuloStores(sulo.tasks, sulo.courses, sulo.calendar, sulo.news, sulo.today(null), sulo.study, sulo.cover)
        val welcome = sulo.welcome(sulo.entry(stores, you, isKnown = true), sulo.lastOpened())
        assertEquals(WelcomeLook.READING, welcome.current()?.look)
        welcome.seen()
        delay(5_000)
        assertNull(welcome.current()?.act, "nothing was looked at yet")
        sulo.opened()
        runCurrent()
        assertEquals(WelcomeLook.CALM, welcome.current()?.look)
        assertTrue(welcome.current()?.act != null)
        assertEquals(NOW, sulo.lastOpened())
    }

    @Test
    fun pullingWithoutANetworkDoesNotClaimANewRead() = runTest {
        keepOne()
        store.set("u:7:sync", """{"lastSyncAt":${NOW - 3_600},"lastCourseListAt":${NOW - 3_600}}""")
        val sulo = sulo().apply { start() }
        val said = sulo.tasks.current().updated
        sulo.tasks.refresh()
        assertTrue(sulo.tasks.current().refreshing)
        sulo.tasks.state.first { !it.refreshing }
        assertEquals(said, sulo.tasks.current().updated)
    }

    @Test
    fun whileItIsOpenSuloLooksEveryTwoMinutes() = runTest {
        val sulo = sulo().apply { start() }
        var isIn = false
        val job = backgroundScope.launch { sulo.whileOpen({ isIn }) { PhoneState(isOpen = true, isOnline = true, isUnmetered = false, isCharging = false, isSavingPower = false, batteryPercent = 80, minuteOfDay = 600) } }
        delay(121_000)
        assertEquals(0, store.checks, "not before the student is in")
        isIn = true
        delay(119_500)
        assertEquals(1, store.checks)
        job.cancel()
        delay(600_000)
        assertEquals(1, store.checks)
    }

    private fun phone(isSavingPower: Boolean = false) =
        PhoneState(isOpen = false, isOnline = true, isUnmetered = false, isCharging = false, isSavingPower = isSavingPower, batteryPercent = 80, minuteOfDay = 600)

    private suspend fun watch(openedAt: Long = NOW - 60) {
        changeAppChoices(store, StoreTurn()) { AppChoices(watch = true) }
        store.set("global:remoteConfig", """{"enabled":true,"minIntervalMinutes":180,"message":"","fetchedAt":$NOW,"okAt":$NOW}""")
        store.set("global:lastOpenedAt", "$openedAt")
        store.checks = 0
    }

    private fun TestScope.planOf(sulo: LiveSulo): Int? {
        var plan: Int? = -1
        sulo.left({ phone() }) { plan = it }
        runCurrent()
        return plan
    }

    @Test
    fun closedSuloLooksOnlyWhenWatchingIsOn() = runTest {
        val sulo = sulo().apply { start() }
        assertNull(planOf(sulo))
        assertNull(sulo.inBackground { phone() })
        assertEquals(0, sent)
        watch()
        assertEquals(900, planOf(sulo))
        assertEquals(900, sulo.inBackground { phone() })
        assertEquals(3_600, sulo.inBackground { phone(isSavingPower = true) })
        assertTrue(sent > 0)
        assertEquals(0, store.checks, "a look by itself is no opening")
    }

    /** Android starts the process for the look alone: no screen, and start() was never called. */
    @Test
    fun theLookNeedsNoScreen() = runTest {
        watch()
        assertEquals(900, sulo().inBackground { phone() })
    }

    @Test
    fun closedSuloIsQuietAfterTwoWeeks() = runTest {
        watch(openedAt = NOW - 14 * 86_400)
        assertNull(sulo().inBackground { phone() })
        assertEquals(0, sent)
    }

    @Test
    fun closedSuloIsQuietWhileAnotherAccountOrADeletionWaits() = runTest {
        watch()
        ask()
        assertNull(sulo().inBackground { phone() })
        store.remove(listOf("global:accountPending"))
        store.set("global:wiping", "1")
        assertNull(sulo().inBackground { phone() })
        assertNull(planOf(sulo()))
        assertEquals(0, sent)
    }

    @Test
    fun watchingSwitchedOffFromAfarAsksNoSite() = runTest {
        watch()
        store.set("global:remoteConfig", """{"enabled":false,"minIntervalMinutes":180,"message":"","fetchedAt":$NOW,"okAt":$NOW}""")
        assertEquals(6 * 3_600, sulo().inBackground { phone() })
        assertEquals(0, sent)
    }

    @Test
    fun theLookIsLeftToTheScreenWhileSuloIsOpen() = runTest {
        watch()
        val sulo = sulo().apply { start() }
        val open = backgroundScope.launch { sulo.whileOpen({ true }) { phone().copy(isOpen = true) } }
        runCurrent()
        assertEquals(900, sulo.inBackground { phone() })
        assertEquals(0, sent)
        open.cancel()
        runCurrent()
        sulo.inBackground { phone() }
        assertTrue(sent > 0)
    }

    /** The phone stops the one who waits. What was sent to SIKOLA must still get its answer. */
    @Test
    fun aLookThatHasBegunRunsToItsEnd() = runTest {
        watch()
        // Waited for and not timed: the core works outside the test's own clock.
        val asked = CompletableDeferred<Unit>()
        val answer = CompletableDeferred<Unit>()
        val answered = CompletableDeferred<Unit>()
        beforeAnswer = {
            if (sent == 1 && asked.complete(Unit)) {
                answer.await()
                answered.complete(Unit)
            }
        }
        val waiting = backgroundScope.launch { sulo().inBackground { phone() } }
        asked.await()
        waiting.cancelAndJoin()
        answer.complete(Unit)
        answered.await()
    }

    @Test
    fun theCalendarKeepsItsFilterUntilEverythingIsDeleted() = runTest {
        keepOne()
        sulo().apply { start() }.calendar.select(CalendarFilter.EXAMS)
        runCurrent()
        val next = sulo().apply { start() }
        assertEquals(CalendarFilter.EXAMS, next.calendar.current().filter)
        assertTrue(next.wipe(stopSchedules = {}, clearNotifications = {}))
        assertEquals(CalendarFilter.ALL, next.calendar.current().filter)
        assertEquals(CalendarFilter.ALL, sulo().apply { start() }.calendar.current().filter)
    }

    /** Nobody answered before Sulo was closed. */
    @Test
    fun anotherStudentsSessionDoesNotStayUnasked() = runTest {
        keepOne()
        ask()
        val sulo = sulo().apply { start() }
        assertTrue(sessions.isSikolaForgotten)
        assertNull(store.get("global:accountPending"))
        assertEquals("Baca bab 3", sulo.tasks.detail("-5")!!.name)
    }

    /** The pages that do not read the real sites yet. */
    @Test
    fun nothingMadeUpStandsBesideWhatIsReal() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val sulo = sulo().apply { start() }
        val news = NewsStore.sample(sulo.tasks, sulo.courses, sulo.clock, SampleStart.NOTHING)
        assertEquals(NewsShow.NONE_YET, news.state.value.shows)
        assertEquals(StudyShow.NONE_YET, StudyStore.sample(sulo.clock, SampleStart.NOTHING, GradeCover()).state.value.shows)
    }

    @Test
    fun whatWasReadStaysReadAndCanBeTakenBack() = runTest {
        UserEdits(store, StoreTurn()).news { listOf(ChangeLogEntry("n", NOW, Change(ChangeKind.NO_POINTS), notify = true, seen = false, opens = 0)) }
        val sulo = sulo().apply { start() }
        assertTrue(sulo.news.current().unread)
        sulo.news.markAll()
        runCurrent()
        assertFalse(sulo().apply { start() }.news.current().unread)
        sulo.news.undo()
        runCurrent()
        assertTrue(sulo().apply { start() }.news.current().unread)
    }

    @Test
    fun theCampusDatesNeedNoAccountAndStayWhenOneLeaves() = runTest {
        val sulo = sulo(Shelf(user = null)).apply { start() }
        val dates = sulo.calendar.facts().academic
        assertEquals("https://contoh.test/", dates?.official)
        sulo.wipe({}, {})
        assertEquals(dates, sulo.calendar.facts().academic)
    }

    @Test
    fun aNewPhoneKnowsNobody() = runTest { assertFalse(sulo(Shelf(user = null)).isKnown()) }
}
