package dev.ikrar.sulo.core.watch

import dev.ikrar.sulo.core.reminders.MAX_COURSE_NOTICES
import dev.ikrar.sulo.core.text.isSpace
import dev.ikrar.sulo.core.time.DayWindow

private const val NAME_MAX = 60

/** A notification of the worker, without its words. Each is about one of three things. */
public data class WatchNotice(
    /** The same shapes as notificationId, for the tap. */
    val id: String,
    /** One piece of news; null when there are several. */
    val news: WatchNews? = null,
    /** Its name, cut to fit. */
    val name: String? = null,
    /** Null: a course the app does not know, or a summary over courses. */
    val courseName: String? = null,
    val count: Int = 1,
    /** Above 0 for a summary: news of this many courses. */
    val courses: Int = 0,
)

/** What to show now, and what to keep until quiet hours are over. */
public data class WatchNotices(val send: List<WatchNotice>, val hold: List<WatchNews>)

/** One per course; one for everything when it spans more than three courses or was held by quiet hours. */
public fun watchNotices(plan: WatchPlan, news: List<WatchNews>, held: List<WatchNews>, now: Long, minuteOfDay: Int): WatchNotices {
    val all = held + news
    if (all.isEmpty()) return WatchNotices(emptyList(), emptyList())
    if (plan.quiet.enabled && DayWindow(plan.quiet.startMin, plan.quiet.endMin).contains(minuteOfDay)) return WatchNotices(emptyList(), all)
    val courses = all.groupBy { it.courseId }
    if (held.isNotEmpty() || courses.size > MAX_COURSE_NOTICES) {
        return WatchNotices(listOf(WatchNotice("changes_summary|chs:$now", count = all.size, courses = courses.size)), emptyList())
    }
    return WatchNotices(courses.map { (id, found) -> courseNotice(plan, id, found, now) }, emptyList())
}

private fun courseNotice(plan: WatchPlan, courseId: Long?, found: List<WatchNews>, now: Long): WatchNotice {
    val courseName = plan.courseNames["$courseId"]
    val only = found.singleOrNull()
    if (only != null) return WatchNotice("changes|${only.key}", only, only.name?.let(::cut), courseName)
    val course = courseId ?: "x"
    return WatchNotice("changes|course:$course|chg:$course:$now", courseName = courseName, count = found.size)
}

private fun cut(name: String): String = if (name.length > NAME_MAX) name.take(NAME_MAX - 1).trimEnd(::isSpace) + "…" else name
