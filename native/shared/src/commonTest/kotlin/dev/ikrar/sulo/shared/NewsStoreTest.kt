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
class NewsStoreTest {
    private val zone = TimeZone.of("Asia/Makassar")
    private fun at(text: String) = LocalDateTime.parse(text).toInstant(zone).epochSeconds

    /** A Monday, as drawn. */
    private var now = at("2026-11-16T13:48")
    private val clock = SuloClock { now }
    private val opened = mutableListOf<String>()

    private val planning = Course("3", "Perencanaan Wilayah")
    private val hydrology = Course("4", "Hidrologi Terapan")
    private val fluid = Course("1", "Mekanika Fluida", nickname = "Mekflu")
    private val left = Course("7", "Fisika Dasar", followed = false)
    private val logbook = SuloTask("i", "Logbook pekan 2", "Praktikum Lapangan", at("2026-11-09T12:00"), done = true)

    private val grade = News("grade", NewsKind.GRADE, at("2026-11-16T11:20"), "Kuis pekan 4", "Perencanaan Wilayah")
    private val notice = News("notice", NewsKind.ANNOUNCEMENT, at("2026-11-16T10:02"), "Kelas Jumat pindah ruang", "Hidrologi Terapan", author = "Dr. Contoh Empat", body = "Di Ruang 203.", link = "https://contoh.id/1")
    private val module = News("module", NewsKind.MATERIAL, at("2026-11-16T08:15"), "Modul 6", "Mekanika Fluida")
    private val moved = News("moved", NewsKind.DUE, at("2026-11-15T19:30"), "Kuis pekan 5", "Perencanaan Wilayah", was = at("2026-11-16T23:59"), due = at("2026-11-17T23:59"), seen = true)
    private val comment = News("comment", NewsKind.COMMENT, at("2026-11-15T16:10"), "Logbook pekan 2", "Praktikum Lapangan", taskId = "i", seen = true)
    private val table = News("table", NewsKind.MATERIAL, at("2026-11-11T09:00"), "Tabel kekasaran pipa", "Mekanika Fluida", seen = true)
    private val all = listOf(table, comment, moved, module, notice, grade)

    private fun TestScope.store(
        news: List<News>? = all,
        courses: List<Course>? = listOf(fluid, planning, hydrology, left, Course("5", "Praktikum Lapangan")),
        tasks: List<SuloTask>? = listOf(logbook),
        readAt: Long? = now - 300,
        markOn: Boolean = true,
    ): NewsStore {
        val list = TaskListStore(clock, zone, tasks, backgroundScope, readAt = readAt)
        val shelf = CourseStore(list, { _, _ -> true }, clock, zone, courses, backgroundScope)
        return NewsStore(list, shelf, clock, zone, news, backgroundScope, { opened += it }, markOn)
    }

    private fun NewsState.told() = sections.associate { s -> s.title to s.rows.map { it.id } }
    private fun NewsStore.row(id: String) = assertNotNull(current().sections.flatMap { it.rows }.firstOrNull { it.id == id })

    @Test
    fun theDaysAsDrawn() = runTest {
        val s = store().current()
        assertEquals(NewsShow.LIST, s.shows)
        assertEquals(mapOf("Hari ini" to listOf("grade", "notice", "module"), "Kemarin" to listOf("moved", "comment"), "Pekan lalu" to listOf("table")), s.told())
        assertEquals("3 baru, diperbarui 5 menit lalu", s.count)
        assertTrue(s.unread)
    }

