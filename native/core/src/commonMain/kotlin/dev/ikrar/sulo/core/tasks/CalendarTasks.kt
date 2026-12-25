package dev.ikrar.sulo.core.tasks

import dev.ikrar.sulo.core.model.Task
import dev.ikrar.sulo.core.moodle.CalendarEvent
import dev.ikrar.sulo.core.net.Address
import dev.ikrar.sulo.core.net.isPlainNumber
import dev.ikrar.sulo.core.text.trimSpace

private const val DAY = 86_400L
private const val MAX_ID_DIGITS = 15

/** Grades given at the end of a semester come after the course ended. */
private const val SEMESTER_GRACE_DAYS = 30

/** When the course has no usable end date. */
private const val SEMESTER_FALLBACK_DAYS = 180
private const val KEEP_MAX_DAYS = 240

/** Until when a task that left SIKOLA's calendar is kept. [courseEnd] is null when it is not set. */
internal fun keepUntil(task: Task, courseEnd: Long?): Long {
    val base = task.dueAt ?: task.missingSince ?: task.firstSeenAt
    val fromCourse = courseEnd?.takeIf { it > base }?.plus(SEMESTER_GRACE_DAYS * DAY)
    return minOf(base + KEEP_MAX_DAYS * DAY, fromCourse ?: (base + SEMESTER_FALLBACK_DAYS * DAY))
}

internal fun cmIdOf(url: String): Long? {
    val address = Address.parse(url)?.takeIf { it.path.startsWith("/mod/") } ?: return null
    return address.parameter("id")?.takeIf { isPlainNumber(it, MAX_ID_DIGITS) }?.toLong()?.takeIf { it > 0 }
}

/** The kind comes from the module's code, never from translated words. Quiz deadlines are tasks too. */
internal fun taskFromEvent(event: CalendarEvent, now: Long, previous: Task?): Task {
    val url = event.url.ifEmpty { event.actionUrl.orEmpty() }
    return Task(
        eventId = event.id,
        cmId = cmIdOf(url),
        courseId = event.courseId,
        name = event.activityName?.trimSpace().orEmpty().ifEmpty { event.name },
        module = event.module ?: "unknown",
        dueAt = event.dueAt.takeIf { it > 0 },
        url = url,
        overdue = event.isOverdue,
        firstSeenAt = previous?.firstSeenAt ?: now,
        lastSeenAt = now,
        missingSince = null,
    )
}

/**
 * Puts a fresh calendar answer into the stored tasks. One that is missing while its due date lies in the window that
 * was asked for was probably handed in; one whose due date left the window first is past, because Sulo cannot tell.
 * Both stay until [keepUntil], for grades that come late. [courseEnds] holds only courses with an end date.
 */
internal fun mergeTasks(previous: List<Task>, events: List<CalendarEvent>, now: Long, lookbackDays: Int, courseEnds: Map<Long, Long>): List<Task> {
    val known = previous.associateBy { it.eventId }
    val fresh = events.map { taskFromEvent(it, now, known[it.id]) }
    val freshIds = fresh.map { it.eventId }.toSet()
    val freshCmIds = fresh.mapNotNull { it.cmId }.toSet()
    val windowStart = now - lookbackDays * DAY

    val missing = previous
        // A task known only from its grade report gives way to its own calendar event.
        .filter { it.eventId !in freshIds && !(it.fromReport == true && it.cmId in freshCmIds) }
        .map { task ->
            when {
                task.missingSince != null -> task
                task.dueAt != null && task.dueAt < windowStart -> task.copy(missingSince = now, pastWindow = true)
                else -> task.copy(missingSince = now)
            }
        }
        .filter { now <= keepUntil(it, courseEnds[it.courseId]) }
    return fresh + missing
}

internal fun upcomingCourseIds(tasks: List<Task>, now: Long): Set<Long> =
    tasks.filter { it.missingSince == null && it.dueAt != null && it.dueAt >= now }.map { it.courseId }.toSet()
