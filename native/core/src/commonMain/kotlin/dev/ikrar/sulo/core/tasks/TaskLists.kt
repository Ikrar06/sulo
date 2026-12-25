package dev.ikrar.sulo.core.tasks

import dev.ikrar.sulo.core.model.Task
import dev.ikrar.sulo.core.model.TaskLocalState
import dev.ikrar.sulo.core.time.calendarDaysBetween

private const val HOUR = 3600L

/** In the order they are shown. SOON is today and tomorrow, WEEK is within 7 days. */
public enum class TaskGroup { OVERDUE, SOON, WEEK, LATER, UNDATED }

public enum class Urgency { OVERDUE, DAY, THREE_DAYS, NORMAL }

/** Tasks that wait for the student: of a followed course or their own, still in the calendar, not marked done. */
public fun pendingTasks(tasks: List<Task>, states: Map<String, TaskLocalState>, activeCourseIds: Set<Long>): List<Task> =
    tasks.filter { it.missingSince == null && followsTask(activeCourseIds, it) && !states.of(it.eventId).doneManually }

public fun taskGroup(dueAt: Long?, now: Long, timeZone: String): TaskGroup {
    if (dueAt == null) return TaskGroup.UNDATED
    if (dueAt < now) return TaskGroup.OVERDUE
    val days = calendarDaysBetween(now, dueAt, timeZone)
    return if (days <= 1) TaskGroup.SOON else if (days < 7) TaskGroup.WEEK else TaskGroup.LATER
}

/** Every group, by local calendar day, each by due time and then by name. [names]: see assignCourseColors. */
public fun groupTasks(tasks: List<Task>, now: Long, timeZone: String, names: Comparator<String>): Map<TaskGroup, List<Task>> {
    val order = Comparator<Task> { a, b ->
        (a.dueAt ?: Long.MAX_VALUE).compareTo(b.dueAt ?: Long.MAX_VALUE).let { if (it != 0) it else names.compare(a.name, b.name) }
    }
    val found = tasks.groupBy { taskGroup(it.dueAt, now, timeZone) }
    return TaskGroup.entries.associateWith { found[it].orEmpty().sortedWith(order) }
}

/** For the dot and the time left; never the only sign. */
public fun urgencyOf(dueAt: Long?, now: Long): Urgency = when {
    dueAt == null -> Urgency.NORMAL
    dueAt < now -> Urgency.OVERDUE
    dueAt - now < 24 * HOUR -> Urgency.DAY
    dueAt - now < 72 * HOUR -> Urgency.THREE_DAYS
    else -> Urgency.NORMAL
}

/** Overdue, or due within 24 hours. */
public fun badgeCount(tasks: List<Task>, now: Long): Int = tasks.count { it.dueAt != null && it.dueAt - now < 24 * HOUR }

public data class PersonalDue(val tasks: List<Task>, /** Events whose due time is the student's own. */ val personal: Set<Long>)

/** The student's own due time stands in where SIKOLA gives none. A real one always stays. */
public fun applyPersonalDue(tasks: List<Task>, states: Map<String, TaskLocalState>): PersonalDue {
    val own = tasks.filter { it.dueAt == null }.mapNotNull { task -> states[task.eventId.toString()]?.customDueAt?.let { task.eventId to it } }.toMap()
    return PersonalDue(tasks.map { if (it.dueAt == null && it.eventId in own) it.copy(dueAt = own[it.eventId]) else it }, own.keys)
}

/** "Lihat nilai" is offered: before its due time an assignment cannot have a grade, and asking would cost a request. */
public fun showsGradeCard(task: Task, isDone: Boolean, now: Long): Boolean =
    task.module == ASSIGN_MODULE && task.cmId != null && (isDone || task.missingSince != null || task.dueAt != null && task.dueAt <= now)

public fun isGraded(task: Task, graded: Set<Long>): Boolean = task.module == ASSIGN_MODULE && task.cmId != null && task.cmId in graded

internal const val ASSIGN_MODULE: String = "assign"
