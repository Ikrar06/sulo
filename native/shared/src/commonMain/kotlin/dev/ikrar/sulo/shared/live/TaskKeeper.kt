package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.courses.sikolaName
import dev.ikrar.sulo.core.model.CourseRecord
import dev.ikrar.sulo.core.model.TaskLocalState
import dev.ikrar.sulo.core.storage.UserEdits
import dev.ikrar.sulo.core.tasks.OwnTask
import dev.ikrar.sulo.core.tasks.of
import dev.ikrar.sulo.core.tasks.removeOwnTask
import dev.ikrar.sulo.core.tasks.updateOwnTask
import dev.ikrar.sulo.core.write.OwnTaskEdit
import dev.ikrar.sulo.core.write.ownTaskChanges
import dev.ikrar.sulo.shared.SuloTask
import dev.ikrar.sulo.core.model.TaskStep as KeptStep

/** The student's own tick: neither SIKOLA's "done" nor handing in. */
internal fun isTicked(before: SuloTask?, after: SuloTask): Boolean = before?.done != after.done && before?.handedInAt == after.handedInAt

/** Writes down what the student changed on a task: only what differs, on top of the newest that is kept. */
internal class TaskKeeper(private val edits: UserEdits, private val courses: suspend () -> List<CourseRecord>, private val now: () -> Long) {
    /** [before] null: a new task of their own; [after] null: it was removed. */
    suspend fun keep(before: SuloTask?, after: SuloTask?): List<OwnTaskEdit> {
        val id = (after ?: before)?.id?.toLongOrNull() ?: return emptyList()
        if (after == null) {
            val removed = own { removeOwnTask(it, id) }
            edits.taskState { it - id.toString() }
            return removed
        }
        val changed = if (after.own && (before == null || Titled(before) != Titled(after))) keepOwn(id, after, isNew = before == null) else emptyList()
        if (before == null || Noted(before) != Noted(after)) edits.taskState { all -> all + (id.toString() to noted(all.of(id), before, after)) }
        return changed
    }

    /** What the edit touched, for the student's own calendar at SIKOLA. */
    private suspend fun own(change: (List<OwnTask>) -> List<OwnTask>): List<OwnTaskEdit> {
        var touched = emptyList<OwnTaskEdit>()
        edits.ownTasks { all -> change(all).also { touched = ownTaskChanges(all, it) } }
        return touched
    }

    private suspend fun keepOwn(id: Long, task: SuloTask, isNew: Boolean): List<OwnTaskEdit> {
        val courseId = courses().firstOrNull { sikolaName(it) == task.course }?.id
        return own { all ->
            if (isNew) all + OwnTask(id, task.name, courseId, task.dueAt, createdAt = now()) else updateOwnTask(all, id, task.name, courseId, task.dueAt)
        }
    }

    private fun noted(kept: TaskLocalState, before: SuloTask?, after: SuloTask): TaskLocalState = kept.copy(
        // SIKOLA's own "done" is not the student's tick, and neither is handing in: the core writes that down itself.
        doneManually = if (isTicked(before, after)) after.done else kept.doneManually,
        doneAt = if (isTicked(before, after)) after.tickedAt else kept.doneAt,
        snoozedUntil = after.snoozedUntil,
        steps = after.steps.map { KeptStep(it.id, it.text, it.done) },
        note = after.note,
        customDueAt = after.personalDueAt,
    )

    private data class Titled(val name: String, val course: String, val dueAt: Long?) {
        constructor(task: SuloTask) : this(task.name, task.course, task.dueAt)
    }

    private data class Noted(val done: Boolean, val tickedAt: Long?, val snoozedUntil: Long?, val steps: List<Any>, val note: String, val personalDueAt: Long?) {
        constructor(task: SuloTask) : this(task.done, task.tickedAt, task.snoozedUntil, task.steps, task.note, task.personalDueAt)
    }
}
