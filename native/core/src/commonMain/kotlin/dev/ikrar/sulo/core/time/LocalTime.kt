package dev.ikrar.sulo.core.time

import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

private const val MINUTES_PER_DAY = 1440
private const val SECONDS_PER_DAY = 86_400L

/** A local calendar date (YYYY-MM-DD) and the minutes since local midnight, 0..1439. */
public data class LocalParts(val dateKey: String, val minuteOfDay: Int)

public fun localParts(at: Long, timeZone: String): LocalParts {
    val local = Instant.fromEpochSeconds(at).toLocalDateTime(TimeZoneContext.System.get(timeZone))
    return LocalParts(local.date.toString(), local.hour * 60 + local.minute)
}

public fun localDateKey(at: Long, timeZone: String): String = localParts(at, timeZone).dateKey

/** A day past the end of its month rolls over, as JavaScript dates do ("2026-02-31" is 3 March). */
internal fun parseDateKey(dateKey: String): LocalDate {
    val (year, month, day) = dateKey.split('-').map(String::toInt)
    return LocalDate(year, month, 1).plus(day - 1, DateTimeUnit.DAY)
}

public fun addDays(dateKey: String, days: Int): String = parseDateKey(dateKey).plus(days, DateTimeUnit.DAY).toString()

/** Whole days from one date to another, negative when [to] is earlier. */
internal fun daysBetween(from: String, to: String): Int = (parseDateKey(to).toEpochDays() - parseDateKey(from).toEpochDays()).toInt()

/** Whole local calendar days from [now] to [at], negative in the past. */
public fun calendarDaysBetween(now: Long, at: Long, timeZone: String): Int =
    (epochDay(at, timeZone) - epochDay(now, timeZone)).toInt()

private fun epochDay(at: Long, timeZone: String): Long = parseDateKey(localDateKey(at, timeZone)).toEpochDays()

/** Local wall time minus UTC, in seconds, at the instant [at]. */
private fun offsetAt(at: Long, timeZone: String): Long {
    val local = Instant.fromEpochSeconds(at).toLocalDateTime(TimeZoneContext.System.get(timeZone))
    return local.date.toEpochDays() * SECONDS_PER_DAY + local.time.toSecondOfDay() - at
}

/**
 * The instant when the local clock shows [dateKey] at [minuteOfDay]. Written out instead of kotlinx-datetime's own
 * conversion, because the answer inside a daylight-saving jump must be the one TypeScript gives.
 */
public fun zonedToUnix(dateKey: String, minuteOfDay: Int, timeZone: String): Long {
    val wall = parseDateKey(dateKey).toEpochDays() * SECONDS_PER_DAY + minuteOfDay * 60L
    // Two passes settle the offset, also around daylight-saving changes.
    val first = wall - offsetAt(wall, timeZone)
    return wall - offsetAt(first, timeZone)
}

/** The first instant strictly after [after] when the local clock shows [minuteOfDay]. */
public fun nextLocalTime(after: Long, minuteOfDay: Int, timeZone: String): Long {
    val today = localParts(after, timeZone).dateKey
    val candidate = zonedToUnix(today, minuteOfDay, timeZone)
    return if (candidate > after) candidate else zonedToUnix(addDays(today, 1), minuteOfDay, timeZone)
}

/** Minutes since local midnight. A window may cross midnight; equal ends mean no window at all. */
public data class DayWindow(val startMin: Int, val endMin: Int) {
    public fun contains(minuteOfDay: Int): Boolean = when {
        startMin == endMin -> false
        startMin < endMin -> minuteOfDay in startMin until endMin
        else -> minuteOfDay >= startMin || minuteOfDay < endMin
    }
}

public fun inWindow(at: Long, window: DayWindow, timeZone: String): Boolean =
    window.contains(localParts(at, timeZone).minuteOfDay)

/** When the window containing [at] ends; [at] itself when it is outside the window. */
public fun windowEnd(at: Long, window: DayWindow, timeZone: String): Long =
    if (inWindow(at, window, timeZone)) nextLocalTime(at, window.endMin, timeZone) else at

/** A wall clock without a date or zone, for class times stored as minutes after midnight. */
public data class WallClock(val hour: Int, val minute: Int)

public fun wallClock(minuteOfDay: Int): WallClock {
    val minute = minuteOfDay.mod(MINUTES_PER_DAY)
    return WallClock(minute / 60, minute % 60)
}
