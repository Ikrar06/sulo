package dev.ikrar.sulo.shared

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class WelcomeStoreTest {
    private val zone = TimeZone.of("Asia/Makassar")
    private fun at(text: String) = LocalDateTime.parse(text).toInstant(zone).epochSeconds
    private var now = at("2026-12-25T10:00")
    private val clock = SuloClock { now }
    private val opened = at("2026-11-24T09:00")
    private val planning = Course("3", "Perencanaan Wilayah")

    private fun task(id: String, due: String?, done: Boolean = false) = SuloTask(id, "Tugas $id", planning.name, due?.let(::at), done = done)
    private fun news(id: String, kind: NewsKind, day: String = "2026-12-10T08:00", task: String? = null, seen: Boolean = false) =
        News(id, kind, at(day), "Nama $id", planning.name, taskId = task, seen = seen)

    private class World(val welcome: WelcomeStore, val reads: () -> Int)

    private fun TestScope.world(
        since: Long? = opened,
        tasks: List<SuloTask> = emptyList(),
        news: List<News> = emptyList(),
        end: WelcomeEnd = WelcomeEnd.READ,
        until: CompletableDeferred<Unit>? = null,
        signedIn: Boolean = true,
    ): World {
        var reads = 0
        val list = TaskListStore(clock, zone, emptyList(), backgroundScope)
        val courses = CourseStore(list, { _, _ -> true }, clock, zone, listOf(planning), backgroundScope)
        val kabar = NewsStore(list, courses, clock, zone, emptyList(), backgroundScope)
        val welcome = WelcomeStore(list, kabar, clock, zone, backgroundScope, since, { signedIn }) {
            reads++
            until?.await()
            list.load(tasks)
            kabar.load(news)
            end
        }
        runCurrent()
        return World(welcome) { reads }
    }

    private fun TestScope.told(w: World): WelcomeState {
        w.welcome.seen()
        advanceTimeBy(WelcomeMotion.AWAKE_MS.toLong() + 1)
        return assertNotNull(w.welcome.current())
    }

    @Test
    fun onlyAfterFourteenDays() = runTest {
        assertNull(world(since = null).welcome.current())
        assertNull(world(since = now - 14 * 86_400 + 1).welcome.current())
        assertNotNull(world(since = now - 14 * 86_400).welcome.current())
        // The phone's date was set back.
        assertNull(world(since = now + 40 * 86_400).welcome.current())
        val out = world(signedIn = false)
        assertNull(out.welcome.current())
        assertEquals(0, out.reads())
    }

    @Test
    fun itSaysSinceWhenAndWaitsForBothTheReadAndSulo() = runTest {
        val read = CompletableDeferred<Unit>()
        val w = world(until = read, news = listOf(news("a", NewsKind.GRADE)))
        val first = assertNotNull(w.welcome.current())
        assertEquals(WelcomeLook.READING, first.look)
        assertEquals("Sulo istirahat sejak 8 Desember.", first.line)
        assertNull(first.act)
        w.welcome.seen()
        advanceTimeBy(9_000)
        assertEquals(WelcomeLook.READING, w.welcome.current()?.look)
        read.complete(Unit)
        runCurrent()
        assertEquals("1 nilai baru", w.welcome.current()?.line)

        // Read long ago, but the lock was still over it.
        val behind = world(news = listOf(news("a", NewsKind.GRADE)))
        advanceTimeBy(9_000)
        assertEquals(WelcomeLook.READING, behind.welcome.current()?.look)
        assertEquals(WelcomeLook.GLAD, told(behind).look)
    }

    @Test
    fun whatIsNewIsCounted() = runTest {
        val tasks = listOf(task("a", "2026-12-28T23:59"), task("b", null), task("late", "2026-12-20T23:59"), task("done", "2026-12-27T10:00", done = true), task("old", "2026-11-01T10:00"))
        val all = listOf(
            news("1", NewsKind.TASK, task = "a"), news("2", NewsKind.TASK, task = "b"), news("3", NewsKind.TASK, task = "late"), news("4", NewsKind.TASK, task = "done"),
            news("5", NewsKind.GRADE), news("6", NewsKind.FINAL_GRADE), news("7", NewsKind.MATERIAL),
            news("8", NewsKind.GRADE, seen = true), news("9", NewsKind.GRADE, day = "2026-11-20T08:00"),
        )
        val both = told(world(tasks = tasks, news = all))
        assertEquals("2 tugas dan 2 nilai baru", both.line)
        assertEquals("1 tugas terlambat", both.late)
        assertEquals(WelcomeLook.GLAD, both.look)
        assertEquals(WelcomeAct.NEWS, both.act)
        assertEquals("1 tugas baru", told(world(tasks = tasks.take(1), news = all.take(1))).line)
        assertEquals("2 kabar baru", told(world(news = listOf(news("7", NewsKind.MATERIAL), news("x", NewsKind.COMMENT)))).line)
    }

    @Test
    fun aTaskThatIsOnlyLateIsNoGoodNews() = runTest {
        val state = told(world(tasks = listOf(task("late", "2026-12-20T23:59"))))
        assertEquals(WelcomeLook.CALM, state.look)
        assertEquals("1 tugas terlambat", state.line)
        assertEquals("", state.late)
        assertEquals(WelcomeAct.TASKS, state.act)
    }

    @Test
    fun theOtherEnds() = runTest {
        val nothing = told(world())
        assertEquals("Tidak ada yang terlewat.", nothing.line)
        assertEquals(WelcomeAct.START, nothing.act)
        val out = told(world(end = WelcomeEnd.SIGN_IN))
        assertEquals("Masuk ke SIKOLA", out.button)
        assertEquals(WelcomeAct.SIGN_IN, out.act)
        assertEquals("Yang baru menyusul saat tersambung.", told(world(end = WelcomeEnd.UNREACHABLE)).line)
    }

    @Test
    fun oncePerPauseAndTheReadGoesOnBehind() = runTest {
        val read = CompletableDeferred<Unit>()
        val w = world(until = read)
        w.welcome.leave()
        assertNull(w.welcome.current())
        read.complete(Unit)
        advanceTimeBy(9_000)
        assertNull(w.welcome.current())
        // Left open in the background, and taken up again.
        w.welcome.away()
        now += 3 * 86_400
        w.welcome.back()
        assertNull(w.welcome.current())
        w.welcome.away()
        now += 15 * 86_400
        w.welcome.back()
        runCurrent()
        assertEquals("Sulo istirahat sejak 11 Januari.", w.welcome.current()?.line)
        assertEquals(2, w.reads())
    }

    @Test
    fun suloWakesAndIsNeverThrownAbout() {
        assertTrue(WelcomeMotion.mascot(300.0, -1.0, false).eyes.lid < 0.2)
        assertTrue(WelcomeMotion.mascot(WelcomeMotion.AWAKE_MS, -1.0, false).eyes.lid > 0.9)
        for (told in listOf(2_100.0, 4_700.0, 5_000.0)) {
            fun moment(ms: Double) = WelcomeMotion.mascot(ms, ms - told, true)
            for (value in listOf<(MascotMoment) -> Double>({ it.y / 100 }, { it.pose.stretch }, { it.pose.droop }, { it.pose.lean }, { it.eyes.lookX / 4 }, { it.eyes.change / 3 })) {
                val step = generateSequence(0.0) { it + 16 }.takeWhile { it < 12_000 }.maxOf { abs(value(moment(it + 16)) - value(moment(it))) }
                assertTrue(step < 0.16, "$step")
            }
            assertTrue(generateSequence(0.0) { it + 16 }.takeWhile { it < 3_000 }.any { moment(told + it).y < -20 }, "it hops")
        }
        assertTrue(abs(WelcomeMotion.mascot(6_000.0, 3_000.0, false).y) < 1)
    }
}
