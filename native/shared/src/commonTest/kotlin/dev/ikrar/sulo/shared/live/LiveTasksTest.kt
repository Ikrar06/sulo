package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.courses.parseCourseName
import dev.ikrar.sulo.core.html.TextRun
import dev.ikrar.sulo.core.model.CourseRecord
import dev.ikrar.sulo.core.model.HandInRecord
import dev.ikrar.sulo.core.model.KeptFile
import dev.ikrar.sulo.core.model.Task
import dev.ikrar.sulo.core.model.TaskLocalState
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.UserEdits
import dev.ikrar.sulo.core.tasks.AssignGrade
import dev.ikrar.sulo.core.tasks.GradeKind
import dev.ikrar.sulo.core.tasks.OwnTask
import dev.ikrar.sulo.shared.HandIn
import dev.ikrar.sulo.shared.OwnTaskDraft
import dev.ikrar.sulo.shared.SuloTask
import dev.ikrar.sulo.shared.TaskListStore
import dev.ikrar.sulo.shared.Texts
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val NOW = 1_795_000_000L

private class Memory : KeyValueStore {
    private val all = mutableMapOf("global:currentUser" to "7")
    override suspend fun get(key: String): String? = all[key]
    override suspend fun set(key: String, value: String) { all[key] = value }
    override suspend fun remove(keys: List<String>) { all -= keys.toSet() }
    override suspend fun keys(prefix: String): List<String> = all.keys.filter { it.startsWith(prefix) }
}

private fun course(id: Long, name: String) =
    CourseRecord(id, name, name, 0, 0, parseCourseName(name), inProgress = true, past = false, 3, emptyList(), null, null, null)

private fun task(id: Long, module: String = "assign", course: Long = 1) =
    Task(id, cmId = id + 100, course, "Laporan $id", module, NOW + 90_000, "https://contoh.test/$id", false, NOW, NOW, missingSince = null)

@OptIn(ExperimentalCoroutinesApi::class)
class LiveTasksTest {
    private val fluida = course(1, "MEKANIKA FLUIDA B (TEKNIK SIPIL) [23D01234567]")

    private fun shown(task: Task, state: TaskLocalState? = null, grade: AssignGrade? = null): SuloTask =
        tasksOf(KeptTasks(listOf(fluida), listOf(task), states = listOfNotNull(state).associateBy { it.eventId.toString() }, grades = listOfNotNull(grade).associateBy { "${task.cmId}" })).single()

    @Test
    fun aTaskCarriesItsCourseAndDeadline() {
        val task = shown(task(5))
        assertEquals("5", task.id)
        assertEquals("Mekanika Fluida B", task.course)
        assertEquals(NOW + 90_000, task.dueAt)
        assertEquals(HandIn.UPLOAD, task.handIn)
        assertEquals(HandIn.ON_SIKOLA, shown(task(5, module = "quiz")).handIn)
    }

    @Test
    fun whatIsFinishedOnSikolaCannotBeOpenedHere() = runTest {
        val gone = shown(task(5).copy(missingSince = NOW))
        assertTrue(gone.done && gone.isDoneOnSikola)
        val list = TaskListStore({ NOW }, TimeZone.UTC, listOf(gone), backgroundScope)
        list.toggleDone("5")
        assertTrue(list.detail("5")!!.done)
        assertEquals(Texts.DONE_ON_SIKOLA, list.state.value.notice)
    }

    @Test
    fun longPastIsNeitherOpenNorDone() = runTest {
        val past = shown(task(5).copy(dueAt = NOW - 90 * 86_400, missingSince = NOW, pastWindow = true))
        assertTrue(past.isPast && !past.done)
        val list = TaskListStore({ NOW }, TimeZone.UTC, listOf(past), backgroundScope)
        assertEquals(0, list.state.value.openCount)
        assertEquals(0, list.state.value.doneCount)
        assertTrue(list.state.value.sections.isEmpty())
        list.openSearch()
        list.search("laporan")
        assertEquals(1, list.state.value.sections.sumOf { it.rows.size })
    }

    @Test
    fun onlyAGradeThatWasGivenIsShown() {
        assertEquals("85,5 / 100", shown(task(5), grade = AssignGrade(GradeKind.GRADED, "85,5 / 100")).grade)
        assertNull(shown(task(5), grade = AssignGrade(GradeKind.NOT_SHOWN, "85")).grade)
    }

    @Test
    fun aTaskOfNoKnownCourseIsLeftOutButAnOwnOneStays() {
        val kept = KeptTasks(listOf(fluida), listOf(task(5, course = 9)), listOf(OwnTask(-1, "Beli kertas", createdAt = NOW)))
        assertEquals(listOf("Beli kertas" to Texts.OWN_COURSE), tasksOf(kept).map { it.name to it.course })
    }

