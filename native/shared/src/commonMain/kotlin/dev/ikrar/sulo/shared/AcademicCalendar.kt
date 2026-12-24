package dev.ikrar.sulo.shared

import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/** What a campus date is about. Dates only applicants need never get this far. */
public enum class AcademicKind {
    LECTURES,
    EXAM,
    /** KRS, fees, grades and everything with a last day. */
    ADMIN,
    BREAK,
    GRADUATION,
    OTHER,
    ;

    /** Worth a line before it comes, as in 1.2.0's countdown. */
    internal val important: Boolean get() = this <= BREAK
}

/** Whole days on the campus's calendar, never moments: the last day counts too. */
public data class AcademicEvent(
    val id: String,
    val title: String,
    val kind: AcademicKind,
    val start: LocalDate,
    val end: LocalDate = start,
    /** The source only names the months, so it stays out of the month grid. */
    val estimate: Boolean = false,
)

public data class Holiday(
    val id: String,
    val name: String,
    val start: LocalDate,
    val end: LocalDate = start,
    /** "Cuti bersama" instead of a national holiday. */
    val jointLeave: Boolean = false,
)

/** The Mondays of the numbered weeks. A holiday can move the count, so it is read, never worked out. */
public data class TeachingWeeks(val mondays: List<LocalDate>, val skipped: List<LocalDate> = emptyList())

/** One academic year from Sulo's public data. */
public data class AcademicCalendar(
    val events: List<AcademicEvent>,
    val holidays: List<Holiday>,
    /** One entry per semester that has a list. */
    val semesters: List<TeachingWeeks>,
    val lastDay: LocalDate,
    val checkedOn: LocalDate,
    val official: String,
)

internal sealed interface WeekInfo {
    data class Numbered(val number: Int) : WeekInfo
    data class Before(val first: LocalDate) : WeekInfo
    data object Skipped : WeekInfo
    data object Outside : WeekInfo
}

private fun LocalDate.inWeekOf(monday: LocalDate) = monday.daysUntil(this) in 0..6

internal fun AcademicCalendar.weekOf(day: LocalDate): WeekInfo {
    semesters.forEach { weeks ->
        val number = weeks.mondays.indexOfFirst { day.inWeekOf(it) } + 1
        if (number > 0) return WeekInfo.Numbered(number)
        if (weeks.skipped.any { day.inWeekOf(it) }) return WeekInfo.Skipped
    }
    val next = semesters.mapNotNull { it.mondays.firstOrNull() }.filter { it > day }.minOrNull()
    return if (next == null) WeekInfo.Outside else WeekInfo.Before(next)
}

/** The nearest date that still matters and has not begun. What has begun stands under its own days. */
internal fun AcademicCalendar.nextImportant(today: LocalDate): AcademicEvent? = events
    .filter { it.kind.important && !it.estimate && it.start > today }
    .minWithOrNull(compareBy({ it.start }, { it.end }, { it.id }))

/** The public calendars a phone can subscribe to; the calendar app reads them, never Sulo. */
public enum class AcademicFeed(private val file: String) {
    LECTURES("sulo-inti-s1.ics"),
    GRADUATION("sulo-wisuda.ics"),
    HOLIDAYS("sulo-libur-nasional.ics"),
    ;

    public val address: String get() = "$BASE$file"

    /** What calendar apps take as "subscribe" instead of "add once". */
    public val webcal: String get() = address.replaceFirst("https://", "webcal://")

    /** Google's own page, which asks before it adds anything. */
    public val google: String get() = "https://calendar.google.com/calendar/r?cid=${encode(webcal)}"

    private companion object {
        const val BASE = "https://ikrar06.github.io/sulo-data/calendar/"
    }
}
