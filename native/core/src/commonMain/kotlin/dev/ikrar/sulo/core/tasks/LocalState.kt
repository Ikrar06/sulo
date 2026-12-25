package dev.ikrar.sulo.core.tasks

import dev.ikrar.sulo.core.model.TaskLocalState
import dev.ikrar.sulo.core.model.TaskStep
import dev.ikrar.sulo.core.text.trimSpace

// What the student adds to a task: done, a snooze, a note, steps, an own due time. Kept by event id, on this device.

// So that a stray paste cannot fill the storage.
public const val NOTE_MAX: Int = 2000
public const val STEP_MAX: Int = 200
public const val STEPS_MAX: Int = 30

public fun Map<String, TaskLocalState>.of(eventId: Long): TaskLocalState =
    this[eventId.toString()] ?: TaskLocalState(eventId, doneManually = false, snoozedUntil = null, steps = emptyList(), note = "")

private fun Map<String, TaskLocalState>.changed(eventId: Long, change: (TaskLocalState) -> TaskLocalState): Map<String, TaskLocalState> =
    this + (eventId.toString() to change(of(eventId)))

public fun setDone(states: Map<String, TaskLocalState>, eventId: Long, isDone: Boolean): Map<String, TaskLocalState> =
    states.changed(eventId) { it.copy(doneManually = isDone) }

public fun setSnooze(states: Map<String, TaskLocalState>, eventId: Long, until: Long?): Map<String, TaskLocalState> =
    states.changed(eventId) { it.copy(snoozedUntil = until) }

/** A due time of the student's own, for a task SIKOLA gives none; null takes it away. */
public fun setCustomDue(states: Map<String, TaskLocalState>, eventId: Long, at: Long?): Map<String, TaskLocalState> =
    states.changed(eventId) { it.copy(customDueAt = at) }

public fun setNote(states: Map<String, TaskLocalState>, eventId: Long, note: String): Map<String, TaskLocalState> =
    states.changed(eventId) { it.copy(note = note.take(NOTE_MAX)) }

/** Blank text and a step too many change nothing. The caller makes the [id]. */
public fun addStep(states: Map<String, TaskLocalState>, eventId: Long, text: String, id: String): Map<String, TaskLocalState> {
    val clean = text.trimSpace().take(STEP_MAX)
    if (clean.isEmpty() || states.of(eventId).steps.size >= STEPS_MAX) return states
    return states.changed(eventId) { it.copy(steps = it.steps + TaskStep(id, clean, done = false)) }
}

public fun toggleStep(states: Map<String, TaskLocalState>, eventId: Long, stepId: String): Map<String, TaskLocalState> =
    states.changed(eventId) { state -> state.copy(steps = state.steps.map { if (it.id == stepId) it.copy(done = !it.done) else it }) }

public fun removeStep(states: Map<String, TaskLocalState>, eventId: Long, stepId: String): Map<String, TaskLocalState> =
    states.changed(eventId) { state -> state.copy(steps = state.steps.filterNot { it.id == stepId }) }

/** Without the state of tasks that are gone. */
internal fun pruneTaskState(states: Map<String, TaskLocalState>, existing: Set<Long>): Map<String, TaskLocalState> =
    states.filterKeys { it.toLongOrNull() in existing }
