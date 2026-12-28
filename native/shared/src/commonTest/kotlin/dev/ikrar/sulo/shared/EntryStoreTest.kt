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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class EntryStoreTest {
    private val zone = TimeZone.of("Asia/Makassar")
    private var now = LocalDateTime.parse("2026-11-16T13:48").toInstant(zone).epochSeconds
    private val clock = SuloClock { now }
    private var boot = 500L

    private inner class World(scope: TestScope, flow: EntryFlow = EntryFlow(EntryStep.ACCOUNTS), signedIn: Boolean = false) {
        private val run = scope.backgroundScope
        val tasks = TaskListStore(clock, zone, emptyList(), run)
        val courses = CourseStore(tasks, { _, _ -> true }, clock, zone, emptyList(), run)
        val calendar = CalendarStore(tasks, courses, clock, zone, null, scope = run)
        val news = NewsStore(tasks, courses, clock, zone, emptyList(), run)
        val today = TodayStore(tasks, courses, calendar, clock, zone, StudyFacts(), run, news)
        val study = StudyStore(clock, zone, StudyRecord(), run)
        val stores = SuloStores(tasks, courses, calendar, news, today, study, GradeCover())
        val you = YouStore(
            stores, PhoneKind.ANDROID, clock, zone, run,
            YouStart("Ikrar", mapOf(Account.SIKOLA to if (signedIn) AccountStatus.CONNECTED else AccountStatus.NOT_CONNECTED)),
        )
        val connected = mutableListOf<Account>()
        var answer = CompletableDeferred<Boolean>()
        val entry = EntryStore(stores, you, clock, zone, run, { done ->
            done(ReadPart.TASKS, "2 tugas")
            answer.await().also { worked -> if (worked) fill() }
        }, { connected += it }, flow)

        fun fill() {
            tasks.load(listOf(SuloTask("a", "Laporan", "Mekanika Fluida", now + 3 * 3_600), SuloTask("b", "Kuis", "Statika", now + 90_000)))
            courses.load(listOf(Course("1", "Mekanika Fluida"), Course("2", "Statika"), Course("3", "Kalkulus", followed = false, semester = 2)))
        }

        fun signIn(name: String = "Ikrar", same: Boolean = true) {
            entry.openSignIn(Account.SIKOLA)
            entry.signedIn(name, same)
        }

        val state get() = entry.current()
    }

    @Test
    fun nothingGoesOnBeforeSikola() = runTest {
        val w = World(this)
        w.entry.next()
        assertEquals(EntryStep.ACCOUNTS, w.state.step)
        assertEquals(listOf(false, true, true), w.state.accounts.map { it.optional })
        w.entry.openSignIn(Account.SIKOLA)
        assertEquals(Account.SIKOLA, w.state.signIn)
        w.entry.closeSignIn()
        assertNull(w.state.signIn)
        assertEquals("Belum masuk. Coba lagi kapan saja.", w.state.note)
        w.entry.openSignIn(Account.SIKOLA)
        assertEquals("", w.state.note)
        w.entry.closeSignIn(EntryNote.OFFLINE)
        assertTrue(w.state.note.startsWith("Tidak ada koneksi"))
    }

    @Test
    fun everyDeviceIsCalledByItsOwnName() {
        assertEquals(
            listOf("Datamu tetap di HP-mu", "Datamu tetap di perangkatmu", "Datamu tetap di iPhone-mu", "Datamu tetap di iPad-mu"),
            PhoneKind.entries.map(EntryTexts::yours),
        )
        PhoneKind.entries.filter { it != PhoneKind.ANDROID }.forEach { phone ->
            val said = listOf(
                EntryTexts.keptHere(phone), EntryTexts.safe(phone), EntryTexts.nicknameLine(phone), EntryTexts.otherLine(phone), EntryTexts.openWith(LockWay.ANDROID, phone),
                EntryTexts.lockGone(phone), EntryTexts.lockGoneLine(phone), EntryTexts.lockFirst(phone), EntryTexts.offerLine(phone), YouTexts.heldTitle(phone), HelpTexts.find("", phone),
            ).toString()
            assertFalse(Regex("\\bHP\\b") in said, said)
        }
    }

    @Test
    fun aFreshStartKeepsTheLettersItWasAskedFor() = runTest {
        val w = World(this, signedIn = true)
        w.you.textSize(TextSize.LARGEST)
        w.you.lock(true)
        w.you.begin()
        assertEquals(TextSize.LARGEST, w.you.current().settings.textSize)
        assertFalse(w.you.current().settings.lock)
    }

    @Test
    fun aNewStudentGetsToTheirTasks() = runTest {
        val w = World(this)
        w.signIn()
        assertEquals(listOf("", "Masuk", "Masuk"), w.state.accounts.map { it.button })
        w.entry.openSignIn(Account.NEOSIA)
        w.entry.signedIn("", true)
        assertEquals(listOf(Account.NEOSIA), w.connected)
        w.entry.next()
        runCurrent()
        assertEquals(EntryStep.PREPARING, w.state.step)
        assertEquals(listOf(PartStands.DONE, PartStands.NOW, PartStands.LATER, PartStands.LATER), w.state.parts.map { it.stands })
        w.answer.complete(true)
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(EntryStep.COURSES, w.state.step)
        assertEquals(listOf("Mekanika Fluida", "Statika") to listOf("Kalkulus"), w.state.courses.map { it.name } to w.state.older.map { it.name })
        assertEquals("Lanjut dengan 2 mata kuliah", w.state.coursesButton)
        assertEquals("Yang sedang berjalan sudah dipilih", w.state.coursesLine)
        assertEquals(1 to 4, w.state.at + 1 to w.state.of)
    }

    @Test
    fun atLeastOneCourseIsFollowedAndRowsStayWhereTheyAre() = runTest {
        val w = World(this)
        w.signIn()
        w.entry.next()
        w.answer.complete(true)
        advanceTimeBy(1_000)
        runCurrent()
        val lines = (w.state.courses + w.state.older).map { it.line }
        w.entry.toggleCourse("1")
        w.entry.toggleCourse("2")
        runCurrent()
        assertEquals(lines, (w.state.courses + w.state.older).map { it.line })
        assertEquals(2, w.state.courses.size)
        assertFalse(w.state.canGoOn)
        w.entry.next()
        assertEquals(EntryStep.COURSES, w.state.step)
        w.entry.toggleCourse("3")
        runCurrent()
        assertEquals(lines, (w.state.courses + w.state.older).map { it.line })
        assertEquals(1, w.state.older.size)
        w.entry.next()
        assertEquals(EntryStep.NICKNAME, w.state.step)
    }

    @Test
    fun aFailedReadingCanBeTriedAgainOrLeft() = runTest {
        val w = World(this)
        w.signIn()
        w.entry.next()
        w.answer.complete(false)
        runCurrent()
        assertTrue(w.state.failed)
        w.answer = CompletableDeferred()
        w.entry.again()
        runCurrent()
        assertFalse(w.state.failed)
        w.answer.complete(false)
        runCurrent()
        w.entry.withoutData()
        assertEquals(EntryStep.NICKNAME, w.state.step)
        assertEquals("Data SIKOLA belum terbaca", w.state.readyHead)
    }

    @Test
    fun theLastPageTellsWhatIsWaiting() = runTest {
        val w = World(this, EntryFlow(EntryStep.READY), signedIn = true)
        w.fill()
        w.you.saveProfile("Ikrar", null)
        runCurrent()
        assertEquals("Semua siap, Ikrar", w.state.readyTitle)
        assertEquals("2 tugas belum selesai" to "Terdekat hari ini pukul 16.48", w.state.readyHead to w.state.readyLine)
    }

    @Test
    fun leavingEndsAtTheSignInWithoutTheIntroduction() = runTest {
        val w = World(this, EntryFlow(EntryStep.FINISHED), signedIn = true)
        runCurrent()
        assertTrue(w.state.open)
        w.you.signOut()
        runCurrent()
        assertEquals(EntryStep.ACCOUNTS, w.state.step)
        assertFalse(w.state.open || w.state.canBack)
        w.signIn()
        runCurrent()
        assertEquals(EntryStep.ACCOUNTS, w.state.step)
        assertTrue(w.state.signedIn)
    }

    @Test
    fun anotherAccountChangesNothingUntilItIsConfirmed() = runTest {
        val w = World(this, EntryFlow(EntryStep.FINISHED), signedIn = true)
        w.fill()
        w.you.saveProfile("Ikrar", 2023)
        w.you.theme(ThemeChoice.DARK)
        w.you.showGrades(true)
        w.signIn("Contoh", same = false)
        assertTrue(w.state.other && w.state.open)
        assertEquals("Ikrar", w.you.current().name)
        w.entry.keepOld()
        assertEquals(2, w.tasks.all().size)
        w.signIn("Contoh", same = false)
        w.entry.useOther("Contoh")
        runCurrent()
        // Gone before anything of the new one is read.
        assertTrue(w.tasks.all().isEmpty() && w.courses.all().isEmpty())
        assertEquals(EntryStep.PREPARING, w.state.step)
        assertEquals("Contoh", w.you.current().name)
        val settings = w.you.current().settings
        assertEquals(ThemeChoice.DARK, settings.theme)
        assertFalse(settings.showsGrades)
        assertNull(settings.year)
    }

    @Test
    fun theLockComesOnlyAfterAMoment() = runTest {
        val w = World(this, EntryFlow(EntryStep.FINISHED), signedIn = true)
        val lock = LockStore(w.you, { boot }, backgroundScope)
        lock.away()
        assertEquals(LockShows.OPEN, lock.current().shows, "it is switched off")
        w.you.lock(true)
        lock.away()
        assertEquals(LockShows.COVERED, lock.current().shows)
        boot += 10
        lock.back()
        assertEquals(LockShows.OPEN, lock.current().shows)
        lock.away()
        boot += LockStore.GRACE_S
        lock.back()
        assertEquals(LockShows.LOCKED to 1, lock.current().run { shows to asks })
        lock.away()
        lock.back()
        assertEquals(LockShows.LOCKED, lock.current().shows, "a second leaving opens nothing")
        lock.answered(right = false, hasLock = true)
        assertEquals(LockShows.LOCKED, lock.current().shows)
        lock.answered(right = true, hasLock = false)
        assertEquals(LockShows.NO_LOCK, lock.current().shows)
        lock.answered(right = true, hasLock = true)
        assertEquals(LockShows.OPEN, lock.current().shows)
    }

    @Test
    fun settingTheDateBackDoesNotOpenIt() = runTest {
        val w = World(this, EntryFlow(EntryStep.FINISHED), signedIn = true)
        w.you.lock(true)
        val lock = LockStore(w.you, { boot }, backgroundScope)
        assertEquals(LockShows.LOCKED, lock.current().shows, "a start is always asked")
        lock.answered(right = true, hasLock = true)
        lock.away()
        boot += 4 * 3_600
        now += 5 // The date was set back to just after it was left.
        lock.back()
        assertEquals(LockShows.LOCKED, lock.current().shows)
        w.you.signOut()
        runCurrent()
        assertEquals(LockShows.OPEN, lock.current().shows)
    }
}