    @Test
    fun theWordsOfEachKind() = runTest {
        val store = store()
        fun words(id: String) = store.row(id).let { listOf(it.title, it.line) }
        assertEquals(listOf("Nilai kuis pekan 4 keluar", "Perencanaan Wilayah, 11.20"), words("grade"))
        assertEquals(listOf("Kelas Jumat pindah ruang", "Hidrologi Terapan, 10.02"), words("notice"))
        assertEquals(listOf("Modul 6 baru diunggah", "Mekflu, 08.15"), words("module"))
        assertEquals(listOf("Tenggat kuis pekan 5 diundur", "Perencanaan Wilayah, jadi besok 23.59"), words("moved"))
        assertEquals(listOf("Dosen memberi komentar", "Logbook pekan 2, 16.10"), words("comment"))
        assertEquals(listOf("Tabel kekasaran pipa baru diunggah", "Mekflu, Rabu"), words("table"))
    }

    @Test
    fun aDeadlineCanMoveInEveryDirection() = runTest {
        val early = moved.copy(id = "early", due = at("2026-11-16T12:00"))
        val set = moved.copy(id = "set", was = null, due = at("2026-11-20T17:00"))
        val gone = moved.copy(id = "gone", due = null)
        val far = moved.copy(id = "far", due = at("2026-12-02T08:00"))
        val store = store(listOf(early, set, gone, far))
        assertEquals("Tenggat kuis pekan 5 dimajukan", store.row("early").title)
        assertEquals("Perencanaan Wilayah, jadi hari ini 12.00", store.row("early").line)
        assertEquals("Tenggat kuis pekan 5 ditetapkan", store.row("set").title)
        assertEquals("Perencanaan Wilayah, jadi Jumat 17.00", store.row("set").line)
        assertEquals("Tenggat kuis pekan 5 dihapus", store.row("gone").title)
        assertEquals("Perencanaan Wilayah, 19.30", store.row("gone").line)
        assertEquals("Perencanaan Wilayah, jadi 2 Desember 08.00", store.row("far").line)
    }

    @Test
    fun aNameKeepsItsCapitalsWhenItIsWrittenThatWay() = runTest {
        val store = store(listOf(grade.copy(id = "a", name = "UTS"), grade.copy(id = "b", name = "Analisis Struktur"), grade.copy(id = "c", name = "")))
        assertEquals("Nilai UTS keluar", store.row("a").title)
        assertEquals("Nilai Analisis Struktur keluar", store.row("b").title)
        assertEquals("Nilai baru keluar", store.row("c").title)
    }

    @Test
    fun eachOneOpensItsOwnPlace() = runTest {
        val store = store(all + News("seen", NewsKind.ATTENDANCE, now, "", "Mekanika Fluida") + News("gone", NewsKind.REMOVED, now, "Modul 2", "Mekanika Fluida") + News("other", NewsKind.OTHER, now, "Lain", link = "https://contoh.id/2"))
        fun place(id: String) = store.row(id).run { Triple(opens, target, tab) }
        assertEquals(Triple(NewsOpens.TASK, "i", CourseTab.MATERIALS), place("comment"))
        assertEquals(Triple(NewsOpens.COURSE, "3", CourseTab.GRADES), place("grade"))
        assertEquals(Triple(NewsOpens.COURSE, "1", CourseTab.MATERIALS), place("module"))
        assertEquals(Triple(NewsOpens.COURSE, "3", CourseTab.TASKS), place("moved"))
        assertEquals(Triple(NewsOpens.COURSE, "1", CourseTab.ATTENDANCE), place("seen"))
        assertEquals(NewsOpens.ARTICLE, store.row("notice").opens)
        assertEquals(NewsOpens.NOTHING, store.row("gone").opens)
        assertEquals(Triple(NewsOpens.LINK, "https://contoh.id/2", CourseTab.MATERIALS), place("other"))
    }

