package dev.ikrar.sulo.core.reminders

import dev.ikrar.sulo.core.model.Task
import dev.ikrar.sulo.core.tasks.followsTask
import dev.ikrar.sulo.core.tasks.isOwnTask
import dev.ikrar.sulo.core.tasks.of

private class Candidate(
    val key: String,
    val task: Task,
    /** After quiet hours. */
    val at: Long,
    val isSnoozed: Boolean = false,
    /** The last reminder, when it may come in quiet hours. */
    val isExempt: Boolean = false,
    /** Stages held back by a snooze; done together with it. */
    val covers: List<String> = emptyList(),
)

private fun stageKey(task: Task, stage: Int) = "t:${task.eventId}:$stage:${task.dueAt}"

/** Dated, not yet due, not done, still listed, in a followed course. */
private fun remindable(input: PlanInput): List<Pair<Task, Long>> = input.tasks.mapNotNull { task ->
    val dueAt = task.dueAt
    val isOpen = task.missingSince == null && followsTask(input.activeCourseIds, task) && !input.taskState.of(task.eventId).doneManually
    if (dueAt != null && dueAt > input.now && isOpen) task to dueAt else null
}

private fun candidates(task: Task, dueAt: Long, input: PlanInput): List<Candidate> {
    val last = input.reminders.stages.min()
    val until = input.taskState.of(task.eventId).snoozedUntil?.takeIf { it < dueAt }
    val stages = input.reminders.stages.map { it to dueAt - it * 60 }
    // A snooze holds back every stage up to its time.
    val (held, free) = stages.partition { (_, at) -> until != null && at <= until }
    val out = free.map { (stage, at) ->
        val isExempt = input.reminders.lastStageDuringQuiet && stage == last
        Candidate(stageKey(task, stage), task, if (isExempt) at else input.afterQuiet(at), isExempt = isExempt)
    }
    val snooze = until?.let {
        Candidate("t:${task.eventId}:snooze:$it", task, input.afterQuiet(it), isSnoozed = true, covers = held.map { (stage, _) -> stageKey(task, stage) })
    }
    return (out + listOfNotNull(snooze)).filter { it.key !in input.sent }
}

/**
 * A reminder whose time had come before the last cycle, for a task Sulo already knew, was not missed: it only just
 * became possible (a stage turned on, "selesai" undone, a course followed, a task added). It is noted, not told.
 */
private fun isOnlyJustPossible(candidate: Candidate, input: PlanInput): Boolean {
    val cycle = input.lastCycle ?: return false
    return when {
        candidate.isSnoozed -> false
        cycle.at == null -> true
        !isOwnTask(candidate.task) && candidate.task.firstSeenAt > cycle.at -> false
        cycle.coveredUntil != null && candidate.at <= cycle.coveredUntil -> true
        // Quiet hours were still holding it then.
        !candidate.isExempt && input.isQuiet(cycle.at) -> false
        else -> candidate.at <= cycle.at
    }
}

internal fun planTasks(input: PlanInput): Part {
    val now = input.now
    val (due, later) = remindable(input).flatMap { (task, dueAt) -> candidates(task, dueAt, input) }.partition { it.at <= now }
    val (held, ready) = due.partition { !it.isExempt && input.afterQuiet(now) > now }
    val (silent, told) = ready.partition { isOnlyJustPossible(it, input) }
    // Of one task only the latest reminder speaks, for all the earlier ones.
    val picks = told.groupBy { it.task.eventId }.values.map { of -> of.maxBy { it.at } }
    val notice = when (picks.size) {
        0 -> null
        1 -> picks.first().let { Notice(NoticeKind.TASK, it.key, task = it.task, isSnoozed = it.isSnoozed) }
        else -> Notice(NoticeKind.TASKS, "sum:$now", task = picks.minBy { it.task.dueAt ?: 0L }.task, count = picks.size)
    }
    return Part(
        listOfNotNull(notice),
        (silent + told).flatMap { listOf(it.key) + it.covers },
        later.map { it.at } + if (held.isEmpty()) emptyList() else listOf(input.afterQuiet(now)),
    )
}
