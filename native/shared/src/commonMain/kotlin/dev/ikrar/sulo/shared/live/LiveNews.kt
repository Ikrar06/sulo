package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.courses.sikolaName
import dev.ikrar.sulo.core.model.Change
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.model.ChangeLogEntry
import dev.ikrar.sulo.core.radar.changeUrl
import dev.ikrar.sulo.core.radar.isNewTaskActivity
import dev.ikrar.sulo.shared.News
import dev.ikrar.sulo.shared.NewsKind
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn

/** What was logged, as the news page tells it. News of a course that is no longer kept is left out: nobody could say what it is of. */
internal fun newsOf(log: List<ChangeLogEntry>, kept: KeptTasks, zone: TimeZone): List<News> {
    val courses = kept.courses.associate { it.id to sikolaName(it) }
    val tasks = kept.tasks.filter { it.cmId != null }.associate { it.cmId to it.eventId }
    return log.mapNotNull { entry ->
        val change = entry.change
        val kind = kindOf(change)
        // What another site tells stands on its own, also when its course is not followed here.
        val course = if (change.kind in ELSEWHERE) "" else change.courseId?.let { courses[it] ?: return@mapNotNull null }.orEmpty()
        News(
            id = entry.id,
            kind = kind,
            at = entry.at,
            name = nameOf(change),
            course = course,
            taskId = (change.eventId ?: tasks[change.cmId])?.toString(),
            was = change.fromDue,
            due = if (change.kind == ChangeKind.CALENDAR_MOVED) change.lastDay(zone) else change.dueAt ?: change.toDue,
            author = change.author.orEmpty(),
            body = (if (change.kind == ChangeKind.ACTIVITY_STATUS) change.toName else change.body).orEmpty(),
            link = changeUrl(change).orEmpty(),
            seen = entry.seen,
        )
    }
}

private val ELSEWHERE = setOf(
    ChangeKind.NEOSIA_GRADE, ChangeKind.SCHEDULE_CHANGED, ChangeKind.KRS_APPROVED, ChangeKind.CALENDAR_MOVED, ChangeKind.ACTIVITY_STATUS,
    ChangeKind.ACTIVITY_NEW, ChangeKind.ACTIVITY_COMPANION, ChangeKind.ACTIVITY_SCORED, ChangeKind.COURSE_IN_NEOSIA,
)

private fun kindOf(change: Change): NewsKind = when (change.kind) {
    ChangeKind.ADDED, ChangeKind.SHOWN -> if (isNewTaskActivity(change)) NewsKind.TASK else NewsKind.MATERIAL
    ChangeKind.TASK_ADDED -> NewsKind.TASK
    ChangeKind.REMOVED -> NewsKind.REMOVED
    ChangeKind.RENAMED -> NewsKind.RENAMED
    ChangeKind.HIDDEN -> NewsKind.HIDDEN
    ChangeKind.DUE_CHANGED -> NewsKind.DUE
    ChangeKind.TASK_TEXT -> NewsKind.INSTRUCTIONS
    ChangeKind.GRADE, ChangeKind.GRADE_FEEDBACK -> NewsKind.GRADE
    ChangeKind.GRADE_CHANGED -> NewsKind.GRADE_CHANGED
    ChangeKind.COMMENT -> NewsKind.COMMENT
    ChangeKind.RETURNED -> NewsKind.RETURNED
    ChangeKind.GROUP_HANDED_IN -> NewsKind.GROUP
    ChangeKind.ANNOUNCEMENT, ChangeKind.FORUM -> NewsKind.ANNOUNCEMENT
    ChangeKind.NO_POINTS -> NewsKind.NO_POINTS
    ChangeKind.CALENDAR_MOVED -> NewsKind.PERIOD_MOVED
    ChangeKind.NEOSIA_GRADE -> NewsKind.FINAL_GRADE
    ChangeKind.SCHEDULE_CHANGED -> NewsKind.SCHEDULE
    ChangeKind.KRS_APPROVED -> NewsKind.KRS_APPROVED
    ChangeKind.ACTIVITY_STATUS -> NewsKind.ACTIVITY
    ChangeKind.ACTIVITY_NEW -> NewsKind.ACTIVITY_NEW
    ChangeKind.ACTIVITY_COMPANION -> NewsKind.ACTIVITY_COMPANION
    ChangeKind.ACTIVITY_SCORED -> NewsKind.ACTIVITY_SCORED
    ChangeKind.COURSE_IN_NEOSIA -> NewsKind.IN_NEOSIA
    ChangeKind.OTHER_NOTIFICATION -> NewsKind.OTHER
}

/** SIKOLA's line about a grade is a whole sentence in its own language, so it gives no name. */
private fun nameOf(change: Change): String = when (change.kind) {
    ChangeKind.RENAMED -> change.toName
    ChangeKind.GRADE_FEEDBACK -> null
    ChangeKind.FORUM, ChangeKind.OTHER_NOTIFICATION -> change.notification?.subject
    else -> change.name
}.orEmpty()

private fun Change.lastDay(zone: TimeZone): Long? = (endDay ?: startDay)?.let { LocalDate.parse(it).atStartOfDayIn(zone).epochSeconds }
