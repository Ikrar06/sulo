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
class CalendarStoreTest {
    private val zone = TimeZone.of("Asia/Makassar")
    private fun at(text: String, zone: TimeZone = this.zone) = LocalDateTime.parse(text).toInstant(zone).epochSeconds
    private fun date(text: String) = LocalDate.parse(text)

    /** The Monday that is drawn in Figma. */
    private var now = at("2026-11-16T13:48")

    private val fluid = Course("1", "Mekanika Fluida", slots = listOf(ClassSlot(0, 13 * 60, 15 * 60 + 30, "Ruang 105")), materials = listOf(MaterialWeek("Pekan ke-12", listOf(Material("m", "Modul.pdf")))))
    private val statistics = Course("6", "Statistika")
    private val hidden = Course("9", "Fisika Dasar", followed = false, slots = listOf(ClassSlot(0, 8 * 60, 9 * 60)))

    private val logbook = SuloTask("logbook", "Logbook pekan 3", "Praktikum Lapangan", at("2026-11-16T17:00"))
    private val report = SuloTask("report", "Laporan aliran pipa", "Mekanika Fluida", at("2026-11-16T20:40"))
    private val done = SuloTask("done", "Sudah beres", "Mekanika Fluida", at("2026-11-17T20:40"), done = true)
    private val later = SuloTask("later", "Kuis", "Mekanika Fluida", at("2026-12-03T20:40"))

    private val exam = AcademicEvent("uas", "Ujian final semester", AcademicKind.EXAM, date("2026-11-30"), date("2026-12-05"))
    private val pause = AcademicEvent("libur", "Libur semester", AcademicKind.BREAK, date("2026-12-07"), date("2027-02-13"))
    private val kkn = AcademicEvent("kkn", "Kuliah Kerja Nyata", AcademicKind.OTHER, date("2026-12-01"), date("2027-02-28"), estimate = true)
    private val graduation = AcademicEvent("wisuda", "Wisuda", AcademicKind.GRADUATION, date("2026-11-24"), date("2026-11-26"))
    private val campus = AcademicCalendar(
        listOf(pause, exam, kkn, graduation),
        listOf(Holiday("natal", "Hari Raya Natal", date("2026-12-25"))),
        listOf(TeachingWeeks(List(16) { LocalDate.fromEpochDays(date("2026-08-31").toEpochDays() + 7 * it) })),
        lastDay = date("2027-06-30"), checkedOn = date("2026-11-15"), official = "",
    )

    private class Stores(val tasks: TaskListStore, val courses: CourseStore, val calendar: CalendarStore)

    private fun TestScope.stores(
        tasks: List<SuloTask>? = listOf(logbook, report, done, later),
        courses: List<Course>? = listOf(fluid, statistics, hidden),
        academic: AcademicCalendar? = campus,
        loose: List<LooseClass> = emptyList(),
        readAt: Long? = at("2026-11-14T09:00"),
        zone: TimeZone = this@CalendarStoreTest.zone,
    ): Stores {
        val clock = SuloClock { now }
        val list = TaskListStore(clock, zone, tasks, backgroundScope)
        val study = CourseStore(list, { _, _ -> true }, clock, zone, courses, backgroundScope)
        return Stores(list, study, CalendarStore(list, study, clock, zone, academic, loose, readAt, backgroundScope))
    }

    private fun CalendarStore.cell(key: String) = state.value.weeks.flatten().first { it.key == key }
    private fun CalendarStore.listed() = state.value.sections.associate { it.key to it.timed.map { row -> row.title } + it.dated.map { row -> row.title } }

