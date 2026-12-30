package dev.ikrar.sulo.shared

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TodayStoreTest {
    private val zone = TimeZone.of("Asia/Makassar")
    private fun at(text: String) = LocalDateTime.parse(text).toInstant(zone).epochSeconds
    private fun date(text: String) = LocalDate.parse(text)

    /** The Monday that is drawn in Figma. */
    private var now = at("2026-11-16T13:48")

    private val fluid = Course("1", "Mekanika Fluida", slots = listOf(ClassSlot(0, 13 * 60, 14 * 60 + 40, "Ruang 105")), attendancePercent = 82)
    private val planning = Course("3", "Perencanaan Wilayah", slots = listOf(ClassSlot(1, 10 * 60 + 20, 12 * 60, "Ruang 105")), attendancePercent = 94)
    private val late = SuloTask("late", "Refleksi mingguan", "Etika Profesi", at("2026-11-14T12:00"))
    private val logbook = SuloTask("logbook", "Logbook pekan 3", "Praktikum Lapangan", at("2026-11-16T17:00"))
    private val report = SuloTask("report", "Laporan aliran pipa", "Mekanika Fluida", at("2026-11-16T20:40"))
    private val quiz = SuloTask("quiz", "Kuis pekan 5", "Perencanaan Wilayah", at("2026-11-17T23:59"), handIn = HandIn.ON_SIKOLA)
    private val open = SuloTask("open", "Ringkasan jurnal", "Hidrologi Terapan", null)
    private val all = listOf(open, quiz, report, logbook, late)

    private val campus = AcademicCalendar(
        listOf(
            AcademicEvent("uas", "Ujian final semester", AcademicKind.EXAM, date("2026-11-30"), date("2026-12-05")),
            AcademicEvent("libur", "Libur semester", AcademicKind.BREAK, date("2026-12-21"), date("2027-02-13")),
        ),
        listOf(Holiday("h", "Hari Contoh", date("2026-11-24"))),
        listOf(TeachingWeeks(List(16) { LocalDate.fromEpochDays(date("2026-08-31").toEpochDays() + 7 * it) })),
        lastDay = date("2027-06-30"), checkedOn = date("2026-11-15"), official = "",
    )
    private val neosia = StudyFacts(neosiaAt = at("2026-11-14T09:00"))

    private fun TestScope.today(
        tasks: List<SuloTask>? = all,
        courses: List<Course>? = listOf(fluid, planning),
        study: StudyFacts = neosia,
        scanOn: Boolean = true,
        academic: AcademicCalendar? = campus,
        loose: List<LooseClass> = emptyList(),
        greeting: Pair<String, String>? = null,
    ): TodayStore {
        val clock = SuloClock { now }
        val list = TaskListStore(clock, zone, tasks, backgroundScope, submitOn = true)
        val shelf = CourseStore(list, { _, _ -> true }, clock, zone, courses, backgroundScope, scanOn = scanOn)
        val calendar = CalendarStore(list, shelf, clock, zone, academic, loose, study.neosiaAt, backgroundScope)
        val told = greeting?.let { NoticeStore(list, NewsStore(list, shelf, clock, zone, emptyList(), backgroundScope), PhoneKind.entries.first(), clock, zone, backgroundScope, NoticeFacts(greeting = it)) }
        return TodayStore(list, shelf, calendar, clock, zone, study, backgroundScope, notices = told)
    }

    private fun Upcoming?.told() = this?.rows?.map { "${it.time} ${it.title}" }

    @Test
    fun aRunningClassLeadsAsDrawn() = runTest {
        val s = today().current()
        assertEquals("Senin, pekan ke-12", s.date)
        assertEquals(HeroKind.RUNNING, s.hero.kind)
        assertEquals(listOf("Sedang berlangsung", "Mekanika Fluida", "Ruang 105"), listOf(s.hero.chip, s.hero.title, s.hero.line))
        assertEquals("13.00", s.hero.from)
        assertEquals("52 menit lagi selesai", s.hero.left)
        assertEquals(48f / 100f, assertNotNull(s.hero.progress), 0.001f)
        assertEquals("Nanti hari ini", s.upcoming?.title)
        assertEquals("2 tenggat", s.upcoming?.count)
        assertEquals(listOf("17.00 Logbook pekan 3", "20.40 Laporan aliran pipa"), s.upcoming.told())
        assertEquals(listOf("Terlambat 2 hari", "Besok", "Tanpa tenggat"), s.unfinished.map { it.due })
        assertEquals("Lihat semua 5", s.allLabel)
    }

    @Test
    fun theLockScreenGetsTheClassThatIsOn() = runTest {
        val on = assertNotNull(today().classNow())
        assertEquals(listOf("Mekanika Fluida", "MF", "Ruang 105", "14.40"), listOf(on.title, on.initials, on.room, on.until))
        assertEquals(at("2026-11-16T13:00") to at("2026-11-16T14:40"), on.start to on.end)
        assertTrue(on.scan)
        assertFalse(assertNotNull(today(scanOn = false).classNow()).scan)
        val covered = today()
        covered.follow(Settings(privacy = true), held = false)
        assertNull(covered.classNow())
        now = at("2026-11-16T14:40")
        assertNull(today().classNow())
        now = at("2026-11-23T13:00")
        assertTrue(on.key != today().classNow()?.key)
    }

    @Test
    fun widgetsGetWhatOthersMaySee() = runTest {
        val w = assertNotNull(today().widgets())
        assertEquals(listOf("logbook", "report", "quiz", "late", "open"), w.tasks.map { it.id })
        assertEquals(5, w.openTasks)
        assertEquals("2026-11-01" to "2026-12-31", w.days.first().key to w.days.last().key)
        val monday = w.days.first { it.key == "2026-11-16" }
        assertEquals(at("2026-11-16T00:00"), monday.start)
        assertEquals("Pekan ke-12", monday.week)
        assertEquals(2, monday.deadlines)
        val meeting = monday.classes.single()
        assertEquals(listOf("Mekanika Fluida", "MF", "Ruang 105", "13.00", "14.40", "1"), listOf(meeting.title, meeting.initials, meeting.room, meeting.from, meeting.until, meeting.course))
        assertEquals(at("2026-11-16T13:00") to at("2026-11-16T14:40"), meeting.start to meeting.end)
        val holiday = w.days.first { it.key == "2026-11-24" }
        assertEquals("Hari Contoh", holiday.holiday)
        assertTrue(holiday.classes.isEmpty())
        assertTrue(w.days.first { it.key == "2026-12-01" }.exam)
        assertTrue(w.hasTimetable)
        assertFalse(assertNotNull(today(courses = emptyList(), study = StudyFacts()).widgets()).hasTimetable)
    }

    @Test
    fun attendanceIsOnlyMissingWhenJustRead() = runTest {
        val notYet = Meeting("m", 12, at("2026-11-16T13:00"), MeetingStatus.NOT_YET)
        fun card(course: Course) = today(courses = listOf(course)).current().card!!
        assertEquals("Cek presensi", card(fluid).title)
        assertEquals("Cek presensi", card(fluid.copy(meetings = listOf(notYet), meetingsReadAt = at("2026-11-16T09:00"))).title)
        val missing = card(fluid.copy(meetings = listOf(notYet), meetingsReadAt = at("2026-11-16T13:30")))
        assertEquals("Presensi belum tercatat", missing.title)
        assertEquals(listOf(TodayAction.SCAN, TodayAction.CODE), listOf(missing.main?.action, missing.other?.action))
        val there = card(fluid.copy(meetings = listOf(notYet.copy(status = MeetingStatus.PRESENT)), meetingsReadAt = at("2026-11-16T13:30")))
        assertEquals("Presensi tercatat", there.title)
        assertEquals(TodayAction.COURSE, there.main?.action)
    }

    @Test
    fun withScanningOffNobodyIsSentToTheCamera() = runTest {
        val card = today(scanOn = false).current().card!!
        assertEquals(TodayAction.COURSE, card.main?.action)
        assertNull(card.other)
    }

    @Test
    fun aClassTenMinutesAwayCountsAsNow() = runTest {
        now = at("2026-11-16T12:50")
        val s = today().current()
        assertEquals(HeroKind.RUNNING, s.hero.kind)
        assertEquals("Mulai 10 menit lagi", s.hero.chip)
        assertNull(s.hero.progress)
    }

    @Test
    fun withinTheHourItCountsDown() = runTest {
        now = at("2026-11-16T12:25")
        val s = today().current()
        assertEquals(HeroKind.SOON, s.hero.kind)
        assertEquals("35 menit lagi", s.hero.chip)
        assertEquals("Mulai 13.00, Ruang 105", s.hero.line)
        assertEquals("Logbook pekan 3", s.card?.title)
        val fresh = fluid.copy(materials = listOf(MaterialWeek("Pekan ke-12", listOf(Material("m", "Modul 6.pdf")), fresh = true)))
        val card = today(courses = listOf(fresh)).current().card!!
        assertEquals(listOf("Materi baru", "Modul 6"), listOf(card.title, card.line))
        assertEquals(TodayAction.COURSE, card.main?.action)
    }

    private val withFresh = fluid.copy(materials = listOf(MaterialWeek("Pekan ke-12", listOf(Material("m", "Modul 6.pdf")), fresh = true)))

    @Test
    fun aDeadlineWithinThreeHoursComesBeforeNewMaterial() = runTest {
        now = at("2026-11-16T12:25")
        fun title(due: String) = today(listOf(SuloTask("logbook", "Logbook pekan 3", "Praktikum Lapangan", at(due))), listOf(withFresh)).current().card?.title
        assertEquals("Logbook pekan 3", title("2026-11-16T12:55"))
        assertEquals("Logbook pekan 3", title("2026-11-16T15:25"))
        assertEquals("Materi baru", title("2026-11-16T15:26"))
    }

    @Test
    fun onceThereTheCardMovesOn() = runTest {
        now = at("2026-11-16T13:48")
        fun title(status: MeetingStatus, course: Course, due: String = "2026-11-16T20:40") = today(
            listOf(SuloTask("logbook", "Logbook pekan 3", "Praktikum Lapangan", at(due))),
            listOf(course.copy(meetings = listOf(Meeting("m", 12, at("2026-11-16T13:00"), status)), meetingsReadAt = at("2026-11-16T13:30"))),
        ).current().card?.title
        assertEquals("Materi baru", title(MeetingStatus.PRESENT, withFresh))
        assertEquals("Logbook pekan 3", title(MeetingStatus.PRESENT, withFresh, due = "2026-11-16T15:00"))
        assertEquals("Presensi tercatat", title(MeetingStatus.PRESENT, fluid))
        assertEquals("Presensi belum tercatat", title(MeetingStatus.NOT_YET, withFresh, due = "2026-11-16T15:00"), "nothing comes before the scan")
        assertEquals("Presensi tercatat", title(MeetingStatus.ABSENT, withFresh), "this has to be known")
    }

    @Test
    fun materialThatWasOpenedIsNoLongerNew() = runTest {
        now = at("2026-11-16T12:25")
        val clock = SuloClock { now }
        val list = TaskListStore(clock, zone, all, backgroundScope, submitOn = true)
        val shelf = CourseStore(list, { _, _ -> true }, clock, zone, listOf(withFresh), backgroundScope)
        val calendar = CalendarStore(list, shelf, clock, zone, campus, emptyList(), neosia.neosiaAt, backgroundScope)
        val s = TodayStore(list, shelf, calendar, clock, zone, neosia, backgroundScope)
        assertEquals("Materi baru", s.current().card?.title)
        shelf.opened("1")
        s.look()
        assertEquals("Logbook pekan 3", s.current().card?.title)
    }

    @Test
    fun theCardStandsStillWhileSikolaIsRead() = runTest {
        now = at("2026-11-16T12:25")
        val clock = SuloClock { now }
        val done = kotlinx.coroutines.CompletableDeferred<Unit>()
        val list = TaskListStore(clock, zone, all, backgroundScope, submitOn = true, fetch = { done.await(); true })
        val shelf = CourseStore(list, { _, _ -> true }, clock, zone, listOf(fluid), backgroundScope)
        val calendar = CalendarStore(list, shelf, clock, zone, campus, emptyList(), neosia.neosiaAt, backgroundScope)
        val s = TodayStore(list, shelf, calendar, clock, zone, neosia, backgroundScope)
        list.refresh()
        s.look()
        shelf.load(listOf(withFresh))
        s.look()
        assertEquals("Logbook pekan 3", s.current().card?.title, "the finger may be on its way to this button")
        s.finish("logbook")
        assertEquals("Materi baru", s.current().card?.title, "but a task that is done is never offered again")
        done.complete(Unit)
        runCurrent()
        assertFalse(s.current().refreshing)
        assertEquals("Materi baru", s.current().card?.title)
    }

    @Test
    fun laterTodayWaitsCalmly() = runTest {
        now = at("2026-11-16T09:00")
        val s = today().current()
        assertEquals(HeroKind.LATER, s.hero.kind)
        assertEquals("Kelas berikutnya", s.hero.chip)
        assertEquals("Mulai 13.00, Ruang 105", s.hero.line)
        assertEquals(TodayAction.HAND_IN, s.card?.main?.action)
        assertEquals("Praktikum Lapangan, hari ini 17.00", s.card?.line)
        // The task on the card is not told again under it.
        assertEquals(listOf("20.40 Laporan aliran pipa"), s.upcoming.told())
        assertFalse(s.unfinished.any { it.id == "logbook" })
    }

    @Test
    fun afterClassTheDeadlineOfTodayLeads() = runTest {
        now = at("2026-11-16T15:05")
        val s = today().current()
        assertEquals(HeroKind.DONE, s.hero.kind)
        assertEquals(listOf("Kelas hari ini selesai", "Logbook pekan 3", "Tenggat 17.00, 1 jam 55 menit lagi"), listOf(s.hero.chip, s.hero.title, s.hero.line))
        assertEquals("Berikutnya", s.upcoming?.title)
        assertEquals(listOf("20.40 Laporan aliran pipa", "Besok Perencanaan Wilayah", "Besok Kuis pekan 5"), s.upcoming.told())
        assertFalse(s.unfinished.any { it.id == "logbook" || it.id == "report" || it.id == "quiz" })
    }

    @Test
    fun withNothingLeftItSaysRest() = runTest {
        now = at("2026-11-16T21:15")
        val s = today(tasks = listOf(quiz, logbook.copy(done = true, handedInAt = at("2026-11-16T16:00")))).current()
        assertEquals(listOf("Hari ini beres", "Selamat istirahat", "Satu kelas selesai, satu tugas terkumpul"), listOf(s.hero.chip, s.hero.title, s.hero.line))
        assertEquals("Besok mulai 10.20", s.card?.title)
        assertEquals("Perencanaan Wilayah, Ruang 105", s.card?.line)
        assertNull(s.card?.main)
        assertEquals("Besok", s.upcoming?.title)
        assertEquals("1 tenggat", s.upcoming?.count)
    }

    @Test
    fun aFreeDayNamesTheNextClass() = runTest {
        now = at("2026-11-21T10:05")
        val s = today(tasks = listOf(late)).current()
        assertEquals(HeroKind.FREE, s.hero.kind)
        assertEquals(listOf("Akhir pekan", "Tidak ada kelas", ""), listOf(s.hero.chip, s.hero.title, s.hero.line))
        assertEquals("Senin mulai 13.00", s.card?.title)
        assertNull(s.upcoming)
        now = at("2026-11-18T10:05")
        assertEquals("Hari tanpa kelas", today().current().hero.chip)
        // With something due today the card is a task, and the line names the class.
        val due = quiz.copy(dueAt = at("2026-11-18T20:00"))
        assertTrue(today(tasks = listOf(due)).current().hero.line.startsWith("Kelas berikutnya"))
    }

    @Test
    fun aHolidayIsNotAFreeDayAndCallsNoClass() = runTest {
        now = at("2026-11-24T10:05")
        val s = today(tasks = emptyList()).current()
        assertEquals(HeroKind.HOLIDAY, s.hero.kind)
        assertEquals("Selasa, 24 November", s.date)
        assertEquals(listOf("Hari libur", "Hari Contoh", "Tidak ada kelas hari ini"), listOf(s.hero.chip, s.hero.title, s.hero.line))
        // Tuesday's class falls on the holiday, so the one after it is named.
        now = at("2026-11-23T20:00")
        assertEquals("30 November mulai 13.00", today(tasks = emptyList()).current().card?.title)
    }

    @Test
    fun aGreetingStandsOnlyOnADayWithoutClassesAndKeepsTheCard() = runTest {
        val said = "Selamat Idulfitri" to "Mohon maaf lahir dan batin"
        fun words(store: TodayStore) = store.current().hero.let { listOf(it.chip, it.title, it.line) }
        now = at("2026-11-24T10:05")
        val holiday = today(tasks = emptyList(), greeting = said)
        assertEquals(listOf("Hari libur", said.first, said.second), words(holiday))
        assertEquals("Senin mulai 13.00", holiday.current().card?.title)
        now = at("2026-11-21T10:05")
        assertEquals(listOf("Akhir pekan", said.first, said.second), words(today(greeting = said)))
        // A class, a finished day and a deadline without a timetable are the student's own.
        for (day in listOf("2026-11-16T13:48", "2026-11-16T09:00", "2026-11-16T18:00")) {
            now = at(day)
            assertEquals(words(today()), words(today(greeting = said)), day)
        }
        val bare = listOf(fluid.copy(slots = emptyList()))
        assertEquals(words(today(courses = bare, study = StudyFacts())), words(today(courses = bare, study = StudyFacts(), greeting = said)))
    }

    @Test
    fun withoutATimetableTheDeadlineLeadsAndNeosiaIsOffered() = runTest {
        val bare = listOf(fluid.copy(slots = emptyList()))
        val s = today(courses = bare, study = StudyFacts()).current()
        assertEquals(HeroKind.NO_TIMETABLE, s.hero.kind)
        assertEquals(listOf("Tenggat terdekat", "Logbook pekan 3", "Hari ini 17.00, 3 jam lagi"), listOf(s.hero.chip, s.hero.title, s.hero.line))
        assertEquals(TodayAction.CONNECT_NEOSIA, s.card?.main?.action)
        assertTrue(s.study.isEmpty())
        val none = today(tasks = listOf(open), courses = bare, study = StudyFacts()).current()
        assertEquals("Tidak ada tenggat", none.hero.title)
        // Connected, and still no class: that is a free day, not an invitation.
        assertEquals(HeroKind.FREE, today(courses = bare).current().hero.kind)
    }

    private val krs = KrsFacts(date("2027-01-04"), date("2027-02-12"), paid = true, survey = false, credits = 24, chosen = false, sent = false, approved = false, adviser = "Dr. Contoh Empat", semester = "Semester Akhir 2026/2027")

    @Test
    fun krsSeasonTakesTheTopOnlyWithoutAClass() = runTest {
        now = at("2027-01-04T10:05")
        val s = today(tasks = emptyList(), study = neosia.copy(neosiaAt = now, krs = krs)).current()
        assertEquals(HeroKind.KRS, s.hero.kind)
        assertEquals(listOf("KRS sudah dibuka", "39 hari lagi", "Pengisian KRS ditutup 12 Februari"), listOf(s.hero.chip, s.hero.title, s.hero.line))
        assertEquals("Isi survei dosen di NEOSIA", s.card?.line)
        assertEquals(listOf(StepState.DONE, StepState.ACTION, StepState.DONE, StepState.WAITING), s.krs?.steps?.map { it.state })
        assertEquals("Data 4 Januari", s.krs?.read)
        now = at("2027-02-12T10:05")
        assertEquals("Hari terakhir", today(study = neosia.copy(krs = krs)).current().hero.title)
        now = at("2026-12-22T10:05")
        val before = today(study = neosia.copy(krs = krs)).current().hero
        assertEquals(listOf("KRS segera dibuka", "13 hari lagi", "Pengisian KRS dibuka 4 Januari 2027"), listOf(before.chip, before.title, before.line))
        now = at("2026-11-16T13:48")
        val early = krs.copy(start = date("2026-11-10"))
        assertEquals(HeroKind.RUNNING, today(study = neosia.copy(krs = early)).current().hero.kind)
        now = at("2027-01-05T10:05")
        assertEquals(HeroKind.FREE, today(study = neosia.copy(krs = krs.copy(chosen = true, sent = true, approved = true))).current().hero.kind)
    }

    @Test
    fun theDayTurnsAtMidnight() = runTest {
        now = at("2026-11-16T23:59")
        val store = today(tasks = listOf(quiz))
        assertEquals(HeroKind.DONE, store.current().hero.kind)
        now = at("2026-11-17T00:01")
        store.look()
        assertEquals("Selasa, pekan ke-12", store.current().date)
        assertEquals(HeroKind.LATER, store.current().hero.kind)
        assertEquals("Perencanaan Wilayah", store.current().hero.title)
    }

    @Test
    fun ofTwoClassesTheOneThatBeganLastCounts() = runTest {
        val second = planning.copy(slots = listOf(ClassSlot(0, 13 * 60 + 30, 15 * 60, "Ruang 203")))
        assertEquals("Perencanaan Wilayah", today(courses = listOf(fluid, second)).current().hero.title)
    }

    @Test
    fun gradesStayCoveredUntilAsked() = runTest {
        val store = today(study = neosia.copy(gpa = "3,54", creditsDone = 86, creditsAll = 144, mkpkDone = 8, mkpkAll = 20))
        assertEquals(listOf("", ""), store.current().study.map { it.value })
        assertEquals(listOf("IPK disembunyikan", "MKPK disembunyikan"), store.current().study.map { it.spoken })
        assertEquals(0f, store.current().study[1].share)
        store.toggleStudy()
        assertEquals(listOf("3,54", "8 SKS"), store.current().study.map { it.value })
        assertEquals(86f / 144f, store.current().study[0].share, 0.001f)
    }

    @Test
    fun theSemesterAndTheWeekAhead() = runTest {
        val s = today().current()
        val semester = assertNotNull(s.semester)
        assertEquals("Pekan ke-12 dari 16", semester.count)
        assertEquals(listOf(WeekPart.PAST, WeekPart.NOW, WeekPart.AHEAD), listOf(semester.weeks[0].part, semester.weeks[11].part, semester.weeks[12].part))
        assertTrue(semester.weeks[13].exam)
        assertEquals(listOf("Presensi", "88%", "Terendah 82%", "Mekanika Fluida"), semester.tiles[0].run { listOf(label, value, line, more) })
        assertEquals(listOf("Ujian final", "14 hari", "30 Nov sampai 5 Desember"), semester.tiles[1].run { listOf(label, value, line) })
        assertEquals(listOf("16", "17", "18", "19", "20", "21", "22"), s.days.map { it.number })
        assertEquals(listOf(2, 1, 0, 0, 0, 0, 0), s.days.map { it.dots })
        assertEquals("3 tenggat", s.daysCount)
    }

    @Test
    fun loadingIsNeverAnEmptyDay() = runTest {
        assertTrue(today(tasks = null).current().loading)
        assertTrue(today(courses = null).current().loading)
        assertFalse(today().current().loading)
    }

    @Test
    fun noTasksAtAllSaysSo() = runTest {
        assertTrue(today(tasks = emptyList(), courses = listOf(fluid)).current().noTasks)
        assertFalse(today().current().noTasks)
    }

    @Test
    fun aTickedTaskLeavesThePage() = runTest {
        val store = today()
        store.finish("late")
        runCurrent()
        assertFalse(store.current().unfinished.any { it.id == "late" })
    }
}
