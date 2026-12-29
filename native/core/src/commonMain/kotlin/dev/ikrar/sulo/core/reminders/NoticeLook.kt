package dev.ikrar.sulo.core.reminders

import dev.ikrar.sulo.core.calendar.EventCategory
import dev.ikrar.sulo.core.calendar.EventStage
import dev.ikrar.sulo.core.model.Change
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.radar.NewsCategory
import dev.ikrar.sulo.core.radar.isMovedEarlier
import dev.ikrar.sulo.core.radar.isNewTaskActivity
import dev.ikrar.sulo.core.radar.newsCategory
import dev.ikrar.sulo.core.text.isSpace
import dev.ikrar.sulo.core.text.trimSpace

public enum class NoticeMood { IDLE, URGENT, SLEEPY, HAPPY }

private const val DAY = 86_400L

private fun isDayOff(notice: Notice) = notice.kind == NoticeKind.CALENDAR && notice.event?.category == EventCategory.HOLIDAY

/** The mascot beside a notification. */
public fun noticeMood(notice: Notice, now: Long): NoticeMood {
    val dueAt = notice.task?.dueAt
    val news = notice.news.map { it.change }
    val isUrgent = when (notice.kind) {
        NoticeKind.TASK -> dueAt != null && dueAt - now <= DAY
        NoticeKind.MORNING -> (notice.morning?.overdue ?: 0) > 0
        NoticeKind.CALENDAR -> notice.stage != EventStage.WEEK_BEFORE && !isDayOff(notice)
        NoticeKind.KRS -> notice.stage == EventStage.DAY_BEFORE
        NoticeKind.NEWS -> news.any(::isMovedEarlier)
        else -> false
    }
    return when {
        isUrgent -> NoticeMood.URGENT
        notice.kind == NoticeKind.SESSION -> NoticeMood.SLEEPY
        isDayOff(notice) -> NoticeMood.HAPPY
        news.any { it.kind == ChangeKind.GRADE_FEEDBACK || it.kind == ChangeKind.GRADE } || news.isNotEmpty() && news.all { it.kind == ChangeKind.NEOSIA_GRADE } -> NoticeMood.HAPPY
        else -> NoticeMood.IDLE
    }
}

public enum class NewsPart { TASKS, MATERIALS, DEADLINES, GRADES, FORUM, HAND_INS, ATTENDANCE, CAMPUS }

/**
 * One course's news by kind, in the order it came. A grade never goes with its value or subject: say only that there
 * is something new, and where.
 */
public fun newsParts(news: List<Change>): Map<NewsPart, List<Change>> = news.groupBy { change ->
    when (newsCategory(change)) {
        NewsCategory.DEADLINES -> if (change.kind == ChangeKind.DUE_CHANGED) NewsPart.DEADLINES else NewsPart.HAND_INS
        NewsCategory.GRADES -> NewsPart.GRADES
        NewsCategory.FORUM -> NewsPart.FORUM
        NewsCategory.ATTENDANCE -> NewsPart.ATTENDANCE
        NewsCategory.CAMPUS -> NewsPart.CAMPUS
        else -> if (change.kind == ChangeKind.TASK_ADDED || isNewTaskActivity(change)) NewsPart.TASKS else NewsPart.MATERIALS
    }
}

/** At most [max] characters with the "…", so the system never cuts the time off a title. Cut between words if it can. */
public fun shortName(name: String, max: Int = 40): String {
    val clean = name.trimSpace()
    if (clean.length <= max) return clean
    val room = clean.take(max - 1)
    val space = room.indexOfLast(::isSpace)
    val cut = if (isSpace(clean[max - 1]) || space <= 0) room else room.take(space)
    return cut.trimEnd { isSpace(it) || it in ",;:.-–" } + "…"
}
