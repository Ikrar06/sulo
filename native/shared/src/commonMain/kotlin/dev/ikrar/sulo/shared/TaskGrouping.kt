package dev.ikrar.sulo.shared

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

public enum class TaskGroup { OVERDUE, TODAY, THIS_WEEK, NEXT_WEEK, LATER, NO_DUE_DATE, DONE }

/** How pressing a deadline is; the screens turn it into a colour, never the only sign. */
public enum class Urgency { LATE, SOON, CALM }

private const val HOUR = 3_600L
private const val DAY = 86_400L

private val DAYS = mapOf(
    DayOfWeek.MONDAY to "Senin",
    DayOfWeek.TUESDAY to "Selasa",
    DayOfWeek.WEDNESDAY to "Rabu",
    DayOfWeek.THURSDAY to "Kamis",
    DayOfWeek.FRIDAY to "Jumat",
    DayOfWeek.SATURDAY to "Sabtu",
    DayOfWeek.SUNDAY to "Minggu",
)
private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")

private val MONTHS_LONG = listOf(
    "Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember",
)

internal fun localDate(at: Long, zone: TimeZone): LocalDate = Instant.fromEpochSeconds(at).toLocalDateTime(zone).date

/**
 * By the phone's own calendar days, not blocks of 24 hours. "This week" is the next seven days, as in 1.2.0: on a
 * Sunday evening, Monday's deadline is what matters most.
 */
public fun groupOf(dueAt: Long?, now: Long, zone: TimeZone): TaskGroup {
    if (dueAt == null) return TaskGroup.NO_DUE_DATE
    if (dueAt < now) return TaskGroup.OVERDUE
    return when (localDate(now, zone).daysUntil(localDate(dueAt, zone))) {
        0 -> TaskGroup.TODAY
        in 1..6 -> TaskGroup.THIS_WEEK
        in 7..13 -> TaskGroup.NEXT_WEEK
        else -> TaskGroup.LATER
    }
}

public fun urgencyOf(group: TaskGroup): Urgency = when (group) {
    TaskGroup.OVERDUE -> Urgency.LATE
    TaskGroup.TODAY -> Urgency.SOON
    else -> Urgency.CALM
}

public fun clockLabel(at: Long, zone: TimeZone): String {
    val t = Instant.fromEpochSeconds(at).toLocalDateTime(zone)
    return "${t.hour.toString().padStart(2, '0')}.${t.minute.toString().padStart(2, '0')}"
}

/** The short words at the end of a row: "2 hari" (late), "17.00", "Besok", "Rabu", "27 Nov". [countdown]: "3 jam lagi" for all that is still to come. */
public fun dueLabel(dueAt: Long?, now: Long, zone: TimeZone, countdown: Boolean = false): String {
    if (dueAt == null) return ""
    if (dueAt < now) return spanLabel(now - dueAt)
    if (countdown) return "${spanLabel(dueAt - now)} lagi"
    val today = localDate(now, zone)
    val due = localDate(dueAt, zone)
    return when (today.daysUntil(due)) {
        0 -> clockLabel(dueAt, zone)
        1 -> "Besok"
        in 2..6 -> DAYS.getValue(due.dayOfWeek)
        else -> "${due.day} ${MONTHS[due.month.ordinal]}"
    }
}

/** The same words for a finished task: a past deadline is a day ("Jumat", "2 Nov"), not how late it would be. */
public fun doneLabel(dueAt: Long?, now: Long, zone: TimeZone): String {
    if (dueAt == null || dueAt >= now) return dueLabel(dueAt, now, zone)
    val due = localDate(dueAt, zone)
    return when (due.daysUntil(localDate(now, zone))) {
        0 -> clockLabel(dueAt, zone)
        1 -> "Kemarin"
        in 2..6 -> DAYS.getValue(due.dayOfWeek)
        else -> "${due.day} ${MONTHS[due.month.ordinal]}"
    }
}

/** 0 is "Senin". */
internal fun weekday(day: Int): String = DAYS.getValue(DAYS.keys.first { it.ordinal == day })

internal fun isToday(at: Long, now: Long, zone: TimeZone): Boolean = localDate(at, zone) == localDate(now, zone)

/** "9 November" */
internal fun dateLabel(at: Long, zone: TimeZone): String = localDate(at, zone).run { "$day ${MONTHS_LONG[month.ordinal]}" }

/** "9 November", and "9 November 2027" when that is not [today]'s year. */
internal fun dateLabel(day: LocalDate, today: LocalDate): String =
    "${day.day} ${monthName(day)}" + if (day.year == today.year) "" else " ${day.year}"

internal fun monthName(day: LocalDate): String = MONTHS_LONG[day.month.ordinal]

internal fun monthShort(day: LocalDate): String = MONTHS[day.month.ordinal]

/** "Minggu, 22 Nov" */
internal fun dayLabel(at: Long, zone: TimeZone): String =
    localDate(at, zone).run { "${DAYS.getValue(dayOfWeek)}, $day ${MONTHS[month.ordinal]}" }

/** "Rabu, 18 November pukul 16.00" */
internal fun fullLabel(at: Long, zone: TimeZone): String =
    "${DAYS.getValue(localDate(at, zone).dayOfWeek)}, ${dateLabel(at, zone)} pukul ${clockLabel(at, zone)}"

/** "Hari ini, 17.40", "Besok, 07.00", "Rabu, 16.00", "27 Nov, 16.00" */
internal fun momentLabel(at: Long, now: Long, zone: TimeZone): String {
    val day = if (isToday(at, now, zone)) "Hari ini" else dueLabel(at, now, zone)
    return "$day, ${clockLabel(at, zone)}"
}

/** Rounded down, but never "0 menit". */
public fun spanLabel(seconds: Long): String = when {
    seconds >= DAY -> "${seconds / DAY} hari"
    seconds >= HOUR -> "${seconds / HOUR} jam"
    else -> "${maxOf(1L, seconds / 60)} menit"
}