    @Test
    fun todayOpensAsDrawn() = runTest {
        val s = stores().calendar.state.value
        assertEquals("November", s.title)
        assertEquals("Pekan ke-12, jadwal per 14 November", s.line)
        assertEquals("Senin, 16 November", s.day.title)
        assertEquals(listOf("13.00 Mekanika Fluida Ruang 105", "17.00 Logbook pekan 3 Tenggat, Praktikum Lapangan", "20.40 Laporan aliran pipa Tenggat, Mekanika Fluida"), s.day.timed.map { "${it.time} ${it.title} ${it.line}" })
        assertEquals(listOf(true, false, false), s.day.timed.map { it.now })
        assertEquals(DatedRow("uas", "Ujian final semester", "30 November sampai 5 Desember"), s.day.ahead)
        assertEquals("14 hari lagi", s.day.aheadIn)
        assertFalse(s.away)
    }

    @Test
    fun theMonthStartsOnMondayAndCoversWholeWeeks() = runTest {
        val s = stores().calendar
        val weeks = s.state.value.weeks
        assertEquals(6, weeks.size)
        assertTrue(weeks.all { it.size == 7 })
        assertEquals("2026-10-26", weeks.first().first().key)
        assertEquals("2026-12-06", weeks.last().last().key)
        assertFalse(s.cell("2026-10-31").inMonth)
        assertTrue(s.cell("2026-11-01").inMonth)
    }

    @Test
    fun aMonthCanHaveFourFiveOrSixWeeks() {
        assertEquals(4, monthDays(date("2027-02-01")).size)
        assertEquals(5, monthDays(date("2026-12-01")).size)
        assertEquals(6, monthDays(date("2026-11-01")).size)
    }

    @Test
    fun dotsAreOpenDeadlinesUpToThree() = runTest {
        val many = List(5) { SuloTask("t$it", "Tugas $it", "Mekanika Fluida", at("2026-11-20T10:00")) }
        val s = stores(tasks = many + logbook + report + done).calendar
        assertEquals(2, s.cell("2026-11-16").dots)
        assertEquals(0, s.cell("2026-11-17").dots)
        assertEquals(3, s.cell("2026-11-20").dots)
        assertEquals("Jumat, 20 November, 5 tenggat", s.cell("2026-11-20").spoken)
    }

    @Test
    fun theExamBandRoundsItsEndsInEveryRow() = runTest {
        val s = stores().calendar
        assertEquals(listOf(Band.FIRST, Band.MIDDLE, Band.MIDDLE, Band.MIDDLE, Band.MIDDLE, Band.LAST, Band.NONE), s.state.value.weeks.last().map { it.band })
        val long = campus.copy(events = listOf(exam.copy(start = date("2026-11-20"), end = date("2026-11-23"))))
        val over = stores(academic = long).calendar
        assertEquals(listOf(Band.FIRST, Band.MIDDLE, Band.LAST, Band.ALONE), listOf("20", "21", "22", "23").map { over.cell("2026-11-$it").band })
    }

    @Test
    fun choosingADayShowsItAndTodayBringsItBack() = runTest {
        val s = stores().calendar
        s.choose("2026-11-21")
        assertEquals("Sabtu, 21 November", s.state.value.day.title)
        assertTrue(s.state.value.day.empty)
        assertEquals("Tanpa kelas dan tenggat.", s.state.value.emptyHint)
        assertNull(s.state.value.day.ahead)
        assertTrue(s.cell("2026-11-16").today && !s.cell("2026-11-16").chosen)
        assertTrue(s.state.value.away)
        s.goToday()
        assertTrue(s.cell("2026-11-16").chosen)
        assertFalse(s.state.value.away)
    }

    @Test
    fun aDayOfAnotherMonthBringsThatMonth() = runTest {
        val s = stores().calendar
        s.choose("2026-12-03")
        assertEquals("Desember", s.state.value.title)
        assertEquals("Kamis, 3 Desember", s.state.value.day.title)
        assertEquals(listOf("Ujian final semester"), s.state.value.day.dated.map { it.title })
        s.previous()
        assertEquals("2026-11-16", s.state.value.day.key)
    }

    @Test
    fun turningMonthsChoosesTheFirstAndNamesAnotherYear() = runTest {
        val s = stores().calendar
        s.next()
        s.next()
        assertEquals("Jan 2027", s.state.value.title)
        assertEquals("Jumat, 1 Januari 2027", s.state.value.day.title)
        assertEquals("7 Desember sampai 13 Februari 2027", s.state.value.day.dated.single().line)
        repeat(3) { s.previous() }
        assertEquals("Oktober", s.state.value.title)
    }

