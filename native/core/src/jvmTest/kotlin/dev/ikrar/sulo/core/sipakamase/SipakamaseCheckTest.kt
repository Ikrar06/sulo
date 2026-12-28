package dev.ikrar.sulo.core.sipakamase

import dev.ikrar.sulo.core.check.CheckCause
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.platform.HttpClient
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.request.NativeLimits
import dev.ikrar.sulo.core.request.TestClock
import dev.ikrar.sulo.core.secret.SecretKeeper
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.MemoryVault
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.time.localDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield

private const val MIN = 60L
private const val HOUR = 60 * MIN

/** 10.00 in Makassar, a Friday. */
private const val MORNING = 1_800_000_000L / 86_400 * 86_400 + 2 * HOUR
private val RUNNING_ONLY = listOf(Fragment.RUNNING)
private const val ESSAY = "Lomba Esai Lingkungan Kampus"

class SipakamaseCheckTest {
    private val samples = coreVectors("sipakamase").getValue("bases")
    private val pages = Fragment.entries.associateWith { samples[it.name.lowercase()].text }.toMutableMap()
    private val store = MemoryStore(mapOf("global:currentUser" to "5"))
    private val clock = TestClock(MORNING)
    private val turn = StoreTurn()
    private val module = SipakamaseModule(store, clock, turn)
    private val asked = mutableListOf<Fragment>()
    private var instead: (Fragment) -> HttpReply? = { null }
    private var whileAsking: suspend () -> Unit = {}

    private val site = object : HttpClient {
        override suspend fun send(request: HttpRequest): HttpReply {
            val fragment = Fragment.entries.single { it.url == request.url }
            asked += fragment
            whileAsking()
            return instead(fragment) ?: HttpReply(HttpReplyKind.ANSWER, 200, body = pages.getValue(fragment))
        }
    }
    private val reads = SipakamaseReads(Scheduler(site, store, clock, { 1.0 }), store, clock, turn)

    private suspend fun connected() {
        module.connect()
        assertEquals(5, reads.refresh().pages)
        asked.clear()
    }

    private suspend fun after(seconds: Long, cause: CheckCause = CheckCause.BACKGROUND): List<Fragment> {
        clock.now += seconds
        asked.clear()
        reads.check(cause)
        return asked.toList()
    }

    private fun edit(fragment: Fragment, from: String, to: String) {
        val page = pages.getValue(fragment)
        assertTrue(from in page, from)
        pages[fragment] = page.replace(from, to)
    }

    private suspend fun news() = readUser(store, 5, UserKeys.changes).map { it.change.kind to it.change.name }

    private suspend fun config(sipakamase: String) = store.set("global:remoteConfig", """{"enabled":true,"minIntervalMinutes":180,"message":"","fetchedAt":0,"sources":{"sipakamase":$sipakamase}}""")

    @Test
    fun nothingBeforeItIsConnectedAndSignedIn() = runBlocking<Unit> {
        for (cause in CheckCause.entries) assertEquals(SipakamaseCheckKind.OFF, reads.check(cause).kind)
        module.connect()
        for (cause in CheckCause.entries) assertEquals(SipakamaseCheckKind.NEEDS_LOGIN, reads.check(cause).kind)
        assertTrue(asked.isEmpty())
    }

    @Test
    fun hourlyByDayAndEveryThreeHoursAtNight() = runBlocking<Unit> {
        connected()
        assertEquals(emptyList(), after(50 * MIN))
        assertEquals(RUNNING_ONLY, after(5 * MIN))
        assertEquals(RUNNING_ONLY, after(HOUR))
        clock.now = MORNING + 13 * HOUR + 1
        assertEquals(RUNNING_ONLY, after(0))
        assertEquals(emptyList(), after(2 * HOUR), "at one in the night")
        assertEquals(RUNNING_ONLY, after(HOUR))
    }

    @Test
    fun everyThreeHoursWhenNothingIsWaitedFor() = runBlocking<Unit> {
        pages[Fragment.RUNNING] = samples["running"].text.replace("Terlaksana<br>", "Selesai<br>").replace("Terencana<br>", "Selesai<br>")
        edit(Fragment.CLAIM, "<td>Belum</td>", "<td>Sudah</td>")
        connected()
        assertEquals(ConnectionState.RESTING, readConnection(store).state, readSipakamaseData(store).parts.running!!.joinToString { it.statusText })
        assertEquals(emptyList(), after(2 * HOUR))
        assertEquals(RUNNING_ONLY, after(HOUR))
    }

