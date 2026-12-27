package dev.ikrar.sulo.core.calendar

import dev.ikrar.sulo.core.time.addDays
import dev.ikrar.sulo.core.time.daysBetween

/** The part of an entry inside one week. [column] 0 is Monday. */
public data class WeekPart(
    val entry: CalendarEntry,
    val column: Int,
    val span: Int,
    /** It goes on in the week before or after, so that end is not rounded. */
    val continuesBefore: Boolean,
    val continuesAfter: Boolean,
)

public data class WeekBar(val part: WeekPart, val lane: Int)

public data class WeekLayout(
    val bars: List<WeekBar>,
    /** How many entries of each day found no lane: "+2 lagi". */
    val hidden: List<Int>,
    /** Long periods that tint their days. */
    val periods: List<WeekPart>,
) {
    /** The first period wins where two overlap. */
    public fun periodAt(column: Int): WeekPart? = periods.firstOrNull { column in it.column until it.column + it.span }
}

/** One week of the month grid. The first to start gets the first lane, and of those the longest. */
public fun layoutWeek(entries: List<CalendarEntry>, monday: String, maxLanes: Int = 3): WeekLayout {
    val (periods, others) = entries.mapNotNull { partIn(it, monday) }.partition { it.entry.isPeriod }
    val parts = others.sortedWith(compareBy({ it.column }, { -daysBetween(it.entry.start, it.entry.end) }, { it.entry.id }))
    // The last column each lane is taken to.
    val laneEnds = mutableListOf<Int>()
    val hidden = MutableList(7) { 0 }
    val bars = parts.mapNotNull { part ->
        val last = part.column + part.span - 1
        val free = laneEnds.indexOfFirst { it < part.column }
        when {
            free >= 0 -> WeekBar(part, free).also { laneEnds[free] = last }
            laneEnds.size < maxLanes -> WeekBar(part, laneEnds.size).also { laneEnds += last }
            else -> null.also { for (column in part.column..last) hidden[column] += 1 }
        }
    }
    return WeekLayout(bars, hidden, periods.sortedWith(compareBy({ it.column }, { it.entry.id })))
}

private fun partIn(entry: CalendarEntry, monday: String): WeekPart? {
    val sunday = addDays(monday, 6)
    if (entry.end < monday || entry.start > sunday) return null
    val from = maxOf(entry.start, monday)
    val to = minOf(entry.end, sunday)
    return WeekPart(
        entry,
        column = daysBetween(monday, from),
        span = daysBetween(from, to) + 1,
        continuesBefore = entry.start < monday,
        continuesAfter = entry.end > sunday,
    )
}