    @Test
    fun aSwipeTurnsToTheMonthThatWasAlreadyThere() = runTest {
        val s = stores().calendar
        val beside = s.month(s.state.value.month + 2)
        assertEquals("2026-12-28", beside.first().first().key)
        s.turnTo(s.state.value.month + 2)
        assertEquals("Jan 2027", s.state.value.title)
        assertEquals(beside.flatten().map { it.key }, s.state.value.weeks.flatten().map { it.key })
        s.choose("2027-01-09")
        s.turnTo(s.state.value.month)
        assertEquals("2027-01-09", s.state.value.day.key, "a swipe that comes back keeps the day")
    }

    @Test
    fun theSheetKnowsWhenATaskIsDue() = runTest {
        val s = stores(tasks = listOf(report, SuloTask("free", "Bebas", "Statistika", null))).tasks
        assertEquals("Hari ini, 20.40", s.addQuestion("report")!!.due)
        assertNull(s.addQuestion("free"))
    }

    @Test
    fun aClassNeedsATeachingWeekAndAFollowedCourse() = runTest {
        val s = stores().calendar
        s.choose("2026-11-23")
        assertEquals(listOf("Mekanika Fluida"), s.state.value.day.timed.map { it.title })
        s.choose("2026-12-28")
        assertTrue(s.state.value.day.timed.isEmpty())
        s.choose("2026-08-24")
        assertTrue(s.state.value.day.timed.isEmpty())
    }

    @Test
    fun aClassOnAHolidaySaysSo() = runTest {
        val s = stores(academic = campus.copy(holidays = listOf(Holiday("x", "Hari libur", date("2026-11-23"))))).calendar
        s.choose("2026-11-23")
        assertEquals("Ruang 105, bertepatan dengan hari libur", s.state.value.day.timed.single().line)
        assertEquals("Libur nasional", s.state.value.day.dated.single().line)
        assertTrue(s.cell("2026-11-23").holiday)
    }

    @Test
    fun theListStartsTodayAndGroupsByDay() = runTest {
        val s = stores().calendar
        s.select(CalendarView.LIST)
        val sections = s.state.value.sections
        assertEquals(listOf("Hari ini", "Senin", "Selasa", "Senin"), sections.map { it.title })
        assertEquals("16 November", sections.first().date)
        assertEquals(listOf("Mekanika Fluida", "Logbook pekan 3", "Laporan aliran pipa"), s.listed()["2026-11-16"])
        assertEquals(listOf("Mekanika Fluida", "Ujian final semester"), s.listed()["2026-11-30"])
    }

    @Test
    fun atTheEndOfAMonthTheListStillHasTwoWeeks() = runTest {
        now = at("2026-11-28T09:00")
        val s = stores().calendar
        s.select(CalendarView.LIST)
        assertTrue("2026-12-03" in s.listed())
        assertEquals("Perkiraan Desember sampai Februari 2027", s.state.value.sections.first { it.key == "2026-12-01" }.dated.single().line)
    }

    @Test
    fun filtersShowOnlyTheirOwnAndExamsLookAhead() = runTest {
        val s = stores().calendar
        s.select(CalendarView.LIST)
        s.select(CalendarFilter.TASKS)
        assertEquals(mapOf("2026-11-16" to listOf("Logbook pekan 3", "Laporan aliran pipa")), s.listed())
        s.select(CalendarFilter.CLASSES)
        assertEquals(setOf("Mekanika Fluida"), s.listed().values.flatten().toSet())
        s.select(CalendarFilter.HOLIDAYS)
        assertEquals(mapOf("2026-12-07" to listOf("Libur semester"), "2026-12-25" to listOf("Hari Raya Natal")), s.listed())
        s.select(CalendarFilter.EXAMS)
        assertEquals(mapOf("2026-11-30" to listOf("Ujian final semester")), s.listed())
        s.next()
        assertEquals(setOf("2026-12-01"), s.listed().keys, "still going on when the month begins")
        s.previous()
        s.previous()
        assertTrue(s.listed().isEmpty())
    }