    @Test
    fun openingLooksAfterAQuarterOfAnHour() = runBlocking<Unit> {
        connected()
        assertEquals(emptyList(), after(14 * MIN, CheckCause.OPENED))
        assertEquals(RUNNING_ONLY, after(MIN, CheckCause.OPENED))
        assertEquals(RUNNING_ONLY, after(1, CheckCause.PULLED))
        assertEquals(emptyList(), after(119, CheckCause.PULLED))
        assertEquals(RUNNING_ONLY, after(1, CheckCause.PULLED))
    }

    @Test
    fun theOtherFourOnceADayAndRightAfterAChange() = runBlocking<Unit> {
        connected()
        edit(Fragment.RUNNING, "Terlaksana<br>", "Diajukan<br>")
        assertEquals(Fragment.entries.toList(), after(HOUR))
        assertEquals(RUNNING_ONLY, after(HOUR))
        assertEquals(Fragment.entries.toList(), after(23 * HOUR))
    }

    @Test
    fun aDayWithoutAnythingNewStaysNearTwentyFive() = runBlocking<Unit> {
        connected()
        clock.now += 14 * HOUR
        reads.check(CheckCause.BACKGROUND)
        asked.clear()
        repeat(24 * 12) {
            clock.now += 5 * MIN
            reads.check(CheckCause.BACKGROUND)
        }
        assertEquals(1, asked.count { it == Fragment.CLAIM })
        assertTrue(asked.size in 20..26, "${asked.size}")
    }

    @Test
    fun theConfigCanSlowItDownOrStopIt() = runBlocking<Unit> {
        connected()
        config("""{"enabled":true,"keep":true,"keepIntervalMinutes":360}""")
        assertEquals(emptyList(), after(HOUR))
        assertEquals(RUNNING_ONLY, after(HOUR))
        config("""{"enabled":true,"keep":false}""")
        assertEquals(emptyList(), after(5 * HOUR))
        assertEquals(RUNNING_ONLY, after(0, CheckCause.PULLED))
        config("""{"enabled":false}""")
        assertEquals(emptyList(), after(HOUR, CheckCause.PULLED))
    }

    @Test
    fun theDayHasAnEnd() = runBlocking<Unit> {
        connected()
        suspend fun used(count: Int) = store.set("sipakamase:checks", """{"day":"${clock.localDate()}","count":$count}""")
        used(NativeLimits.CAMPUS_AUTO_READS - 1)
        assertEquals(1, after(0).size)
        used(NativeLimits.CAMPUS_AUTO_READS)
        assertEquals(0, after(HOUR, CheckCause.OPENED).size)
        assertEquals(SipakamaseCheckKind.FRESH, reads.check(CheckCause.OPENED).kind, "a day used up is not a failure")
        assertTrue(after(0, CheckCause.PULLED).isNotEmpty())
        used(NativeLimits.CAMPUS_DAILY_READS)
        assertEquals(0, after(HOUR, CheckCause.PULLED).size)
        assertEquals(RefreshKind.WAIT to null, reads.refresh().run { kind to retryAt })
        clock.now += 24 * HOUR
        assertEquals(RefreshKind.DONE, reads.refresh().kind)
    }

    @Test
    fun aLoginPageStopsEverythingAndKeepsWhatWasKnown() = runBlocking<Unit> {
        connected()
        val known = readSipakamaseData(store)
        instead = { HttpReply(HttpReplyKind.ANSWER, 302) }
        clock.now += HOUR
        assertEquals(SipakamaseCheckKind.NEEDS_LOGIN, reads.check(CheckCause.BACKGROUND).kind)
        for (cause in CheckCause.entries) assertEquals(emptyList(), after(5 * HOUR, cause))
        assertEquals(known, readSipakamaseData(store))
    }

    @Test
    fun aFailureIsTriedAgainAfterAQuarterOfAnHour() = runBlocking<Unit> {
        connected()
        val known = readSipakamaseData(store)
        instead = { HttpReply(HttpReplyKind.ANSWER, 404) }
        assertEquals(RUNNING_ONLY, after(HOUR))
        assertEquals(emptyList(), after(14 * MIN))
        instead = { null }
        assertEquals(RUNNING_ONLY, after(MIN))
        assertEquals(known.parts, readSipakamaseData(store).parts)
    }

