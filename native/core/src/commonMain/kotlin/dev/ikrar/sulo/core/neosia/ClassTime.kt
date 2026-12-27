package dev.ikrar.sulo.core.neosia

import dev.ikrar.sulo.core.calendar.DayRange
import dev.ikrar.sulo.core.calendar.holidayOn
import dev.ikrar.sulo.core.time.parseDateKey

/** When one class meets every week. */
public data class ClassTime(
    /** As Sulo shows the course. */
    val name: String,
    /** 0 is Sunday, 6 is Saturday. */
    val weekday: Int,
    /** Local, "07:30". */
    val start: String,
    val end: String,
)

internal fun weekday(day: String): Int = (parseDateKey(day).toEpochDays() + 4).mod(7)

internal fun minutesOf(clock: String): Int = clock.substring(0, 2).toInt() * 60 + clock.substring(3, 5).toInt()

/** Classes of [today] that are not over yet, none on a holiday. */
public fun classesToday(classes: List<ClassTime>, today: String, minuteOfDay: Int, holidays: List<DayRange>): List<ClassTime> {
    if (holidayOn(holidays, today) != null) return emptyList()
    val day = weekday(today)
    return classes.filter { it.weekday == day && minutesOf(it.end) > minuteOfDay }.sortedBy { it.start }
}
