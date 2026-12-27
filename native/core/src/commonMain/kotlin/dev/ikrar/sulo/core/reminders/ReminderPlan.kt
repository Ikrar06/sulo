package dev.ikrar.sulo.core.reminders

import dev.ikrar.sulo.core.model.ChangeLogEntry
import dev.ikrar.sulo.core.model.SessionState
import dev.ikrar.sulo.core.radar.allows
import dev.ikrar.sulo.core.radar.newsCategory

private const val DAY = 86_400L

/** Older news is no longer news. */
private const val NEWS_MAX_AGE = 7 * DAY
internal const val MAX_COURSE_NOTICES = 3
private const val SESSION_PREFIX = "s:"

internal class Plan(
    val send: List<Notice>,
    /** To store before anything is shown. */
    val done: List<String>,
    /** When to plan again; null when nothing waits. */
    val nextAt: Long?,
)

internal fun newsKey(entry: ChangeLogEntry): String = "c:${entry.id}"
internal fun sessionKey(expiredAt: Long): String = "$SESSION_PREFIX$expiredAt"

/**
 * Nothing in quiet hours; what they held comes after them as one summary. News of a kind that is off, or too old, is
 * done without a word, so turning the kind on later does not bring it back.
 */
private fun planNews(input: PlanInput): Part {
    val waiting = input.news.filter { it.notify && newsKey(it) !in input.sent }
    val (fresh, stale) = waiting.partition { input.prefs.news.allows(newsCategory(it.change)) && input.now - it.at <= NEWS_MAX_AGE }
    val passed = stale.map(::newsKey)
    if (fresh.isEmpty()) return Part(done = passed)
    if (input.isQuiet(input.now)) return Part(done = passed, wakes = listOf(input.afterQuiet(input.now)))
    val courses = fresh.groupBy { it.change.courseId }
    val send = if (courses.size > MAX_COURSE_NOTICES || fresh.any { input.isQuiet(it.at) }) {
        listOf(Notice(NoticeKind.NEWS_SUMMARY, "chs:${input.now}", count = fresh.size, courses = courses.size))
    } else {
        courses.map { (courseId, news) ->
            Notice(NoticeKind.NEWS, news.singleOrNull()?.id ?: "chg:${courseId ?: "x"}:${input.now}", courseId = courseId, news = news)
        }
    }
    return Part(send, passed + fresh.map(::newsKey))
}

/**
 * "Masuk lagi ke SIKOLA" has its own notification only while the morning summary, which offers it otherwise, is off:
 * once per ended session, not before the data is a day old, and never two within a day.
 */
private fun planSession(input: PlanInput): Part {
    val expiredAt = input.session.expiredAt
    val isInMorning = input.reminders.enabled && input.reminders.morning.enabled
    if (input.session.state != SessionState.EXPIRED || expiredAt == null || isInMorning) return Part()
    val key = sessionKey(expiredAt)
    if (key in input.sent) return Part()
    val lastSent = input.sent.filterKeys { it.startsWith(SESSION_PREFIX) }.values.maxOrNull()
    val at = input.afterQuiet(listOfNotNull(expiredAt, input.session.dataAt?.plus(DAY), lastSent?.plus(DAY)).max())
    return if (at > input.now) Part(wakes = listOf(at)) else Part(listOf(Notice(NoticeKind.SESSION, key)), listOf(key))
}

/** What to say now, what is done with, and when to look again. The same input always gives the same plan. */
internal fun planReminders(input: PlanInput): Plan {
    val ofTasks = if (input.reminders.enabled) listOf(planTasks(input), planMorning(input)) else emptyList()
    val all = (ofTasks + planSession(input) + planNews(input) + planCalendar(input) + planNudges(input) + planKrs(input)).together()
    return Plan(all.send, all.done.distinct(), all.wakes.filter { it > input.now }.minOrNull())
}