    @Test
    fun linksPointAtTheirWords() {
        val written = writtenOf(listOf(listOf(TextRun("Baca dulu.")), listOf(TextRun("Lihat "), TextRun("panduan", "https://contoh.test/p"), TextRun(" ini"))))
        assertEquals("Baca dulu.\n\nLihat panduan ini", written.text)
        val link = written.links.single()
        assertEquals("panduan", written.text.substring(link.start, link.end))
    }

    private class Phone(val list: TaskListStore, val kept: suspend () -> List<SuloTask>, val raw: suspend () -> KeptTasks)

    /** The list as the app has it: every change goes through the keeper into the store. */
    private suspend fun TestScope.phone(vararg tasks: Task): Phone {
        val store = Memory()
        val edits = UserEdits(store, StoreTurn())
        edits.courses { listOf(fluida) }
        val keeper = TaskKeeper(edits, { readTasks(store, 7).courses }) { NOW }
        val raw = suspend { readTasks(store, 7).let { KeptTasks(it.courses, tasks.toList(), it.own, it.states) } }
        val list = TaskListStore({ NOW }, TimeZone.UTC, tasksOf(raw()), backgroundScope, keep = { a, b -> backgroundScope.launch { keeper.keep(a, b) } })
        return Phone(list, { tasksOf(raw()) }, raw)
    }

    /** What is read back is what was on the screen, so a restart changes nothing. */
    @Test
    fun everyChangeIsReadBackTheSame() = runTest {
        val phone = phone(task(5), task(6).copy(dueAt = null))
        val changes = listOf<(TaskListStore) -> Unit>(
            { it.toggleDone("5") }, { it.toggleDone("5") }, { it.addStep("5", "Baca modul") },
            { s -> s.toggleStep("5", s.detail("5")!!.steps.single().id) }, { it.setNote("5", "Bawa alat") },
            { it.snooze("5", NOW + 3_600) }, { it.setPersonalDue("6", NOW + 7_200) }, { it.toggleDone("6") },
            { s -> s.removeStep("5", s.detail("5")!!.steps.single().id) },
        )
        for ((i, change) in changes.withIndex()) {
            change(phone.list)
            runCurrent()
            assertEquals(phone.list.all().toSet(), phone.kept().toSet(), "change $i")
        }
    }

    @Test
    fun aTaskOfTheirOwnIsKeptChangedAndRemoved() = runTest {
        val phone = phone(task(5))
        phone.list.saveOwn(null, OwnTaskDraft("Beli kertas", "Mekanika Fluida B", NOW + 500))
        runCurrent()
        val own = phone.raw().own.single()
        assertTrue(own.id < 0)
        assertEquals(1L, own.courseId)
        phone.list.saveOwn("${own.id}", OwnTaskDraft("Beli kertas A3"))
        phone.list.setNote("${own.id}", "Dua rim")
        runCurrent()
        assertEquals(phone.list.all().toSet(), phone.kept().toSet())
        assertNull(phone.raw().own.single().courseId)
        phone.list.removeOwn("${own.id}")
        runCurrent()
        assertTrue(phone.raw().own.isEmpty() && phone.raw().states.isEmpty())
    }

    /** SIKOLA's "done" must not turn into the student's own tick when they write a note. */
    @Test
    fun aNoteOnAFinishedTaskTicksNothing() = runTest {
        val phone = phone(task(5).copy(missingSince = NOW))
        phone.list.setNote("5", "Nilainya bagus")
        runCurrent()
        assertEquals(false, phone.raw().states.getValue("5").doneManually)
    }

    /** After Sulo was closed and opened again. */
    @Test
    fun whatWasHandedInIsStillKnownLater() {
        fun state(draft: Boolean, elsewhere: Boolean = false) =
            TaskLocalState(5, false, null, emptyList(), "", handIn = HandInRecord(NOW, draft, elsewhere, listOf(KeptFile("laporan.pdf", 3_250_586))))
        val arrived = shown(task(5).copy(missingSince = NOW), state(draft = false))
        assertEquals(NOW, arrived.handedInAt)
        assertEquals(listOf("laporan.pdf"), arrived.handedInFiles.map { it.name })
        val draft = shown(task(5), state(draft = true, elsewhere = true))
        assertTrue(!draft.done && draft.draftElsewhere)
        assertEquals(listOf("laporan.pdf"), draft.draft.map { it.name })
        // SIKOLA has it open again, so it is not handed in any more.
        assertNull(shown(task(5), state(draft = false)).handedInAt)
    }

    /** Else it would stay ticked after it was taken back. */
    @Test
    fun handingInIsNotTheStudentsTick() = runTest {
        val store = Memory()
        val keeper = TaskKeeper(UserEdits(store, StoreTurn()), { emptyList() }) { NOW }
        val open = shown(task(5))
        keeper.keep(open.copy(snoozedUntil = NOW + 60), open.copy(done = true, handedInAt = NOW))
        val kept = readTasks(store, 7).states.getValue("5")
        assertTrue(!kept.doneManually && kept.doneAt == null && kept.snoozedUntil == null)
    }
}
