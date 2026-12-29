package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.calendar.AcademicEvent
import dev.ikrar.sulo.core.calendar.EventCategory
import dev.ikrar.sulo.core.calendar.EventStage
import dev.ikrar.sulo.core.model.Change
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.model.ChangeLogEntry
import dev.ikrar.sulo.core.model.Task
import dev.ikrar.sulo.core.reminders.ClassStart
import dev.ikrar.sulo.core.reminders.MorningCounts
import dev.ikrar.sulo.core.reminders.Notice
import dev.ikrar.sulo.core.reminders.NoticeKind
import dev.ikrar.sulo.core.reminders.Source
import dev.ikrar.sulo.shared.Account
import dev.ikrar.sulo.shared.MascotMood
import dev.ikrar.sulo.shared.News
import dev.ikrar.sulo.shared.NewsKind
import dev.ikrar.sulo.shared.SkyMood
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

class PhoneNoticeTest {
    private val zone = TimeZone.UTC
    private fun at(text: String) = LocalDateTime.parse(text).toInstant(zone).epochSeconds

    /** A Tuesday. */
    private val now = at("2026-11-17T20:59")
    private fun task(id: Long, name: String, due: String) = Task(id, 100 + id, 5, name, "assign", at(due), "", false, 0, 0, null)
    private val report = task(1, "Laporan praktikum aliran pipa", "2026-11-17T23:59")

    private fun say(notice: Notice, pending: List<Task> = emptyList(), news: List<News> = emptyList(), at: Long = now, canSubmit: Boolean = false) =
        phoneNotice(notice, NoticeFacts(at, zone, { if (it == 5L) "Mekanika Fluida" else "" }, { news }, pending) { canSubmit })

    private fun PhoneNotice.told() = listOf(title) + lines

    @Test
    fun aDeadlineHasItsTimeInTheTitle() {
        val said = say(Notice(NoticeKind.TASK, "t:1:180", task = report), canSubmit = true)
        assertEquals(listOf("Tenggat 23.59, 3 jam lagi", "Laporan praktikum aliran pipa", "Mekanika Fluida"), said.told())
        assertEquals(listOf(NoticeAct.SUBMIT, NoticeAct.SNOOZE, NoticeAct.DONE), said.acts)
        assertEquals("1" to report.dueAt, said.taskId to said.until)
    }

    @Test
    fun withinTheLastHourThereIsNothingToPutOffTo() {
        val said = say(Notice(NoticeKind.TASK, "t:1:60", task = report), at = at("2026-11-17T22:59"))
        assertEquals("Tenggat 23.59, 1 jam lagi", said.title)
        assertEquals(listOf(NoticeAct.DONE), said.acts)
        assertEquals("Tenggat besok 23.59, 1 hari lagi", say(Notice(NoticeKind.TASK, "t:2:1440", task = task(2, "Kuis", "2026-11-18T23:59")), at = at("2026-11-17T23:59")).title)
        assertEquals("Tenggat Jumat 23.59, 3 hari lagi", say(Notice(NoticeKind.TASK, "t:2:4320", task = task(2, "Kuis", "2026-11-20T23:59"))).title)
    }

    @Test
    fun timeLeftIsRoundedAsPeopleSayIt() {
        assertEquals(listOf("1 menit", "45 menit", "2 jam 40 menit", "3 jam", "3 hari"), listOf(5L, 2_700L, 9_590L, 10_760L, 260_000L).map(::leftLabel))
    }

    @Test
    fun severalDeadlinesNameTheNearest() {
        val quiz = task(2, "Kuis bab 4", "2026-11-17T21:40")
        val two = Notice(NoticeKind.TASKS, "s", task = quiz, count = 2)
        assertEquals(listOf("2 tenggat hari ini", "Terdekat: Kuis bab 4, pukul 21.40"), say(two, listOf(report, quiz)).told())
        // One of them may be another day's.
        assertEquals("2 tenggat mendekat", say(two, listOf(task(3, "Esai", "2026-11-19T10:00"), quiz)).title)
    }

