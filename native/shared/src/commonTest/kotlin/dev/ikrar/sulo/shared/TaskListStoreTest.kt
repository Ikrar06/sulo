package dev.ikrar.sulo.shared

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TaskListStoreTest {
    private val now = 1_795_000_000L
    private val tasks = listOf(
        SuloTask("late", "Terlambat", "A", now - 90_000),
        SuloTask("soon", "Segera", "B", now + 60),
        SuloTask("free", "Tanpa tenggat", "C", null),
    )

    private fun TestScope.store(fetch: suspend () -> Boolean = { true }) =
        TaskListStore({ now }, TimeZone.UTC, tasks, backgroundScope, fetch)

    private fun TaskListStore.ids() = state.value.sections.flatMap { s -> s.rows.map { it.id } }

    @Test
    fun aTickShowsAtOnceThenTheRowLeaves() = runTest {
        val s = store()
        s.toggleDone("soon")
        assertEquals(2, s.state.value.openCount)
        assertTrue(s.state.value.canUndo)
        assertTrue(s.state.value.sections.flatMap { it.rows }.first { it.id == "soon" }.done)
        advanceTimeBy(TaskListStore.LINGER_MS + 1)
        assertEquals(listOf("late", "free"), s.ids())
    }

    @Test
    fun undoBringsItBackAndTheMessageEndsByItself() = runTest {
        val s = store()
        s.toggleDone("soon")
        advanceTimeBy(1_000)
        s.undo()
        assertEquals(listOf("late", "soon", "free"), s.ids())
        assertFalse(s.state.value.canUndo)

        s.toggleDone("late")
        advanceTimeBy(TaskListStore.UNDO_MS + 1)
        assertFalse(s.state.value.canUndo)
        s.undo()
        assertEquals(listOf("soon", "free"), s.ids())
    }

    @Test
    fun aSecondTickKeepsItsOwnFullUndoTime() = runTest {
        val s = store()
        s.toggleDone("late")
        advanceTimeBy(5_000)
        s.toggleDone("soon")
        advanceTimeBy(5_000)
        assertTrue(s.state.value.canUndo)
    }

    @Test
    fun oneRefreshAtATimeAndAFailureEndsIt() = runTest {
        var calls = 0
        val gate = CompletableDeferred<Unit>()
        val s = store { calls++; gate.await(); true }
        s.refresh()
        s.refresh()
        runCurrent()
        assertEquals(1, calls)
        assertTrue(s.state.value.refreshing)
        gate.complete(Unit)
        runCurrent()
        assertFalse(s.state.value.refreshing)
    }

    @Test
    fun filters() = runTest {
        val s = store()
        s.select(TaskFilter.OVERDUE)
        assertEquals(listOf("late"), s.ids())
        s.select(TaskFilter.DONE)
        assertEquals(emptyList(), s.ids())
    }

    @Test
    fun theSampleHasALongListWithUniqueIds() {
        val list = sampleTasks(now, TimeZone.UTC)
        assertTrue(list.size > 50)
        assertEquals(list.size, list.map { it.id }.toSet().size)
    }

    @Test
    fun aTabletIsNotCalledAPhone() {
        val file = TaskFile("Modul 6", "PDF", "2,4 MB", isSaved = true)
        assertEquals("PDF, 2,4 MB, tersimpan di HP", Texts.saved(file, wide = false))
        assertEquals("PDF, 2,4 MB, tersimpan di perangkat", Texts.saved(file, wide = true))
        assertEquals("PDF, 2,4 MB", Texts.saved(file.copy(isSaved = false), wide = false))
        assertEquals("PDF", Texts.saved(file.copy(isSaved = false, size = ""), wide = false))
    }

    @Test
    fun finishedTasksAreOneGroupWithTheNewestFirst() = runTest {
        val s = store()
        listOf("late", "free", "soon").forEach(s::toggleDone)
        s.select(TaskFilter.DONE)
        val only = s.state.value.sections.single()
        assertEquals(TaskGroup.DONE, only.group)
        assertEquals(listOf("soon", "late", "free"), only.rows.map { it.id })
        assertEquals("3 sudah selesai", Texts.count(s.state.value))
        s.select(TaskFilter.ALL)
        advanceTimeBy(TaskListStore.LINGER_MS + 1)
        assertEquals("Semua selesai", Texts.count(s.state.value))
    }

    @Test
    fun notReadYetIsNotTheSameAsNoTasks() = runTest {
        val s = TaskListStore({ now }, TimeZone.UTC, null, backgroundScope)
        assertEquals(ListShows.LOADING, s.state.value.shows)
        assertEquals("", Texts.count(s.state.value))
        s.load(emptyList())
        assertEquals(ListShows.NONE_YET, s.state.value.shows)
        assertEquals("Belum ada tugas semester ini", Texts.count(s.state.value))
        s.load(tasks)
        assertEquals(ListShows.LIST, s.state.value.shows)
    }

    @Test
    fun allClearComesOnlyAfterTheLastTaskAndUndoTakesItBack() = runTest {
        val s = TaskListStore({ now }, TimeZone.UTC, tasks.take(1), backgroundScope)
        s.select(TaskFilter.THIS_WEEK)
        assertEquals(ListShows.NOTHING_HERE, s.state.value.shows)
        assertEquals("Tidak ada tenggat pekan ini.", Texts.emptyHint(s.state.value))
        s.select(TaskFilter.ALL)
        s.toggleDone("late")
        assertEquals(ListShows.LIST, s.state.value.shows)
        advanceTimeBy(TaskListStore.LINGER_MS + 1)
        assertEquals(ListShows.ALL_CLEAR, s.state.value.shows)
        s.undo()
        assertEquals(ListShows.LIST, s.state.value.shows)
    }

    @Test
    fun aSearchLooksAtNamesAndCoursesInEveryFilter() = runTest {
        val list = tasks + SuloTask("fluid", "Laporan", "Mekanika Fluida", now + 90_000) + SuloTask("cafe", "Résumé", "D", null, done = true)
        val s = TaskListStore({ now }, TimeZone.UTC, list, backgroundScope)
        s.select(TaskFilter.OVERDUE)
        s.openSearch()
        assertEquals(listOf("late"), s.ids())
        s.search("  FLUIDA ")
        assertEquals(listOf("fluid"), s.ids())
        s.search("resume")
        assertEquals(TaskGroup.DONE, s.state.value.sections.single().group)
        s.search("fluida 9")
        assertEquals(ListShows.NO_MATCH, s.state.value.shows)
        s.closeSearch()
        assertEquals("", s.state.value.query)
        assertEquals(TaskFilter.OVERDUE, s.state.value.filter)
        assertEquals(listOf("late"), s.ids())
    }

    @Test
    fun aTaskTickedInASearchMovesToTheFinishedOnes() = runTest {
        val s = store()
        s.openSearch()
        s.search("segera")
        s.toggleDone("soon")
        assertEquals(TaskGroup.TODAY, s.state.value.sections.single().group)
        advanceTimeBy(TaskListStore.LINGER_MS + 1)
        assertEquals(TaskGroup.DONE, s.state.value.sections.single().group)
    }

    @Test
    fun theTrialOpensInTheStateItIsAskedFor() {
        assertEquals(SampleStart.NONE_YET, SampleStart.of("kosong"))
        assertEquals(SampleStart.FULL, SampleStart.of(null))
        assertEquals(SampleStart.FULL, SampleStart.of("lainnya"))
    }
}
