package dev.ikrar.sulo.core.radar

import dev.ikrar.sulo.core.model.Change
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.model.CourseSnapshot
import dev.ikrar.sulo.core.model.PARSER_VERSION
import dev.ikrar.sulo.core.model.SnapshotItem
import dev.ikrar.sulo.core.model.Task
import dev.ikrar.sulo.core.moodle.CourseItem

/** Absent this many checks in a row before it counts as removed. */
private const val REMOVED_AFTER_MISSES = 2

internal class CourseDiff(val next: CourseSnapshot, val changes: List<Change>)

/**
 * What changed in a course since the last snapshot. The first snapshot, and the first after [PARSER_VERSION] went up,
 * says nothing. Only for an answer that was read whole: a failed one is never "everything was removed".
 */
internal fun diffCourse(previous: CourseSnapshot?, fresh: List<CourseItem>, userId: Long, courseId: Long, now: Long): CourseDiff {
    val before = previous?.takeIf { it.parserVersion == PARSER_VERSION }
    val items = fresh.associate { it.id.toString() to it.snapshot(before?.items?.get(it.id.toString())?.firstSeenAt ?: now) }
    val next = CourseSnapshot(userId, courseId, now, PARSER_VERSION, items)
    if (before == null) return CourseDiff(next, emptyList())

    val seen = fresh.flatMap { changesOf(before.items[it.id.toString()], it, courseId, before.fetchedAt) }
    val absent = before.items.filterKeys { it !in items }.values.sortedBy { it.cmId }
    val (gone, missing) = absent.map { it.copy(missCount = it.missCount + 1) }.partition { it.missCount >= REMOVED_AFTER_MISSES }
    val removed = gone.map { Change(ChangeKind.REMOVED, courseId, it.cmId, it.module, it.name, since = before.fetchedAt) }
    return CourseDiff(next.copy(items = items + missing.associateBy { it.cmId.toString() }), seen + removed)
}

private fun CourseItem.snapshot(firstSeenAt: Long) =
    SnapshotItem(id, module, name, sectionId, section, isVisible, isOpenToUser, url, firstSeenAt, missCount = 0)

private fun changesOf(before: SnapshotItem?, item: CourseItem, courseId: Long, since: Long): List<Change> {
    val here = Change(ChangeKind.ADDED, courseId, item.id, item.module, since = since)
    if (before == null) return listOf(here.copy(name = item.name, url = item.url))
    val wasVisible = before.visible && before.uservisible
    val isVisible = item.isVisible && item.isOpenToUser
    return listOfNotNull(
        here.copy(kind = ChangeKind.RENAMED, fromName = before.name, toName = item.name, url = item.url).takeIf { before.name != item.name },
        here.copy(kind = ChangeKind.HIDDEN, name = item.name).takeIf { wasVisible && !isVisible },
        here.copy(kind = ChangeKind.SHOWN, name = item.name, url = item.url).takeIf { !wasVisible && isVisible },
    )
}

/** New tasks and moved due dates. The first calendar answer after the radar starts says nothing. */
internal fun diffTasks(previous: List<Task>, next: List<Task>, isBaseline: Boolean): List<Change> {
    if (isBaseline) return emptyList()
    val before = previous.associateBy { it.eventId }
    return next.filter { it.missingSince == null }.mapNotNull { task ->
        val old = before[task.eventId]
        val here = Change(ChangeKind.TASK_ADDED, task.courseId, task.cmId, name = task.name, url = task.url, eventId = task.eventId)
        when {
            old == null -> here.copy(dueAt = task.dueAt)
            old.dueAt != task.dueAt -> here.copy(kind = ChangeKind.DUE_CHANGED, fromDue = old.dueAt, toDue = task.dueAt)
            else -> null
        }
    }
}