    @Test
    fun theMorningBeginsWithToday() {
        val counts = MorningCounts(1, 1, 0, emptyList(), listOf(ClassStart("Mekanika Fluida", "07:30"), ClassStart("Statistika", "13:00")))
        val said = say(Notice(NoticeKind.MORNING, "m", morning = counts, relogin = listOf(Source.NEOSIA)), listOf(report))
        assertEquals(listOf("Hari ini 2 kelas dan 1 tenggat", "Kelas pertama 07.30, Mekanika Fluida", "Terdekat: Laporan praktikum aliran pipa, pukul 23.59", "1 tugas terlambat", "Masuk lagi ke NEOSIA"), said.told())
        assertEquals(listOf("Hari ini: Batas pembayaran UKT", "Dari kalender akademik"), say(Notice(NoticeKind.MORNING, "m", morning = MorningCounts(0, 0, 0, listOf("Batas pembayaran UKT"), emptyList()))).told())
        assertEquals("Masuk lagi ke SIKOLA dan NEOSIA", say(Notice(NoticeKind.MORNING, "m", relogin = listOf(Source.SIKOLA, Source.NEOSIA))).title)
    }

    @Test
    fun aDayOffSaysHowLongItLasts() {
        fun off(end: String, stage: EventStage) = say(Notice(NoticeKind.CALENDAR, "k", stage = stage, event = AcademicEvent("libur:2026-11-18", category = EventCategory.HOLIDAY, title = "Hari Raya Natal", start = "2026-11-18", end = end)))
        assertEquals(listOf("Besok libur", "Hari Raya Natal", "Rabu, 18 November"), off("2026-11-18", EventStage.DAY_BEFORE).told())
        assertEquals(listOf("Hari ini libur", "Hari Raya Natal", "Sampai Jumat, 20 November"), off("2026-11-20", EventStage.SAME_DAY).told())
    }

    @Test
    fun aDeadlineCarriesTheSkyOfItsHour() {
        fun card(due: String, at: Long = now) = say(Notice(NoticeKind.TASK, "t:1:1", task = task(1, "Esai", due)), at = at).card
        assertEquals(NoticeCard(SkyMood.NIGHT, MascotMood.KEEN, "23.59", "Malam ini"), card("2026-11-17T23:59"))
        assertEquals(NoticeCard(SkyMood.NOON, MascotMood.KEEN, "13.00", "Besok"), card("2026-11-18T13:00"))
        assertEquals("Hari ini" to MascotMood.WORRIED, card("2026-11-17T13:00", at("2026-11-17T12:30"))?.let { it.day to it.mood })
        assertEquals(NoticeCard(SkyMood.NOON, MascotMood.HAPPY), news(ChangeKind.GRADE, News("x", NewsKind.GRADE, now, "Kuis")).card)
        assertNull(news(ChangeKind.ADDED, News("x", NewsKind.MATERIAL, now, "Bab 3")).card)
    }

    @Test
    fun aTapLeadsToWhatIsTold() {
        fun tap(notice: Notice) = say(notice).tap
        assertEquals(NoticeTap(NoticePlace.TASK, "1"), tap(Notice(NoticeKind.TASK, "t:1:1", task = report)))
        assertEquals(NoticeTap(NoticePlace.TASKS), tap(Notice(NoticeKind.TASKS, "s", task = report, count = 2)))
        assertEquals(NoticeTap(NoticePlace.SIGN_IN, Account.SIKOLA.name), tap(Notice(NoticeKind.SESSION, "s")))
        assertEquals(NoticeTap(NoticePlace.ACCOUNTS), tap(Notice(NoticeKind.MORNING, "m", relogin = listOf(Source.SIKOLA, Source.NEOSIA))))
        val file = News("x", NewsKind.MATERIAL, now, "Bab 3")
        assertEquals(NoticeTap(NoticePlace.NEWS, "x"), news(ChangeKind.ADDED, file).tap)
        assertEquals(NoticeTap(NoticePlace.COURSE, "5"), news(ChangeKind.ADDED, file, file).tap)
        assertEquals(Account.entries.map { it.name }.toSet(), Source.entries.map { it.name }.toSet())
    }

