package dev.ikrar.sulo.core.radar

import dev.ikrar.sulo.core.model.Change
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.model.ChangeLogEntry

public const val LOG_LIMIT: Int = 200
private const val DAY = 86_400L

/** A task due later than this is not new: it only entered the window the calendar is asked for. */
internal const val FAR_TASK_DAYS = 85

/** The mark on a task row lasts this long, or this many openings of the app. */
private const val MARKER_SECONDS = DAY
private const val MARKER_OPENS = 3

/** A task that follows its own activity within this time is the same news. */
private const val MERGE_WINDOW_SECONDS = DAY

/** From the content and the snapshot it was compared with, never from the time: seen twice is still one entry. */
internal fun entryId(change: Change): String = when (change.kind) {
    ChangeKind.TASK_ADDED -> "task:${change.eventId}:added"
    ChangeKind.DUE_CHANGED -> "task:${change.eventId}:due:${change.toDue ?: "none"}"
    ChangeKind.TASK_TEXT -> "task:${change.cmId}:text:${change.since}"
    ChangeKind.GRADE_FEEDBACK, ChangeKind.FORUM, ChangeKind.OTHER_NOTIFICATION -> "note:${change.notification?.id}"
    ChangeKind.RENAMED -> "cm:${change.courseId}:${change.cmId}:renamed:${change.since}:${change.toName}"
    ChangeKind.NEOSIA_GRADE -> "neosia:grade:${change.key}"
    ChangeKind.GRADE -> "grade:${change.courseId}:${change.key}"
    ChangeKind.GRADE_CHANGED -> "grade:${change.courseId}:${change.key}:changed:${change.since}"
    ChangeKind.COMMENT -> "grade:${change.courseId}:${change.key}:comment"
    ChangeKind.RETURNED -> "handin:${change.cmId}:returned:${change.since}"
    ChangeKind.GROUP_HANDED_IN -> "handin:${change.cmId}:group:${change.since}"
    ChangeKind.ANNOUNCEMENT -> "forum:${change.key}"
    ChangeKind.NO_POINTS -> "attendance:${change.courseId}:${change.taken}"
    ChangeKind.CALENDAR_MOVED -> "calendar:${change.key}:${change.startDay}:${change.endDay ?: "open"}"
    ChangeKind.SCHEDULE_CHANGED -> "neosia:schedule:${change.key}"
    ChangeKind.KRS_APPROVED -> "neosia:krs:${change.key}"
    ChangeKind.ACTIVITY_STATUS -> "sipakamase:${change.key}"
    ChangeKind.ACTIVITY_NEW -> "sipakamase:new:${change.key}"
    ChangeKind.ACTIVITY_COMPANION -> "sipakamase:companion:${change.key}"
    ChangeKind.ACTIVITY_SCORED -> "sipakamase:scored:${change.key}"
    ChangeKind.COURSE_IN_NEOSIA -> "sipakamase:neosia:${change.key}"
    ChangeKind.ADDED -> "cm:${change.courseId}:${change.cmId}:added:${change.since}"
    ChangeKind.REMOVED -> "cm:${change.courseId}:${change.cmId}:removed:${change.since}"
    ChangeKind.HIDDEN -> "cm:${change.courseId}:${change.cmId}:hidden:${change.since}"
    ChangeKind.SHOWN -> "cm:${change.courseId}:${change.cmId}:shown:${change.since}"
}

internal val Change.isNewActivity: Boolean get() = kind == ChangeKind.ADDED || kind == ChangeKind.SHOWN