    @Test
    fun aPageThatChangedIsNotAskedAllDay() = runBlocking<Unit> {
        connected()
        val known = readSipakamaseData(store).parts
        instead = { HttpReply(HttpReplyKind.ANSWER, 200, body = "<p>Halaman baru</p>") }
        after(24 * HOUR)
        assertEquals(RUNNING_ONLY, after(HOUR))
        assertEquals(emptyList(), after(10 * MIN))
        assertEquals(known, readSipakamaseData(store).parts)
    }

    @Test
    fun eachPieceOfNewsIsToldOnceAndNeverWithAScore() = runBlocking<Unit> {
        connected()
        assertTrue(news().isEmpty(), "the first read is no news")
        edit(Fragment.RUNNING, "<td>- </td>", "<td>Dosen Pendamping Contoh</td>")
        after(HOUR)
        assertEquals(listOf(ChangeKind.ACTIVITY_COMPANION to ESSAY), news())

        edit(Fragment.CLAIM, "<td>Belum</td>", "<td>Sudah</td>")
        after(24 * HOUR)
        assertEquals(ChangeKind.COURSE_IN_NEOSIA to "Kepemimpinan Inovatif", news().first())

        val row = "<tr>" + samples["running"].text.substringAfterLast("<tr>").substringBefore("</tr>") + "</tr>"
        val name = readSipakamaseData(store).parts.running!!.last().name
        edit(Fragment.RUNNING, row, row + row.replace(name, "Kegiatan Teman"))
        after(HOUR)
        assertEquals(ChangeKind.ACTIVITY_NEW to "Kegiatan Teman", news().first())
        after(24 * HOUR)
        assertEquals(3, news().size)
        assertTrue("77" !in store.data.getValue("u:5:changes") && "Dosen" !in store.data.getValue("u:5:changes"))

        module.disconnect(SecretKeeper(MemoryVault()))
        assertTrue(news().isEmpty())
    }

    @Test
    fun anActivityThatMovesToTheHistoryTellsThatItIsDone() = runBlocking<Unit> {
        connected()
        val running = pages.getValue(Fragment.RUNNING)
        val rows = running.split("<tr>")
        pages[Fragment.RUNNING] = rows.filterNot { ESSAY in it }.joinToString("<tr>")
        edit(Fragment.HISTORY, "Seminar Nasional Teknologi Sintetis", ESSAY)
        // The line is lost between the two lists.
        instead = { HttpReply(HttpReplyKind.NETWORK_ERROR).takeIf { _ -> it == Fragment.HISTORY } }
        after(HOUR)
        assertTrue(news().isEmpty())
        instead = { null }
        after(HOUR)
        assertEquals(listOf(ChangeKind.ACTIVITY_SCORED to ESSAY, ChangeKind.ACTIVITY_STATUS to ESSAY), news().sortedBy { it.first.name })
        assertEquals("Selesai", readNews(store).single().to)
        after(24 * HOUR)
        assertEquals(2, news().size)
    }

    @Test
    fun twoChecksAtOnceReadOnceAndNothingIsKeptForAnotherAccount() = runBlocking<Unit> {
        connected()
        clock.now += HOUR
        whileAsking = { yield() }
        listOf(CheckCause.BACKGROUND, CheckCause.OPENED).map { async { reads.check(it) } }.awaitAll()
        assertEquals(RUNNING_ONLY, asked.toList())
        edit(Fragment.RUNNING, "Terlaksana<br>", "Diajukan<br>")
        whileAsking = { store.set("global:currentUser", "6") }
        assertEquals(RUNNING_ONLY, after(24 * HOUR), "it stops with the account")
        assertTrue(readUser(store, 6, UserKeys.changes).isEmpty() && news().isEmpty())
    }

    /** One bad day does not make Sulo ask more for good. */
    @Test
    fun aShortSessionIsForgottenAfterAMonth() {
        val log = SipakamaseSessionLog(null, null, 0, listOf(SessionEnd(0, 90, null), SessionEnd(20 * 86_400L, 300, null)))
        assertEquals(listOf(1_800L, 6_000L, null), listOf(29, 31, 51).map { safeGap(log, it * 86_400L) })
    }
}