    @Test
    fun besokIsNotSaidTheNextDay() {
        val off = Notice(NoticeKind.CALENDAR, "k", stage = EventStage.DAY_BEFORE, event = AcademicEvent("x", category = EventCategory.HOLIDAY, title = "Natal", start = "2026-11-18"))
        assertEquals(at("2026-11-18T00:00"), say(off).until)
        assertEquals(report.dueAt, say(Notice(NoticeKind.TASKS, "s", task = report, count = 2)).until)
    }

    @Test
    fun aLockedPhoneNamesNothing() {
        assertEquals("1 tenggat", say(Notice(NoticeKind.TASK, "t:1:1", task = report)).covered)
        assertEquals("2 tenggat hari ini", say(Notice(NoticeKind.TASKS, "s", task = report, count = 2), listOf(report, report)).covered)
    }

    private fun entry(change: Change) = ChangeLogEntry("x", now, change, notify = true, seen = false, opens = 0)

    private fun news(kind: ChangeKind, vararg told: News) = say(Notice(NoticeKind.NEWS, "x", courseId = 5, news = told.map { entry(Change(kind, 5)) }), news = told.toList())

    @Test
    fun newsPutsTheFactInTheTitle() {
        assertEquals(listOf("Tugas baru, tenggat Jumat 23.59", "Regresi linear", "Mekanika Fluida"), news(ChangeKind.TASK_ADDED, News("x", NewsKind.TASK, now, "Regresi linear", due = at("2026-11-20T23:59"))).told())
        assertEquals("Tenggat diundur ke Jumat 23.59", news(ChangeKind.DUE_CHANGED, News("x", NewsKind.DUE, now, "Peta", was = now, due = at("2026-11-20T23:59"))).title)
        assertEquals("Tenggat dihapus dosen", news(ChangeKind.DUE_CHANGED, News("x", NewsKind.DUE, now, "Peta", was = now)).title)
        assertEquals(listOf("Materi baru diunggah", "Bab 3", "Mekanika Fluida"), news(ChangeKind.ADDED, News("x", NewsKind.MATERIAL, now, "Bab 3")).told())
        assertEquals(listOf("Nilai baru keluar", "Kuis pekan 4", "Mekanika Fluida"), news(ChangeKind.GRADE, News("x", NewsKind.GRADE, now, "Kuis pekan 4")).told())
        assertEquals(listOf("Nilai atau komentar baru", "Mekanika Fluida"), news(ChangeKind.GRADE_FEEDBACK, News("x", NewsKind.GRADE, now, "")).told())
    }

    @Test
    fun theYearIsLeftOutWhenTheMonthSaysEnough() {
        fun due(day: String) = news(ChangeKind.TASK_ADDED, News("x", NewsKind.TASK, now, "Esai", due = at(day))).title
        assertEquals("Tugas baru, tenggat 5 Januari 23.59", due("2027-01-05T23:59"))
        assertEquals("Tugas baru, tenggat 5 November 2027 23.59", due("2027-11-05T23:59"))
    }

    @Test
    fun severalOfOneCourseAreCounted() {
        val files = listOf("Bab 1", "Bab 2", "Bab 3").map { News(it, NewsKind.MATERIAL, now, it) }
        assertEquals(listOf("3 materi baru", "Bab 1, Bab 2, dan 1 lainnya", "Mekanika Fluida"), news(ChangeKind.ADDED, *files.toTypedArray()).told())
        assertEquals(listOf("2 kabar baru", "Materi baru diunggah: Bab 1", "Nilai baru keluar: Kuis", "Mekanika Fluida"), news(ChangeKind.ADDED, files[0], News("g", NewsKind.GRADE, now, "Kuis")).told())
    }

    @Test
    fun aLecturersWordsNeverGoOut() {
        val said = news(ChangeKind.COMMENT, News("x", NewsKind.COMMENT, now, "Esai", author = "Dosen", body = "RAHASIA 87"))
        assertEquals(listOf("Dosen memberi komentar", "Esai", "Mekanika Fluida"), said.told())
        assertNull(said.taskId)
    }
}
