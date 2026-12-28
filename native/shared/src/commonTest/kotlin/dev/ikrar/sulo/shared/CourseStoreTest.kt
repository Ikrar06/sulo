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
import kotlin.test.assertNotEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CourseStoreTest {
    private val zone = TimeZone.of("Asia/Makassar")
    private fun at(text: String) = LocalDateTime.parse(text).toInstant(zone).epochSeconds

    /** A Monday. */
    private val now = at("2026-11-16T10:00")
    private val monday = ClassSlot(day = 0, start = 13 * 60, end = 15 * 60 + 30, room = "Ruang 105")

    private val small = Material("small", "Modul 6.pdf", bytes = 2 * MB)
    private val large = Material("large", "Rekaman kuliah.mp4", bytes = 41 * MB)
    private val fluid = Course("1", "Mekanika Fluida", code = "CONTOH-1", credits = 3, slots = listOf(monday), materials = listOf(MaterialWeek("Pekan ke-12", listOf(small, large), fresh = true)))
    private val ethics = Course("2", "Etika Profesi", credits = 2)
    private val physics = Course("3", "Fisika Dasar", followed = false, semester = 1)

    private val report = SuloTask("report", "Laporan", "Mekanika Fluida", at("2026-11-16T20:40"))
    private val essay = SuloTask("essay", "Esai", "Etika Profesi", at("2026-11-18T16:00"))
    private val old = SuloTask("old", "Soal lama", "Fisika Dasar", at("2026-11-18T16:00"))

    private class Files(var answer: suspend () -> Boolean = { true }) : MaterialGate {
        val asked = mutableListOf<String>()
        override suspend fun save(courseId: String, materialId: String): Boolean { asked += materialId; return answer() }
    }

    private fun TestScope.list(vararg tasks: SuloTask) = TaskListStore({ now }, zone, tasks.toList(), backgroundScope)

    private fun TestScope.store(list: TaskListStore = list(report, essay, old), files: Files = Files(), courses: List<Course>? = listOf(fluid, ethics, physics)) =
        CourseStore(list, files, { now }, zone, courses, backgroundScope, scanOn = true, materialsOn = true)

    private fun CourseStore.file(id: String) = detail("1")!!.weeks.flatMap { it.files }.first { it.id == id }
    private fun TaskListStore.names() = state.value.sections.flatMap { it.rows }.map { it.course }

    @Test
    fun whatIsStillToComeStaysBelowWhatHasBeen() = runTest {
        fun meeting(number: Int, day: String, status: MeetingStatus = MeetingStatus.NOT_YET) = Meeting("m$number", number, at(day), status)
        val course = ethics.copy(meetings = listOf(
            meeting(1, "2026-11-02T08:00", MeetingStatus.PRESENT), meeting(2, "2026-11-09T08:00"), meeting(3, "2026-11-16T13:00"),
            meeting(4, "2026-11-23T08:00"), meeting(5, "2026-11-30T08:00"),
        ))
        val rows = store(courses = listOf(course)).detail("2")!!.attendance!!.meetings
        assertEquals(listOf("m3", "m2", "m1", "m4", "m5"), rows.map { it.id })
        assertEquals(listOf("Hari ini", "9 November"), rows.take(2).map { it.title })
        assertEquals(listOf(true, true, false), rows.drop(2).map { it.label == CourseTexts.AHEAD }.reversed())
    }

    @Test
    fun aTabThatCannotBeReadSaysSoAndCanBeTriedAgain() = runTest {
        var asked = 0
        lateinit var courses: CourseStore
        courses = CourseStore(list(), Files(), { now }, zone, listOf(ethics), backgroundScope, materialsOn = true, read = { id, _ ->
            asked += 1
            if (asked == 1) error("no network")
            courses.load(listOf(ethics.copy(materials = emptyList())))
        })
        fun shows() = courses.detail("2")!!.materialsShow
        assertEquals(PartShows.LOADING, shows())
        courses.look("2", CourseTab.MATERIALS)
        courses.look("2", CourseTab.MATERIALS)
        runCurrent()
        assertEquals(1, asked, "one at a time")
        assertEquals(PartShows.FAILED, shows())
        assertEquals(PartShows.LOADING, courses.detail("2")!!.gradesShow, "only the tab that was asked for")
        courses.look("2", CourseTab.MATERIALS)
        assertEquals(PartShows.LOADING, shows())
        runCurrent()
        assertEquals(PartShows.EMPTY, shows())
    }

    @Test
    fun onlyFollowedCoursesAreListedByName() = runTest {
        val state = store().state.value
        assertEquals(listOf("Etika Profesi", "Mekanika Fluida"), state.rows.map { it.name })
        assertEquals("2 mata kuliah, 5 SKS", state.count)
        assertEquals("1 mata kuliah lain tidak dipantau", state.othersLabel)
    }

    @Test
    fun oneUnknownCreditLeavesTheSumOut() = runTest {
        val state = store(courses = listOf(fluid, ethics.copy(credits = null))).state.value
        assertEquals("2 mata kuliah", state.count)
        assertEquals("", state.othersLabel)
    }

    @Test
    fun notReadYetIsNotTheSameAsNoCourses() = runTest {
        assertEquals(CoursesShow.LOADING, store(courses = null).state.value.shows)
        val none = store(courses = emptyList()).state.value
        assertEquals(CoursesShow.NONE_YET, none.shows)
        assertFalse(none.canChoose)
        val unfollowed = store(courses = listOf(physics)).state.value
        assertEquals(CoursesShow.NONE_YET, unfollowed.shows)
        assertTrue(unfollowed.canChoose)
        assertEquals("Belum ada yang dipantau", unfollowed.count)
    }

    @Test
    fun aNicknameShowsEverywhereAndAnEmptyOneBringsTheNameBack() = runTest {
        val list = list(report)
        val s = store(list)
        s.rename("1", "  Mek   flu ")
        assertEquals("Mek flu", s.detail("1")!!.name)
        assertEquals(listOf("Mek flu"), list.names())
        assertEquals("Mek flu", list.detail("report")!!.course)
        s.rename("1", "   ")
        assertEquals("Mekanika Fluida", s.detail("1")!!.name)
        assertEquals(listOf("Mekanika Fluida"), list.names())
        s.rename("1", "x".repeat(80))
        assertEquals(60, s.detail("1")!!.name.length)
    }

    @Test
    fun bothNamesCanBeSearched() = runTest {
        val list = list(report)
        store(list).rename("1", "Mekflu")
        list.openSearch()
        list.search("mekflu")
        assertEquals(1, list.state.value.sections.size)
        list.search("fluida")
        assertEquals(1, list.state.value.sections.size)
    }

    @Test
    fun anOwnTaskKeepsItsCourseWhenTheNicknameChanges() = runTest {
        val list = list(report)
        val s = store(list)
        s.rename("1", "Mekflu")
        assertEquals(listOf("Mekflu"), list.courses())
        list.saveOwn(null, OwnTaskDraft("Rangkum bab 3", "Mekflu", null))
        s.rename("1", "Fluida")
        assertEquals(listOf("Fluida", "Fluida"), list.names())
        assertEquals(2, s.tasksOf("1").open.size)
    }

    @Test
    fun tasksOfAnUnfollowedCourseStayOutOfTheList() = runTest {
        val list = list(report, essay, old)
        val s = store(list)
        assertEquals(2, list.state.value.openCount)
        s.follow("3", true)
        assertEquals(3, list.state.value.openCount)
        s.follow("1", false)
        assertEquals(2, list.state.value.openCount)
        assertEquals(listOf("Etika Profesi", "Fisika Dasar"), s.state.value.rows.map { it.name })
    }

    @Test
    fun aCourseSwitchedOnStaysInViewUntilThePageCloses() = runTest {
        val s = store()
        s.openOthers()
        s.follow("3", true)
        assertEquals(listOf(true), s.state.value.others.map { it.followed })
        s.closeOthers()
        assertEquals(emptyList(), s.state.value.others)
    }

    @Test
    fun anUnfollowedCourseSaysItsSemesterOrItsTasks() = runTest {
        val s = store(courses = listOf(physics, physics.copy(id = "4", semester = null), physics.copy(id = "5", name = "Tanpa apa pun", semester = null)))
        assertEquals(listOf("Semester 1", "1 tugas di SIKOLA", ""), s.state.value.others.map { it.line })
    }

    @Test
    fun colorsFollowTheNamesUnlessOneWasChosen() = runTest {
        val s = store()
        assertEquals(listOf(CourseColor.RED, CourseColor.YELLOW), s.state.value.rows.map { it.color })
        s.recolor("1", CourseColor.PINK)
        assertEquals(CourseColor.PINK, s.settings("1")!!.color)
        assertEquals(listOf(CourseColor.RED, CourseColor.PINK), s.state.value.rows.map { it.color })
        s.recolor("1", null)
        assertNull(s.settings("1")!!.color)
        assertEquals(CourseColor.YELLOW, s.state.value.rows[1].color)
    }

    @Test
    fun theNewMarkLeavesTheListOnceTheCourseIsOpened() = runTest {
        val s = store()
        assertTrue(s.state.value.rows[1].fresh)
        s.opened("1")
        assertFalse(s.state.value.rows[1].fresh)
        assertTrue(s.detail("1")!!.weeks[0].fresh)
    }

    @Test
    fun aFileIsSavedOnlyByATapAndOneAtATime() = runTest {
        val wait = CompletableDeferred<Boolean>()
        val files = Files { wait.await() }
        val other = small.copy(id = "other")
        val s = store(files = files, courses = listOf(fluid.copy(materials = listOf(MaterialWeek("Pekan ke-12", listOf(small, other))))))
        s.opened("1")
        runCurrent()
        assertEquals(emptyList(), files.asked)
        s.save("1", "small")
        s.save("1", "other")
        runCurrent()
        assertEquals(listOf("small"), files.asked)
        assertEquals(FileEnd.CANCEL, s.file("small").end)
        assertEquals(FileEnd.WAIT, s.file("other").end)
        wait.complete(true)
        runCurrent()
        assertEquals(FileEnd.SAVED, s.file("small").end)
        assertEquals(FileEnd.SAVE, s.file("other").end)
        s.save("1", "small")
        runCurrent()
        assertEquals(listOf("small"), files.asked)
    }

    /** A screen only looks again when the watched state differs: without that the ring and its stop never show. */
    @Test
    fun anOpenCourseIsToldThatSavingStartsAndStops() = runTest {
        val s = store(files = Files { CompletableDeferred<Boolean>().await() })
        val before = s.state.value
        s.save("1", "small")
        runCurrent()
        val during = s.state.value
        assertNotEquals(before, during)
        s.cancelSave()
        assertNotEquals(during, s.state.value)
        assertEquals(FileEnd.SAVE, s.file("small").end)
    }

    @Test
    fun aLargeFileAsksFirst() = runTest {
        val files = Files()
        val s = store(files = files)
        s.save("1", "large")
        runCurrent()
        assertEquals("File ini 41 MB", assertNotNull(s.state.value.question).title)
        assertEquals(emptyList(), files.asked)
        s.dismissQuestion()
        s.confirmSave()
        runCurrent()
        assertEquals(emptyList(), files.asked)
        s.save("1", "large")
        s.confirmSave()
        runCurrent()
        assertEquals(listOf("large"), files.asked)
        assertNull(s.state.value.question)
        assertEquals(FileEnd.SAVED, s.file("large").end)
    }

    @Test
    fun aStoppedOrFailedDownloadIsNotCalledSaved() = runTest {
        val files = Files { CompletableDeferred<Boolean>().await() }
        val s = store(files = files)
        s.save("1", "small")
        runCurrent()
        s.cancelSave()
        runCurrent()
        assertEquals(FileEnd.SAVE, s.file("small").end)
        assertEquals("", s.state.value.notice)
        for (broken in listOf<suspend () -> Boolean>({ false }, { error("no space") })) {
            files.answer = broken
            s.save("1", "small")
            runCurrent()
            assertEquals(FileEnd.SAVE, s.file("small").end)
            assertEquals(CourseTexts.NOT_SAVED, s.state.value.notice)
            advanceTimeBy(TaskListStore.UNDO_MS + 1)
            assertEquals("", s.state.value.notice)
        }
    }

    @Test
    fun refreshRunsOnceAndSaysWhenItFailed() = runTest {
        var calls = 0
        val s = CourseStore(list(), Files(), { now }, zone, listOf(fluid), backgroundScope, fetch = { calls++; error("offline") })
        s.refresh()
        s.refresh()
        assertTrue(s.state.value.refreshing)
        runCurrent()
        assertEquals(1, calls)
        assertFalse(s.state.value.refreshing)
        assertEquals(CourseTexts.NOT_REFRESHED, s.state.value.notice)
    }

    @Test
    fun theSampleOpensInEveryState() = runTest {
        val courses = sampleCourses(now, zone)
        assertEquals(courses.size, courses.map { it.id }.toSet().size)
        assertEquals(6, courses.count { it.followed })
        val list = TaskListStore({ now }, zone, sampleTasks(now, zone), backgroundScope)
        val s = store(list, courses = courses)
        assertEquals("6 mata kuliah, 18 SKS", s.state.value.count)
        val fluida = s.detail(courses.first().id)!!
        assertEquals("Presensi 82%", fluida.attendance!!.heading)
        assertEquals(1, s.tasksOf(fluida.id).open.size)
        assertEquals(3, s.tasksOf(fluida.id).done.size)
    }
}