    @Test
    fun whatChangesInATaskOrACourse() = runTest {
        val task = News("x", NewsKind.INSTRUCTIONS, at("2026-11-16T09:00"), "Survei topografi", "Mekanika Fluida")
        val store = store(
            listOf(
                task, task.copy(id = "back", kind = NewsKind.RETURNED), task.copy(id = "group", kind = NewsKind.GROUP),
                task.copy(id = "file", kind = NewsKind.MATERIAL_CHANGED, name = "Modul 5"), task.copy(id = "absent", kind = NewsKind.NO_POINTS, name = ""),
                task.copy(id = "new", kind = NewsKind.NEW_COURSE, name = ""), grade.copy(id = "changed", kind = NewsKind.GRADE_CHANGED),
            ),
        )
        fun told(id: String) = store.row(id).run { listOf(title, line, opens, tab) }
        val line = "Mekflu, 09.00"
        assertEquals(listOf("Petunjuk survei topografi berubah", line, NewsOpens.COURSE, CourseTab.TASKS), told("x"))
        assertEquals(listOf("Survei topografi dikembalikan dosen", line, NewsOpens.COURSE, CourseTab.TASKS), told("back"))
        assertEquals(listOf("Survei topografi sudah dikumpulkan kelompokmu", line, NewsOpens.COURSE, CourseTab.TASKS), told("group"))
        assertEquals(listOf("Modul 5 diperbarui dosen", line, NewsOpens.COURSE, CourseTab.MATERIALS), told("file"))
        assertEquals(listOf("Ada presensi tanpa poin", line, NewsOpens.COURSE, CourseTab.ATTENDANCE), told("absent"))
        assertEquals(listOf("Mata kuliah baru di SIKOLA", line, NewsOpens.COURSE, CourseTab.MATERIALS), told("new"))
        assertEquals(listOf("Nilai kuis pekan 4 berubah", "Perencanaan Wilayah, 11.20", NewsOpens.COURSE, CourseTab.GRADES), told("changed"))
        store.filter(NewsCategory.TASK_CHANGES, null)
        assertEquals(listOf("x", "back", "group"), store.current().told().values.flatten())
        store.filter(NewsCategory.ATTENDANCE, null)
        assertEquals(listOf("absent"), store.current().told().values.flatten())
    }

    @Test
    fun whatTheCampusTells() = runTest {
        val period = News("open", NewsKind.PERIOD_OPENS, at("2026-11-16T07:00"), "Pengisian KRS", due = at("2026-11-20T23:59"))
        val store = store(
            listOf(
                period, period.copy(id = "close", kind = NewsKind.PERIOD_CLOSES, due = at("2026-11-17T23:59")), period.copy(id = "moved", kind = NewsKind.PERIOD_MOVED, due = null),
                News("final", NewsKind.FINAL_GRADE, at("2026-11-16T07:00"), "Statistika"), News("hours", NewsKind.SCHEDULE, at("2026-11-16T07:00"), "Mekanika Fluida"),
                News("activity", NewsKind.ACTIVITY, at("2026-11-16T07:00"), "Seminar Keselamatan Kerja"),
            ),
        )
        fun told(id: String) = store.row(id).run { listOf(title, line, opens, target) }
        assertEquals(listOf("Pengisian KRS dibuka", "Kalender akademik, sampai Jumat", NewsOpens.CALENDAR, "2026-11-20"), told("open"))
        assertEquals(listOf("Pengisian KRS hampir ditutup", "Kalender akademik, sampai besok", NewsOpens.CALENDAR, "2026-11-17"), told("close"))
        assertEquals(listOf("Jadwal Pengisian KRS berubah", "Kalender akademik, 07.00", NewsOpens.CALENDAR, ""), told("moved"))
        // Never the grade itself: a list of news lies open on every table.
        assertEquals(listOf("Nilai akhir Statistika keluar", "Dari NEOSIA, 07.00", NewsOpens.STUDY, ""), told("final"))
        assertEquals(listOf("Jadwal kelas Mekanika Fluida berubah", "Dari NEOSIA, 07.00", NewsOpens.CALENDAR, ""), told("hours"))
        assertEquals(listOf("Status Seminar Keselamatan Kerja berubah", "Dari SIPAKAMASE, 07.00", NewsOpens.STUDY, ""), told("activity"))
        store.filter(NewsCategory.CAMPUS, null)
        assertEquals(setOf("open", "close", "moved", "hours", "activity"), store.current().told().values.flatten().toSet())
    }

