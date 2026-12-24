package dev.ikrar.sulo.shared

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** Between a moment and what the date and time pickers speak: a day and a minute of that day, in the phone's zone. */
public object Deadlines {
    /** 23.59, what most lecturers set. */
    public const val END_OF_DAY: Int = 23 * 60 + 59

    private fun local(at: Long, zone: TimeZone) = Instant.fromEpochSeconds(at).toLocalDateTime(zone)

    public fun dayOf(at: Long): Long = dayOf(at, TimeZone.currentSystemDefault())

    public fun minuteOf(at: Long): Int = minuteOf(at, TimeZone.currentSystemDefault())

    public fun at(day: Long, minute: Int): Long = at(day, minute, TimeZone.currentSystemDefault())

    /** "Minggu, 22 Nov" */
    public fun dayText(at: Long): String = dayLabel(at, TimeZone.currentSystemDefault())

    public fun clockText(at: Long): String = clockLabel(at, TimeZone.currentSystemDefault())

    internal fun dayOf(at: Long, zone: TimeZone): Long = local(at, zone).date.toEpochDays()

    internal fun minuteOf(at: Long, zone: TimeZone): Int = local(at, zone).run { hour * 60 + minute }

    internal fun at(day: Long, minute: Int, zone: TimeZone): Long =
        LocalDate.fromEpochDays(day).atTime(LocalTime(minute / 60, minute % 60)).toInstant(zone).epochSeconds
}
