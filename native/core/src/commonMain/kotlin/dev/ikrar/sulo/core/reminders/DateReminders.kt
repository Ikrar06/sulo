package dev.ikrar.sulo.core.reminders

import dev.ikrar.sulo.core.calendar.EventStage
import dev.ikrar.sulo.core.calendar.eventReminders
import dev.ikrar.sulo.core.calendar.holidayReminders
import dev.ikrar.sulo.core.prefs.CalendarNotice
import dev.ikrar.sulo.core.time.addDays

/** At the morning time of its own day. A day that has passed is done without a word: "besok" would be wrong. */
private fun onItsDay(input: PlanInput, notice: Notice, day: String): Part {
    val at = input.morningOf(day)
    val now = input.now
    return when {
        day < input.today -> Part(done = listOf(notice.key))
        day > input.today || at > now -> Part(wakes = listOf(at))
        input.isQuiet(now) -> Part(wakes = listOf(input.afterQuiet(now)))
        else -> Part(listOf(notice), listOf(notice.key))
    }
}

internal fun planCalendar(input: PlanInput): Part =
    (eventReminders(input.dates.events, input.prefs.calendarNotices) + holidayReminders(input.dates.daysOff, input.prefs.calendarNotices, input.today)).filter { it.key !in input.sent }.map { reminder ->
        // NEOSIA's own closing reminder is about the student's own window.
        val isToldByKrs = input.dates.krsWindows.isNotEmpty() && reminder.kind == CalendarNotice.KRS && reminder.stage == EventStage.LAST_DAY_TOMORROW
        val notice = Notice(NoticeKind.CALENDAR, reminder.key, event = reminder.event, stage = reminder.stage)
        if (isToldByKrs) Part(done = listOf(reminder.key)) else onItsDay(input, notice, reminder.day)
    }.together()

private val KRS_STAGES = listOf(EventStage.THREE_DAYS_BEFORE to 3, EventStage.DAY_BEFORE to 1)

/** Three days and one day before a KRS window's last day. */
internal fun planKrs(input: PlanInput): Part = input.dates.krsWindows.flatMap { window ->
    KRS_STAGES.map { (stage, days) ->
        val key = "krs:${window.start}:${window.end}:${stage.key}"
        val day = addDays(window.end, -days)
        when {
            key in input.sent -> Part()
            // A window shorter than that has no such reminder.
            day < addDays(window.start, -1) -> Part(done = listOf(key))
            else -> onItsDay(input, Notice(NoticeKind.KRS, key, stage = stage, krs = window), day)
        }
    }
}.together()

internal fun nudgeKey(period: NudgePeriod): String = "nudge:${period.nudge.key}:${period.id}"

/** Once per period: in the morning of its first day, or on the first later day Sulo runs. */
internal fun planNudges(input: PlanInput): Part = input.dates.nudges.map { period ->
    val key = nudgeKey(period)
    val at = if (period.start > input.today) input.morningOf(period.start) else input.afterQuiet(maxOf(input.morningTime(input.today), input.now))
    when {
        key in input.sent -> Part()
        period.end < input.today -> Part(done = listOf(key))
        at > input.now -> Part(wakes = listOf(at))
        else -> Part(listOf(Notice(NoticeKind.NUDGE, key, nudge = period.nudge)), listOf(key))
    }
}.together()