    @Test
    fun openingOneMarksOnlyThatOne() = runTest {
        val store = store()
        store.open("grade")
        store.open("grade")
        assertEquals("2 baru, diperbarui 5 menit lalu", store.current().count)
        assertFalse(store.row("grade").unread)
        assertTrue(store.row("module").unread)
        assertEquals(listOf("grade"), opened)
    }

    @Test
    fun sikolaHearsNothingWhileSwitchedOffOrWhenAllAreMarked() = runTest {
        store(markOn = false).open("grade")
        val store = store()
        store.markAll()
        assertEquals("Diperbarui 5 menit lalu", store.current().count)
        assertFalse(store.current().unread)
        assertEquals(emptyList(), opened)
    }

    @Test
    fun aSwipedOneIsReadAndCanBeTakenBack() = runTest {
        val store = store()
        store.markRead("grade")
        assertFalse(store.row("grade").unread)
        assertEquals(listOf("notice", "module"), store.latest().map { it.id })
        assertEquals("Ditandai dibaca" to true, store.current().run { notice to canUndo })
        store.undo()
        assertTrue(store.row("grade").unread)
        assertEquals(listOf("grade", "notice"), store.latest().map { it.id })
        assertEquals("" to false, store.current().run { notice to canUndo })
        // It was never opened, so SIKOLA hears nothing.
        assertEquals(emptyList(), opened)
    }

    @Test
    fun takingBackAllLeavesWhatWasReadBefore() = runTest {
        val store = store()
        store.open("module")
        store.markAll()
        store.undo()
        assertEquals("2 baru, diperbarui 5 menit lalu", store.current().count)
        assertFalse(store.row("module").unread)
        assertFalse(store.row("moved").unread)
    }

    @Test
    fun whatWasOpenedAfterTheSwipeStaysRead() = runTest {
        val store = store()
        store.markAll()
        store.open("grade")
        store.undo()
        assertFalse(store.row("grade").unread)
        assertTrue(store.row("notice").unread)
        store.markRead("notice")
        store.open("notice")
        assertEquals("" to false, store.current().run { notice to canUndo })
    }

    @Test
    fun theWayBackIsGoneAfterAWhileAndWhenTheStudentLeaves() = runTest {
        val store = store()
        store.markRead("grade")
        advanceTimeBy(TaskListStore.UNDO_MS + 1)
        runCurrent()
        assertEquals("" to false, store.current().run { notice to canUndo })
        store.undo()
        assertFalse(store.row("grade").unread)
        store.markRead("grade")
        assertEquals("", store.current().notice)
        store.markRead("notice")
        store.forget()
        assertEquals("" to false, store.current().run { notice to canUndo })
    }

    @Test
    fun filtersJoinAndCanBeTakenAway() = runTest {
        val store = store()
        store.filter(NewsCategory.MATERIALS, null)
        assertEquals(listOf("module", "table"), store.current().told().values.flatten())
        assertEquals("Materi dan tugas baru", store.current().categoryLabel)
        store.filter(NewsCategory.GRADES, "4")
        val s = store.current()
        assertEquals(NewsShow.NO_MATCH, s.shows)
        assertEquals("Belum ada kabar nilai dari Hidrologi Terapan.", s.noMatch)
        assertEquals(listOf("Nilai", "Hidrologi Terapan"), listOf(s.categoryLabel, s.courseLabel))
        // The number above the filters stays what is waiting in all.
        assertEquals("3 baru, diperbarui 5 menit lalu", s.count)
        store.filter(null, null)
        assertEquals(NewsShow.LIST, store.current().shows)
        assertEquals(listOf("Semua jenis", "Semua kuliah"), listOf(store.current().categoryLabel, store.current().courseLabel))
    }