/** Decided once, when it is logged. Settings and quiet hours come later. */
private fun mayNotify(change: Change, log: List<ChangeLogEntry>, now: Long): Boolean = when (change.kind) {
    ChangeKind.ADDED, ChangeKind.SHOWN -> change.module != "label"
    ChangeKind.TASK_ADDED -> {
        val isFar = change.dueAt != null && change.dueAt - now > FAR_TASK_DAYS * DAY
        // Already told as new material.
        val isTold = change.cmId != null && log.any { it.notify && it.change.isNewActivity && it.change.cmId == change.cmId }
        !isFar && !isTold
    }
    ChangeKind.TASK_TEXT -> change.isHandedIn != true
    ChangeKind.DUE_CHANGED, ChangeKind.GRADE_FEEDBACK, ChangeKind.FORUM, ChangeKind.NEOSIA_GRADE,
    ChangeKind.GRADE, ChangeKind.GRADE_CHANGED, ChangeKind.COMMENT, ChangeKind.RETURNED, ChangeKind.GROUP_HANDED_IN, ChangeKind.ANNOUNCEMENT,
    ChangeKind.NO_POINTS, ChangeKind.CALENDAR_MOVED, ChangeKind.SCHEDULE_CHANGED, ChangeKind.KRS_APPROVED,
    ChangeKind.ACTIVITY_NEW, ChangeKind.ACTIVITY_COMPANION, ChangeKind.ACTIVITY_SCORED, ChangeKind.COURSE_IN_NEOSIA -> true
    // An activity's status has its own notice, with the reminders of the MKPK.
    ChangeKind.REMOVED, ChangeKind.HIDDEN, ChangeKind.RENAMED, ChangeKind.OTHER_NOTIFICATION, ChangeKind.ACTIVITY_STATUS -> false
}

/**
 * Adds a sync's changes, newest sync first. A task is one piece of news however it is found: found together with its
 * activity, only the task stays; found after its activity, that entry becomes the task and keeps its id, so it never
 * notifies twice; found before it, the later "new activity" is dropped.
 */
internal fun appendChanges(log: List<ChangeLogEntry>, changes: List<Change>, now: Long): List<ChangeLogEntry> {
    val taskCmIds = (changes + log.map { it.change }).filter { it.kind == ChangeKind.TASK_ADDED }.mapNotNull { it.cmId }.toSet()
    var older = log
    val ids = log.map { it.id }.toMutableSet()
    val fresh = mutableListOf<ChangeLogEntry>()
    for (change in changes) {
        if (change.isNewActivity && change.cmId in taskCmIds) continue
        val activity = if (change.kind == ChangeKind.TASK_ADDED && change.cmId != null) {
            older.firstOrNull { it.change.isNewActivity && it.change.cmId == change.cmId && now - it.at < MERGE_WINDOW_SECONDS }
        } else {
            null
        }
        if (activity != null) {
            older = older.map { if (it === activity) it.copy(change = change) else it }
        } else if (ids.add(entryId(change))) {
            fresh += ChangeLogEntry(entryId(change), now, change, mayNotify(change, older, now), seen = false, opens = 0)
        }
    }
    return (fresh + older).take(LOG_LIMIT)
}

public fun markAllSeen(log: List<ChangeLogEntry>): List<ChangeLogEntry> = log.map { it.copy(seen = true) }

private fun isMarkerActive(entry: ChangeLogEntry, now: Long): Boolean =
    (entry.change.kind == ChangeKind.TASK_ADDED || entry.change.kind == ChangeKind.DUE_CHANGED) &&
        now - entry.at < MARKER_SECONDS && entry.opens < MARKER_OPENS

/** Counts one opening of the app against every mark that is still shown. */
public fun countOpen(log: List<ChangeLogEntry>, now: Long): List<ChangeLogEntry> =
    log.map { if (isMarkerActive(it, now)) it.copy(opens = it.opens + 1) else it }

public enum class TaskMarker { NEW, DUE_CHANGED }

/** The mark on each task's row, by event id; the newest entry decides. */
public fun taskMarkers(log: List<ChangeLogEntry>, now: Long): Map<Long, TaskMarker> =
    log.filter { isMarkerActive(it, now) }.asReversed().mapNotNull { entry ->
        entry.change.eventId?.let { it to if (entry.change.kind == ChangeKind.TASK_ADDED) TaskMarker.NEW else TaskMarker.DUE_CHANGED }
    }.toMap()

/** Activities with a deadline. Matched on the module's code; a new one is a task, never "new material". */
internal val TASK_MODULES = setOf("assign", "quiz", "workshop", "lesson", "scorm", "h5pactivity")

public fun isNewTaskActivity(change: Change): Boolean = change.isNewActivity && (change.module in TASK_MODULES || change.isTask == true)