    @Test
    fun theCampusFilterFindsEverythingFromTheCampus() = runTest {
        val s = stores().calendar
        s.select(CalendarView.LIST)
        s.select(CalendarFilter.ACADEMIC)
        val listed = s.listed().values.flatten()
        assertTrue("Ujian final semester" in listed && "Libur semester" in listed)
        // Neither a class, a deadline nor a national holiday is the campus's own date.
        assertTrue(s.state.value.sections.all { it.timed.isEmpty() })
        assertFalse("Hari Raya Natal" in listed)
        assertTrue(s.listed().keys.any { it > "2026-12-31" } || listed.size > 2, "it looks past the month")
    }

    @Test
    fun aPastMonthIsShownWhole() = runTest {
        val old = SuloTask("old", "Tugas lama", "Mekanika Fluida", at("2026-10-02T10:00"))
        val s = stores(tasks = listOf(old)).calendar
        s.select(CalendarView.LIST)
        s.select(CalendarFilter.TASKS)
        s.previous()
        assertEquals(mapOf("2026-10-02" to listOf("Tugas lama")), s.listed())
        assertEquals("Jumat", s.state.value.sections.single().title)
    }

    @Test
    fun theLineFollowsTheCampusCalendar() = runTest {
        fun line(day: String, academic: AcademicCalendar? = campus, courses: List<Course> = listOf(fluid)): String {
            now = at("${day}T10:00")
            return stores(academic = academic, courses = courses).calendar.state.value.line
        }
        assertEquals("Kuliah mulai 31 Agustus", line("2026-08-20"))
        assertEquals("Libur semester", line("2027-01-10", campus.copy(semesters = emptyList())))
        assertEquals("Di luar masa kuliah", line("2027-03-20"))
        assertEquals("Kalender akademik yang baru belum ada", line("2027-07-02"))
        assertEquals("Pekan ke-12", line("2026-11-16", courses = listOf(statistics)))
        assertEquals("Jadwal per 14 November", line("2026-11-16", academic = null))
    }

    @Test
    fun theLineSpeaksOfTheChosenDay() = runTest {
        val s = stores().calendar
        s.choose("2026-11-23")
        assertEquals("Pekan ke-13, jadwal per 14 November", s.state.value.line)
        s.choose("2027-03-20")
        assertEquals("Di luar masa kuliah", s.state.value.line)
        s.goToday()
        assertEquals("Pekan ke-12, jadwal per 14 November", s.state.value.line)
    }

    @Test
    fun withoutTheCampusFileDeadlinesAndClassesRemain() = runTest {
        val s = stores(academic = null, readAt = null).calendar
        assertEquals(3, s.state.value.day.timed.size)
        assertNull(s.state.value.day.ahead)
        assertEquals("", s.state.value.line)
    }

    @Test
    fun theDayTurnsWithThePhoneNotWithMakassar() = runTest {
        now = at("2026-11-16T23:30")
        val jakarta = stores(zone = TimeZone.of("Asia/Jakarta")).calendar
        assertEquals("2026-11-16", jakarta.state.value.day.key)
        val tokyo = stores(zone = TimeZone.of("Asia/Tokyo")).calendar
        assertEquals("2026-11-17", tokyo.state.value.day.key)
    }

    @Test
    fun pastMidnightTodayMovesOnButAChosenDayStays() = runTest {
        val s = stores().calendar
        now = at("2026-11-17T00:05")
        s.look()
        assertEquals("Selasa, 17 November", s.state.value.day.title)
        s.choose("2026-11-20")
        now = at("2026-11-18T00:05")
        s.look()
        assertEquals("2026-11-20", s.state.value.day.key)
    }

    @Test
    fun aRunningClassStopsRunning() = runTest {
        val s = stores().calendar
        now = at("2026-11-16T15:30")
        s.look()
        assertFalse(s.state.value.day.timed.first().now)
    }