    @Test
    fun aCourseLeftOutTakesItsNewsAndItsFilterAlong() = runTest {
        val store = store(all + grade.copy(id = "physics", course = "Fisika Dasar"))
        assertFalse("physics" in store.current().told().values.flatten())
        assertEquals(listOf("Mekflu", "Perencanaan Wilayah", "Hidrologi Terapan", "Praktikum Lapangan"), store.current().courses.map { it.name })
        store.filter(null, "7")
        assertNull(store.current().courseId)
    }

    @Test
    fun emptyIsNotTheSameAsUnread() = runTest {
        assertEquals(NewsShow.LOADING, store(news = null).current().shows)
        assertEquals(NewsShow.LOADING, store(courses = null).current().shows)
        assertEquals("", store(news = null).current().count)
        val none = store(news = emptyList()).current()
        assertEquals(NewsShow.NONE_YET, none.shows)
        assertEquals("Diperbarui 5 menit lalu", none.count)
    }

    @Test
    fun aMessageFromSuloStaysUntilItsTimeIsOver() = runTest {
        val message = News("sulo", NewsKind.SULO, at("2026-11-16T09:24"), "SIKOLA sedang bermasalah", body = "Coba lagi nanti.", seen = true, until = at("2026-11-16T15:00"))
        val store = store(all + message)
        assertEquals("Pesan dari Sulo, 09.24", store.row("sulo").line)
        assertFalse(store.row("sulo").unread)
        now = at("2026-11-16T15:00")
        store.look()
        assertFalse("sulo" in store.current().told().values.flatten())
    }

    @Test
    fun anAnnouncementIsReadHere() = runTest {
        val article = assertNotNull(store().article("notice"))
        assertEquals(listOf("Kelas Jumat pindah ruang", "Dr. Contoh Empat", "Hidrologi Terapan, 10.02", "Di Ruang 203.", "https://contoh.id/1"), article.run { listOf(title, author, line, body, link) })
        assertNull(store().article("grade"))
    }

    @Test
    fun theLatestUnreadForHariIni() = runTest {
        val store = store()
        assertEquals(listOf("grade", "notice"), store.latest().map { it.id })
        store.markAll()
        assertEquals(emptyList(), store.latest())
    }

    @Test
    fun aKindSwitchedOffStaysInTheList() = runTest {
        val store = store()
        assertTrue(store.current().notices.all { it.on })
        store.notify(NewsCategory.GRADES, false)
        assertEquals(listOf(true, true, false, true, true, true), store.current().notices.map { it.on })
        assertTrue("grade" in store.current().told().values.flatten())
    }

    @Test
    fun weeksBeginOnMonday() = runTest {
        now = at("2026-11-19T10:00")
        val store = store(listOf(grade.copy(id = "tue", at = at("2026-11-17T08:00")), grade.copy(id = "sun", at = at("2026-11-15T08:00")), grade.copy(id = "old", at = at("2026-11-08T08:00"))))
        assertEquals(mapOf("Pekan ini" to listOf("tue"), "Pekan lalu" to listOf("sun"), "Lebih lama" to listOf("old")), store.current().told())
        assertEquals("Perencanaan Wilayah, 8 November", store.row("old").line)
    }

    @Test
    fun theTimeOfTheLastReadIsOneForAllPages() = runTest {
        val list = TaskListStore(clock, zone, listOf(logbook), backgroundScope, readAt = now - 12 * 60)
        assertEquals("Diperbarui 12 menit lalu", list.current().updated)
        now += 3 * 3_600
        list.look()
        assertEquals("Diperbarui 3 jam lalu", list.current().updated)
        list.refresh()
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals("Baru saja diperbarui", list.current().updated)
        assertEquals("", TaskListStore(clock, zone, listOf(logbook), backgroundScope).current().updated)
    }
}
