package dev.ikrar.sulo.shared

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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class YouStoreTest {
    private val zone = TimeZone.of("Asia/Makassar")
    private fun at(text: String) = LocalDateTime.parse(text).toInstant(zone).epochSeconds
    private var now = at("2026-11-16T13:48")
    private val clock = SuloClock { now }

    private val fluid = Course(
        "1", "Mekanika Fluida", credits = 3, slots = listOf(ClassSlot(0, 800, 900, "Ruang 105")), lecturer = "Dr. Contoh Satu", attendancePercent = 82,
        materials = listOf(MaterialWeek("Pekan 11", listOf(Material("a", "Modul 6.pdf", bytes = 2_097_152, saved = true), Material("b", "Modul 7.pdf", bytes = 100)))),
        meetings = listOf(Meeting("m", 1, at("2026-11-09T13:20"), MeetingStatus.PRESENT)),
    )
    private val report = SuloTask("report", "Laporan aliran pipa", "Mekanika Fluida", at("2026-11-20T16:00"))
    private val own = SuloTask("own", "Belanja alat", "", null, handIn = HandIn.NOWHERE, note = "Catatanku")
    private val news = listOf(
        News("final", NewsKind.FINAL_GRADE, now - 60, "Statika"),
        News("schedule", NewsKind.SCHEDULE, now - 70, "Jadwal"),
        News("activity", NewsKind.ACTIVITY, now - 80, "Seminar"),
        News("module", NewsKind.MATERIAL, now - 90, "Modul 6", "Mekanika Fluida"),
    )

    private inner class World(scope: TestScope, phone: PhoneKind = PhoneKind.ANDROID, settings: Settings = Settings(), held: Boolean = false) {
        private val run = scope.backgroundScope
        val cover = GradeCover()
        val tasks = TaskListStore(clock, zone, listOf(report, own), run, submitOn = true, readAt = now - 300)
        val courses = CourseStore(tasks, { _, _ -> true }, clock, zone, listOf(fluid), run, materialsOn = true)
        val calendar = CalendarStore(tasks, courses, clock, zone, null, listOf(LooseClass("x", "Kelas lepas", listOf(ClassSlot(1, 600, 700)))), now - 100, run)
        val newsStore = NewsStore(tasks, courses, clock, zone, news, run)
        val today = TodayStore(
            tasks, courses, calendar, clock, zone,
            StudyFacts(neosiaAt = now, sipakamaseAt = now, gpa = "3,54", creditsDone = 86, creditsAll = 144, mkpkDone = 8, surveyMissing = true, loose = 2), run, newsStore, cover,
        )
        val study = StudyStore(
            clock, zone,
            StudyRecord(
                neosiaAt = now, sipakamaseAt = now, gpa = 354, transcript = listOf(GradedCourse("a", "Statika", 3, "A-", "1")),
                enrolled = listOf(Enrolment("1", "Mekanika Fluida", 3)), adviser = "Dr. Contoh Empat", mkpk = MkpkFacts(inTranscript = 8, notInNeosia = 2.0, notConverted = 4.0),
            ),
            run, cover,
        )
        val you = YouStore(
            SuloStores(tasks, courses, calendar, newsStore, today, study, cover), phone, clock, zone, run,
            YouStart("Ikrar", Account.entries.associateWith { AccountStatus.CONNECTED }, now - 2 * 86_400, now, settings, held = held),
        )

        /** Everything that any page could show, in one long line. */
        fun everything() = listOf(tasks.current(), courses.current(), calendar.current(), newsStore.current(), today.current(), study.current(), you.current(), tasks.detail("own"), courses.detail("1")).joinToString()
    }

    @Test
    fun asDrawn() = runTest {
        val s = World(this).you.current()
        assertEquals(listOf("Ikrar", "I", "Diperbarui 5 menit lalu"), listOf(s.name, s.initial, s.updated))
        assertEquals(listOf("Tugas, materi, presensi", "Data 14 November", "Data hari ini"), s.accounts.map { it.line })
        assertEquals("Mulai 3 hari sebelum tenggat", s.remindersLine)
        assertEquals("Nilai dan IPK disembunyikan", s.lockLine)
        assertEquals("Semua jenis", s.kindsLine)
        assertEquals("Setiap hari pukul 07.00", s.morningLine)
        assertEquals("22.00 sampai 06.00", s.quietLine)
        assertEquals("1 berkas, 2 MB di perangkat ini", s.savedLine)
        assertFalse(s.canTick || s.canOwn, "off until Sulo's public data says otherwise")
    }

    @Test
    fun oneStageAlwaysStays() = runTest {
        val you = World(this).you
        ReminderStage.entries.filter { it in you.current().settings.reminders.stages }.forEach(you::toggleStage)
        assertEquals(setOf(ReminderStage.HOURS_3), you.current().settings.reminders.stages)
        you.toggleStage(ReminderStage.HOURS_6)
        assertEquals("Mulai 6 jam sebelum tenggat", you.current().remindersLine)
    }

    @Test
    fun remindersReachTheTask() = runTest {
        val w = World(this)
        assertEquals("3 hari sebelum tenggat", w.tasks.detail("report")?.reminder?.title)
        w.you.toggleStage(ReminderStage.DAYS_3)
        assertEquals("1 hari sebelum tenggat", w.tasks.detail("report")?.reminder?.title)
        w.you.morningAt(5 * 60 + 30)
        w.you.quietTimes(23 * 60, 5 * 60)
        assertEquals("Besok pagi, 05.30", w.tasks.snoozeOptions("report").last().label)
        w.you.remind(false)
        val off = assertNotNull(w.tasks.detail("report"))
        assertEquals(Texts.REMINDERS_OFF, off.reminder?.title)
        assertFalse(TaskAction.SNOOZE in off.menu)
        assertEquals(emptyList(), w.tasks.snoozeOptions("report"))
    }

    @Test
    fun quietHoursAreTheStudentsOwn() {
        val due = at("2026-11-18T23:30")
        val now = at("2026-11-17T12:00")
        fun next(by: ReminderSettings) = nextReminder(due, null, now, zone, by)?.at
        val day = ReminderSettings(stages = setOf(ReminderStage.DAY_1, ReminderStage.HOUR_1))
        assertEquals(at("2026-11-18T06:00"), next(day))
        assertEquals(at("2026-11-17T23:30"), next(day.copy(quiet = false)))
        // Within one day, as someone who sleeps after the night shift would set it.
        assertEquals(at("2026-11-17T23:30"), next(day.copy(quietFrom = 8 * 60, quietUntil = 15 * 60)))
        // The only stage is also the last one: at night it comes, unless that is switched off.
        val last = ReminderSettings(stages = setOf(ReminderStage.DAY_1))
        assertEquals(at("2026-11-17T23:30"), next(last))
        assertEquals(at("2026-11-18T06:00"), next(last.copy(lastAtNight = false)))
    }

    @Test
    fun aCountdownInPlaceOfTheDay() = runTest {
        val w = World(this)
        fun due() = w.tasks.current().sections.flatMap { it.rows }.first { it.id == "report" }.due
        assertEquals("Jumat", due())
        w.you.countdown(true)
        assertEquals("4 hari lagi", due())
    }

    @Test
    fun gradesStartAsChosenAndPrivacyCoversThem() = runTest {
        val w = World(this, settings = Settings(showsGrades = true))
        runCurrent()
        assertEquals("3,54", w.study.current().average)
        w.you.privacy(true)
        runCurrent()
        assertFalse(w.cover.shown.value)
        assertNull(w.courses.current().rows.single().percent)
        assertEquals("", w.courses.detail("1")?.lecturer)
        assertEquals("Presensi", w.courses.detail("1")?.attendance?.heading)
        assertEquals("Kamu", w.you.current().name)
        listOf("Ikrar", "3,54", "82", "Dr. Contoh Satu").forEach { assertFalse(it in w.everything(), it) }
        w.you.privacy(false)
        runCurrent()
        assertTrue(w.cover.shown.value)
        assertEquals("Ikrar", w.you.current().name)
    }

    @Test
    fun theStudentsOwnNumbersCount() = runTest {
        val w = World(this)
        assertFalse(w.you.targetReady("99") || w.you.targetReady("201") || w.you.targetReady("abc") || w.you.targetReady(""))
        w.you.target("148")
        runCurrent()
        assertTrue(w.study.current().credits.endsWith("dari 148 SKS lulus"))
        assertTrue(w.today.current().study.first().line.endsWith("dari 148 SKS lulus"))
        w.you.mkpkLoad(null)
        assertNull(w.study.current().mkpk)
        assertEquals(listOf("IPK"), w.today.current().study.map { it.label })
        // The numbers themselves were kept.
        w.you.mkpkLoad(10)
        assertNotNull(w.study.current().mkpk)
        assertEquals("dari 10 di transkrip", w.today.current().study.last().line)
    }

    @Test
    fun withoutNeosiaNothingOfItIsLeft() = runTest {
        val w = World(this, settings = Settings(neosiaAuto = true, showsGrades = true))
        w.you.disconnect(Account.NEOSIA)
        runCurrent()
        assertEquals(StudyShow.NONE_YET, w.study.current().shows)
        assertTrue(w.calendar.facts().classes.isEmpty())
        assertNull(w.calendar.linkQuestion("x"))
        assertTrue(w.today.current().study.isEmpty())
        assertEquals(listOf(NewsKind.ACTIVITY, NewsKind.MATERIAL).size, w.newsStore.current().sections.flatMap { it.rows }.size)
        listOf("3,54", "Statika", "Ruang 105", "Kelas lepas", "Dr. Contoh Empat").forEach { assertFalse(it in w.everything(), it) }
        val s = w.you.current()
        assertEquals(AccountStatus.NOT_CONNECTED, s.row(Account.NEOSIA).status)
        assertEquals("Hubungkan", s.row(Account.NEOSIA).button)
        assertFalse(s.settings.neosiaAuto)
        assertEquals("NEOSIA sudah diputuskan", s.notice)
        // What the others told stays.
        assertEquals(AccountStatus.CONNECTED, s.row(Account.SIPAKAMASE).status)
        assertNotNull(w.tasks.detail("report"))
        advanceTimeBy(TaskListStore.UNDO_MS + 1)
        assertEquals("", w.you.current().notice)
    }

    @Test
    fun withoutSipakamaseTheGradesStay() = runTest {
        val w = World(this, settings = Settings(showsGrades = true))
        w.you.disconnect(Account.SIPAKAMASE)
        runCurrent()
        assertEquals("3,54", w.study.current().average)
        assertFalse("SIPAKAMASE" in w.study.current().source)
        assertFalse(w.study.current().mkpk.toString().contains("Belum dikonversi"))
        assertTrue(w.today.current().needs.none { it.icon == TodayIcon.ACTIVITY })
        assertFalse("Seminar" in w.everything())
    }

    @Test
    fun leavingErasesEverything() = runTest {
        val w = World(this, settings = Settings(nickname = "Ikrar", year = 2023, showsGrades = true, watch = true, theme = ThemeChoice.DARK))
        w.tasks.refresh()
        w.you.disconnect(Account.SIKOLA)
        // Also what was still on its way must not come back.
        advanceTimeBy(5_000)
        val s = w.you.current()
        assertTrue(s.signedOut)
        assertEquals(Settings(), s.settings)
        assertTrue(s.accounts.all { it.status == AccountStatus.NOT_CONNECTED })
        assertEquals("", s.updated)
        assertFalse(s.hasSaved)
        assertFalse(w.cover.shown.value)
        assertEquals(ListShows.NONE_YET, w.tasks.current().shows)
        assertEquals(CoursesShow.NONE_YET, w.courses.current().shows)
        assertEquals(NewsShow.NONE_YET, w.newsStore.current().shows)
        assertEquals(StudyShow.NONE_YET, w.study.current().shows)
        listOf("Ikrar", "Laporan", "Belanja", "Catatanku", "Mekanika", "Modul", "Statika", "Contoh", "3,54", "2023").forEach { assertFalse(it in w.everything(), it) }
        assertEquals(listOf("Belum pernah diperbarui", "Belum ada akun terhubung"), w.you.report("Android 16").subList(1, 3))
    }

    @Test
    fun theReportNamesNobody() = runTest {
        val w = World(this)
        w.you.saveProfile("  Krar yang namanya sangat panjang sekali  ", 2023)
        assertEquals("Krar yang namanya sangat", w.you.current().name)
        assertEquals(
            listOf("Sulo 2.0.0, Android 16", "Diperbarui 5 menit lalu", "SIKOLA, NEOSIA, dan SIPAKAMASE terhubung", "Tidak ada galat tercatat"),
            w.you.report("Android 16"),
        )
        assertEquals(listOf(2026, 2025, 2024, 2023, 2022, 2021, 2020, 2019), w.you.years())
    }

    @Test
    fun theReportTellsTheLastThreeKindsOfFailure() = runTest {
        val w = World(this)
        val at = now
        w.you.failed(listOf(Failure(at, "submit:form", "http_error 404"), Failure(at, "submit:form", "http_error 404"), Failure(at, "page", "timeout"), Failure(at, "token", "network"), Failure(at, "arrival", "network")))
        val lines = w.you.report("Android 16")
        assertEquals("5 galat tercatat, yang terakhir:", lines[3])
        assertEquals(listOf("submit:form, http_error 404", "page, timeout", "token, network"), lines.drop(4).map { it.substringAfter(", ") })
        w.you.signOut()
        assertEquals("Tidak ada galat tercatat", w.you.report("Android 16").last())
    }

    @Test
    fun savedFilesLeaveThePhone() = runTest {
        val w = World(this)
        w.you.forgetSaved()
        runCurrent()
        assertFalse(w.you.current().hasSaved)
        assertEquals(YouTexts.NONE_SAVED, w.you.current().savedLine)
        assertEquals(2, w.courses.detail("1")?.weeks?.single()?.files?.size)
    }

    @Test
    fun aHeldPhoneIsToldOfOnlyWhileWatching() = runTest {
        val w = World(this, held = true)
        assertFalse(w.today.current().held)
        w.you.watch(true)
        assertTrue(w.today.current().held)
        w.today.waveHeld()
        assertFalse(w.today.current().held)
        w.you.phoneAllows(notices = true, checks = true)
        assertFalse(w.you.current().noticesOff)
    }

    @Test
    fun helpIsFoundByAnyWord() {
        val all = HelpTexts.find("", PhoneKind.ANDROID)
        assertEquals(5, all.size)
        assertEquals(all.flatMap { it.entries }.size, all.flatMap { it.entries }.map { it.id }.toSet().size)
        assertEquals(listOf("password"), HelpTexts.find("password aman", PhoneKind.ANDROID).flatMap { it.entries }.map { it.id })
        assertEquals(emptyList(), HelpTexts.find("kantin", PhoneKind.ANDROID))
        // Short enough to be read at a glance.
        PhoneKind.entries.forEach { phone -> HelpTexts.find("", phone).flatMap { it.entries }.forEach { assertTrue(it.answer.length <= 130, it.answer) } }
        assertFalse("15 menit" in HelpTexts.find("", PhoneKind.IPHONE).toString())
        // An iPad is never called an iPhone.
        val tablet = YouTexts.watchLine(PhoneKind.IPAD) + YouTexts.watchPoints(PhoneKind.IPAD) + HelpTexts.find("", PhoneKind.IPAD)
        assertFalse("iPhone" in tablet, tablet)
    }
}
