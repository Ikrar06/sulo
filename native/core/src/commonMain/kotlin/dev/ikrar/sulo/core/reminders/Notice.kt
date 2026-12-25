package dev.ikrar.sulo.core.reminders

import dev.ikrar.sulo.core.calendar.AcademicEvent
import dev.ikrar.sulo.core.calendar.EventStage
import dev.ikrar.sulo.core.model.ChangeLogEntry
import dev.ikrar.sulo.core.model.Task

public enum class NoticeKind(internal val key: String) {
    /** One task's reminder, or its snooze. */
    TASK("task"),

    /** Several tasks at once: missed, or held by quiet hours. */
    TASKS("summary"),
    MORNING("morning"),

    /** "Masuk lagi ke SIKOLA", once per ended session. */
    SESSION("session"),

    /** News of one course. */
    NEWS("changes"),

    /** News of more than three courses, or held by quiet hours. */
    NEWS_SUMMARY("changes_summary"),

    /** A date of the academic calendar. */
    CALENDAR("calendar"),

    /** A KRS window of NEOSIA closes in three days, or tomorrow. */
    KRS("krs"),

    /** Worth opening a NEOSIA page now. */
    NUDGE("nudge"),
}

public enum class Nudge(internal val key: String) { GRADES("grades"), KRS("krs") }

/** The places a student signs in to. */
public enum class Source { SIKOLA, NEOSIA, SIPAKAMASE }

public data class ClassStart(val name: String, /** Local, "07:30". */ val start: String)

public data class MorningCounts(
    val overdue: Int,
    val today: Int,
    val tomorrow: Int,
    /** Titles of the calendar's events that start or end today. */
    val events: List<String>,
    val classes: List<ClassStart>,
)

/** A notification to show, without its words. Which fields are set follows from [kind]. */
public data class Notice(
    val kind: NoticeKind,
    val key: String,
    /** TASK; for TASKS the one due first. */
    val task: Task? = null,
    val isSnoozed: Boolean = false,
    /** TASKS and NEWS_SUMMARY. */
    val count: Int = 0,
    /** NEWS_SUMMARY. */
    val courses: Int = 0,
    /** Null when the morning only has [relogin] to say. */
    val morning: MorningCounts? = null,
    /** Offered in the morning: sessions that ended. */
    val relogin: List<Source> = emptyList(),
    /** NEWS; null for news of no course. */
    val courseId: Long? = null,
    val news: List<ChangeLogEntry> = emptyList(),
    val event: AcademicEvent? = null,
    /** CALENDAR and KRS. */
    val stage: EventStage? = null,
    val krs: KrsWindow? = null,
    val nudge: Nudge? = null,
)

public data class KrsWindow(
    val start: String,
    val end: String,
    /** NEOSIA's own label, such as "Perubahan KRS". */
    val caption: String?,
    /** NEOSIA listed no window, so this is the academic calendar's. */
    val isFromCalendar: Boolean = false,
)

/** What a tap needs: "task|<event>|<key>", "changes|<entry>", "changes|course:<id>|<key>", "session|<key>" and so on. */
public fun notificationId(notice: Notice): String = when {
    notice.kind == NoticeKind.TASK -> "task|${notice.task?.eventId}|${notice.key}"
    // The tap opens the sign-in.
    notice.kind == NoticeKind.MORNING && notice.relogin.isNotEmpty() -> "session|${notice.key}"
    notice.kind == NoticeKind.NEWS && notice.news.size == 1 -> "changes|${notice.news.first().id}"
    notice.kind == NoticeKind.NEWS && notice.courseId != null -> "changes|course:${notice.courseId}|${notice.key}"
    else -> "${notice.kind.key}|${notice.key}"
}

public data class NotificationTarget(val kind: String, val eventId: Long? = null, val entryId: String? = null, val courseId: Long? = null)

public fun parseNotificationId(id: String): NotificationTarget {
    val parts = id.split('|')
    val second = parts.getOrNull(1)?.ifEmpty { null }
    return when (parts[0]) {
        "task" -> NotificationTarget("task", eventId = second?.toLongOrNull())
        "changes" -> {
            val courseId = second?.takeIf { it.startsWith(COURSE) }?.removePrefix(COURSE)?.toLongOrNull()
            NotificationTarget("changes", entryId = second.takeIf { courseId == null }, courseId = courseId)
        }
        else -> NotificationTarget(parts[0])
    }
}

private const val COURSE = "course:"