    @Test
    fun tickingATaskTakesItsDotAway() = runTest {
        val s = stores()
        runCurrent()
        s.tasks.toggleDone("report")
        runCurrent()
        assertEquals(1, s.calendar.cell("2026-11-16").dots)
        assertEquals(listOf("class", "task"), s.calendar.state.value.day.timed.map { it.id.substringBefore('-') })
    }

    @Test
    fun aNicknameAndUnfollowingReachTheCalendar() = runTest {
        val s = stores()
        runCurrent()
        s.courses.rename("1", "Mekflu")
        runCurrent()
        assertEquals("Mekflu", s.calendar.state.value.day.timed.first().title)
        s.courses.follow("1", false)
        runCurrent()
        assertEquals(listOf("Logbook pekan 3"), s.calendar.state.value.day.timed.map { it.title })
    }

    @Test
    fun loadingUntilBothAreRead() = runTest {
        assertTrue(stores(tasks = null).calendar.state.value.loading)
        val s = stores(courses = null)
        assertTrue(s.calendar.state.value.loading)
        s.courses.load(listOf(fluid))
        runCurrent()
        assertFalse(s.calendar.state.value.loading)
    }

    private val applied = LooseClass("k1", "Statistika Terapan", listOf(ClassSlot(2, 8 * 60, 9 * 60 + 40, "Ruang 201")), "Contoh Tiga, S.Si., M.Si.")

    @Test
    fun aLooseClassAsksWhichCourseItIs() = runTest {
        val s = stores(loose = listOf(applied))
        s.calendar.choose("2026-11-18")
        val row = s.calendar.state.value.day.timed.single()
        assertEquals(RowOpens.LINK, row.opens)
        assertEquals("Ruang 201, belum terhubung", row.line)
        val question = assertNotNull(s.calendar.linkQuestion(row.target))
        assertEquals("Rabu 08.00 sampai 09.40, Ruang 201", question.line)
        assertEquals(listOf("Statistika" to "Belum ada tugas", "Mekanika Fluida" to "3 tugas, 1 file"), question.choices.map { it.name to it.line })
    }

    @Test
    fun linkingGivesTheClassToItsCourse() = runTest {
        val s = stores(loose = listOf(applied))
        s.calendar.choose("2026-11-18")
        s.calendar.link("k1", "6")
        val row = s.calendar.state.value.day.timed.single()
        assertEquals("Statistika" to RowOpens.COURSE, row.title to row.opens)
        assertEquals("Contoh Tiga, S.Si., M.Si.", s.courses.detail("6")!!.lecturer)
        assertNull(s.calendar.linkQuestion("k1"))
    }

    @Test
    fun notOnSikolaStopsAsking() = runTest {
        val s = stores(loose = listOf(applied))
        s.calendar.choose("2026-11-18")
        s.calendar.link("k1", null)
        assertEquals("Ruang 201", s.calendar.state.value.day.timed.single().line)
    }

    @Test
    fun feedsAreTheOnesOfTheExtension() {
        assertEquals("webcal://ikrar06.github.io/sulo-data/calendar/sulo-inti-s1.ics", AcademicFeed.LECTURES.webcal)
        assertEquals("https://calendar.google.com/calendar/r?cid=webcal%3A%2F%2Fikrar06.github.io%2Fsulo-data%2Fcalendar%2Fsulo-wisuda.ics", AcademicFeed.GRADUATION.google)
    }

    @Test
    fun rangesReadNaturally() {
        val today = date("2026-11-16")
        fun line(a: String, b: String) = rangeLabel(AcademicEvent("x", "", AcademicKind.OTHER, date(a), date(b)), today)
        assertEquals("9 sampai 14 November", line("2026-11-09", "2026-11-14"))
        assertEquals("27 November", line("2026-11-27", "2026-11-27"))
        assertEquals("2 Januari sampai 5 Februari 2027", line("2027-01-02", "2027-02-05"))
    }
}
