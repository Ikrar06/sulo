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
private const val DAY = 86_400L

// The defaults of 1.2.0 (reminders/settings.ts); the settings page will hand in the student's own.
private val STAGES = listOf(3 * DAY, DAY, 3 * HOUR)
private const val QUIET_FROM = 22
private const val QUIET_UNTIL = 6
private const val MORNING = 7

private fun atHour(day: Long, plusDays: Int, hour: Int, zone: TimeZone): Long =
    Instant.fromEpochSeconds(day).toLocalDateTime(zone).date.plus(plusDays, DateTimeUnit.DAY)
        .atTime(LocalTime(hour, 0)).toInstant(zone).epochSeconds

/** A reminder that falls in the night comes when the night is over. */
private fun afterQuiet(at: Long, zone: TimeZone): Long {
    val hour = Instant.fromEpochSeconds(at).toLocalDateTime(zone).hour
    return when {
        hour >= QUIET_FROM -> atHour(at, 1, QUIET_UNTIL, zone)
        hour < QUIET_UNTIL -> atHour(at, 0, QUIET_UNTIL, zone)
        else -> at
    }
}

/**
 * The next reminder for a task, by the rules of 1.2.0: a snooze holds back every stage up to its time, and only the
 * last stage may come at night (deadlines at 23.59 are common). Null when none is left.
 */
internal fun nextReminder(due: Long, snoozedUntil: Long?, now: Long, zone: TimeZone): Reminder? {
    val snooze = snoozedUntil?.takeIf { it < due }
    val stages = STAGES.filter { snooze == null || due - it > snooze }.map {
        val at = due - it
        Reminder(if (it == STAGES.last()) at else afterQuiet(at, zone), it)
    }
    val snoozed = snooze?.let { Reminder(afterQuiet(it, zone), null) }
    return (stages + listOfNotNull(snoozed)).filter { it.at in (now + 1)..<due }.minByOrNull { it.at }
}

/** Only times before the deadline: a later one would never be reminded, and saying otherwise would be a lie. */
internal fun snoozeOptions(due: Long, now: Long, zone: TimeZone): List<SnoozeOption> {
    val morning = atHour(now, 1, MORNING, zone)
    return listOf(
        SnoozeOption("1 jam lagi, ${clockLabel(now + HOUR, zone)}", now + HOUR),
        SnoozeOption("3 jam lagi, ${clockLabel(now + 3 * HOUR, zone)}", now + 3 * HOUR),
        SnoozeOption("Besok pagi, ${clockLabel(morning, zone)}", morning),
    ).filter { afterQuiet(it.until, zone) < due }
}
