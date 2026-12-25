package dev.ikrar.sulo.core.calendar

import dev.ikrar.sulo.core.time.addDays

public enum class Semester(internal val key: String) { FIRST("awal"), SECOND("akhir") }

public enum class WeekKind {
    /** The campus has not published the weeks of the second semester. */
    UNAVAILABLE,

    /** Classes start on [WeekNow.startsOn]. */
    BEFORE,
    NUMBERED,

    /** A week that does not count, for [WeekNow.reason]. */
    SKIPPED,
    AFTER,
}

/** "Pekan 8 dari 16", or why there is no number. The fields that do not belong to [kind] are empty. */
public data class WeekNow(
    val kind: WeekKind,
    val semester: Semester? = null,
    val number: Int? = null,
    val total: Int? = null,
    val isUts: Boolean = false,
    val isUas: Boolean = false,
    val startsOn: String? = null,
    val reason: String? = null,
)

internal fun weekOf(weeks: TeachingWeeks?, today: String): WeekNow {
    if (weeks == null) return WeekNow(WeekKind.UNAVAILABLE)
    val first = weeks.weeks.first().monday
    if (today < first) return WeekNow(WeekKind.BEFORE, startsOn = first)
    fun holdsToday(monday: String) = today in monday..addDays(monday, 6)
    weeks.weeks.firstOrNull { holdsToday(it.monday) }?.let {
        return WeekNow(WeekKind.NUMBERED, null, it.number, weeks.weeks.size, isUts = it.number == weeks.utsWeek, isUas = it.number == weeks.uasWeek)
    }
    weeks.skipped.firstOrNull { holdsToday(it.monday) }?.let { return WeekNow(WeekKind.SKIPPED, reason = it.reason) }
    return WeekNow(WeekKind.AFTER)
}

/** The semester that runs today, else the next one to start. */
public fun weekNow(calendar: AcademicCalendar, today: String): WeekNow {
    val first = weekOf(calendar.firstSemester, today)
    if (first.kind != WeekKind.AFTER && first.kind != WeekKind.UNAVAILABLE) return first.copy(semester = Semester.FIRST)
    val second = weekOf(calendar.secondSemester, today)
    if (second.kind != WeekKind.AFTER && !calendar.isOutOfDate(today)) return second.copy(semester = Semester.SECOND)
    return WeekNow(WeekKind.AFTER)
}
