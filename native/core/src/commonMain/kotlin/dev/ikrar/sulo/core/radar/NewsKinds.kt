package dev.ikrar.sulo.core.radar

import dev.ikrar.sulo.core.model.Change
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.prefs.NewsSettings

/** What the settings can turn off. */
public enum class NewsCategory { MATERIALS, DEADLINES, GRADES, FORUM, ATTENDANCE, CAMPUS }

/** Null for news that is only logged. */
public fun newsCategory(change: Change): NewsCategory? = when (change.kind) {
    ChangeKind.ADDED, ChangeKind.SHOWN, ChangeKind.TASK_ADDED -> NewsCategory.MATERIALS
    ChangeKind.DUE_CHANGED, ChangeKind.TASK_TEXT, ChangeKind.RETURNED, ChangeKind.GROUP_HANDED_IN -> NewsCategory.DEADLINES
    ChangeKind.GRADE_FEEDBACK, ChangeKind.NEOSIA_GRADE, ChangeKind.GRADE, ChangeKind.GRADE_CHANGED, ChangeKind.COMMENT -> NewsCategory.GRADES
    ChangeKind.FORUM, ChangeKind.ANNOUNCEMENT -> NewsCategory.FORUM
    ChangeKind.NO_POINTS -> NewsCategory.ATTENDANCE
    ChangeKind.CALENDAR_MOVED, ChangeKind.SCHEDULE_CHANGED, ChangeKind.KRS_APPROVED, ChangeKind.ACTIVITY_STATUS,
    ChangeKind.ACTIVITY_NEW, ChangeKind.ACTIVITY_COMPANION, ChangeKind.ACTIVITY_SCORED, ChangeKind.COURSE_IN_NEOSIA -> NewsCategory.CAMPUS
    ChangeKind.REMOVED, ChangeKind.RENAMED, ChangeKind.HIDDEN, ChangeKind.OTHER_NOTIFICATION -> null
}

internal fun NewsSettings.allows(category: NewsCategory?): Boolean = when (category) {
    NewsCategory.MATERIALS -> materials
    NewsCategory.DEADLINES -> deadlines
    NewsCategory.GRADES -> grades
    NewsCategory.FORUM -> forum
    NewsCategory.ATTENDANCE -> attendance
    NewsCategory.CAMPUS -> campus
    null -> false
}

/** Worth a word sooner than other news. */
public fun isMovedEarlier(change: Change): Boolean =
    change.kind == ChangeKind.DUE_CHANGED && change.fromDue != null && change.toDue != null && change.toDue < change.fromDue
