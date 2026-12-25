package dev.ikrar.sulo.core.reminders

import dev.ikrar.sulo.core.model.SessionState
import dev.ikrar.sulo.core.neosia.classesToday
import dev.ikrar.sulo.core.tasks.followsTask
import dev.ikrar.sulo.core.tasks.of
import dev.ikrar.sulo.core.time.calendarDaysBetween
import dev.ikrar.sulo.core.time.nextLocalTime
import dev.ikrar.sulo.core.time.zonedToUnix

/** Later than this after its time, the morning is over: no summary that day. */
private const val GRACE_SEC = 3 * 3600

/** Null when there is nothing to say. */
internal fun morningCounts(input: PlanInput): MorningCounts? {
    val today = input.today
    val due = input.tasks.filter {
        it.dueAt != null && it.missingSince == null && followsTask(input.activeCourseIds, it) && !input.taskState.of(it.eventId).doneManually
    }.mapNotNull { it.dueAt }
    val days = due.filter { it >= input.now }.map { calendarDaysBetween(input.now, it, input.timeZone) }
    val counts = MorningCounts(
        overdue = due.count { it < input.now },
        today = days.count { it == 0 },
        tomorrow = days.count { it == 1 },
        events = input.dates.events.filter { it.isForStudents && (it.start == today || it.lastDay == today) }.map { it.title }.distinct(),
        classes = classesToday(input.dates.classes, today, 0, input.dates.holidays).map { ClassStart(it.name, it.start) },
    )
    val isEmpty = counts.overdue + counts.today + counts.tomorrow + counts.events.size + counts.classes.size == 0
    return counts.takeUnless { isEmpty }
}

private fun endedSources(input: PlanInput): List<Source> {
    val session = input.session
    val isOver = session.state == SessionState.EXPIRED && session.expiredAt != null && input.now >= session.expiredAt
    return (if (isOver) listOf(Source.SIKOLA) else emptyList()) + input.relogin
}

/** Once a day at the chosen time, or when quiet hours end. A day without anything to say is done as well. */
internal fun planMorning(input: PlanInput): Part {
    val morning = input.reminders.morning
    if (!morning.enabled) return Part()
    val now = input.now
    val at = input.afterQuiet(zonedToUnix(input.today, morning.atMin, input.timeZone))
    if (now < at) return Part(wakes = listOf(at))
    val key = "m:${input.today}"
    val next = listOf(input.afterQuiet(nextLocalTime(now, morning.atMin, input.timeZone)))
    if (key in input.sent) return Part(wakes = next)
    if (now - at > GRACE_SEC) return Part(done = listOf(key), wakes = next)
    val counts = morningCounts(input)
    val ended = endedSources(input)
    val notice = Notice(NoticeKind.MORNING, key, morning = counts, relogin = ended).takeIf { counts != null || ended.isNotEmpty() }
    return Part(listOfNotNull(notice), listOf(key), next)
}
