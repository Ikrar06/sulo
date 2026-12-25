package dev.ikrar.sulo.shared

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

public data class SnoozeOption(val label: String, val until: Long)

internal data class Reminder(val at: Long, /** Null: a snooze. */ val beforeDue: Long?)

private const val HOUR = 3_600L

private fun atMinute(day: Long, plusDays: Int, minute: Int, zone: TimeZone): Long =
    Instant.fromEpochSeconds(day).toLocalDateTime(zone).date.plus(plusDays, DateTimeUnit.DAY)
        .atTime(LocalTime(minute / 60, minute % 60)).toInstant(zone).epochSeconds

/** A reminder that falls in the quiet hours comes when they are over. They may also lie within one day. */
private fun afterQuiet(at: Long, zone: TimeZone, by: ReminderSettings): Long {
    if (!by.quiet) return at
    val minute = Deadlines.minuteOf(at, zone)
    val overnight = by.quietFrom > by.quietUntil
    return when {
        overnight && minute >= by.quietFrom -> atMinute(at, 1, by.quietUntil, zone)
        overnight && minute < by.quietUntil -> atMinute(at, 0, by.quietUntil, zone)
        !overnight && minute in by.quietFrom until by.quietUntil -> atMinute(at, 0, by.quietUntil, zone)
        else -> at
    }
}

/**
 * The next reminder for a task, by the rules of 1.2.0: a snooze holds back every stage up to its time, and only the
 * last stage may come in the quiet hours. Null when none is left.
 */
internal fun nextReminder(due: Long, snoozedUntil: Long?, now: Long, zone: TimeZone, by: ReminderSettings = ReminderSettings()): Reminder? {
    if (!by.on) return null
    val lengths = by.stages.map { it.seconds }.sortedDescending()
    val snooze = snoozedUntil?.takeIf { it < due }
    val stages = lengths.filter { snooze == null || due - it > snooze }.map {
        val at = due - it
        Reminder(if (it == lengths.last() && by.lastAtNight) at else afterQuiet(at, zone, by), it)
    }
    val snoozed = snooze?.let { Reminder(afterQuiet(it, zone, by), null) }
    return (stages + listOfNotNull(snoozed)).filter { it.at in (now + 1)..<due }.minByOrNull { it.at }
}

/** Only times before the deadline: a later one would never be reminded, and saying otherwise would be a lie. */
internal fun snoozeOptions(due: Long, now: Long, zone: TimeZone, by: ReminderSettings = ReminderSettings()): List<SnoozeOption> {
    if (!by.on) return emptyList()
    val morning = atMinute(now, 1, by.morning, zone)
    return listOf(
        SnoozeOption("1 jam lagi, ${clockLabel(now + HOUR, zone)}", now + HOUR),
        SnoozeOption("3 jam lagi, ${clockLabel(now + 3 * HOUR, zone)}", now + 3 * HOUR),
        SnoozeOption("Besok pagi, ${clockLabel(morning, zone)}", morning),
    ).filter { afterQuiet(it.until, zone, by) < due }
}
