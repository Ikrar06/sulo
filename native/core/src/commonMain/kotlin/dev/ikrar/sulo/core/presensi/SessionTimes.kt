package dev.ikrar.sulo.core.presensi

import dev.ikrar.sulo.core.text.isSpace
import dev.ikrar.sulo.core.text.trimSpace
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

private val MONTHS: Map<String, Int> = listOf(
    "jan januari january", "feb februari february", "mar maret march", "apr april", "may mei", "jun juni june", "jul juli july",
    "aug agu agt agustus august", "sep sept september", "oct okt oktober october", "nov november", "dec des desember december",
).flatMapIndexed { index, names -> names.split(' ').map { it to index + 1 } }.toMap()

private val NUMBERS_DATE = Regex("([0-9]{1,2})[./-]([0-9]{1,2})[./-]([0-9]{2,4})")
private val NAMED_DATE = Regex("([0-9]{1,2}) +([A-Za-z]+)[.]? +([0-9]{2,4})")
private const val HALF = "[0-9]{1,2}(?:[:.][0-9]{2})? *(?:[aApP][mM])?"
private val RANGE_AT_END = Regex(" ($HALF *[-–] *$HALF) *$")
private val FIRST_TIME = Regex("([0-9]{1,2})(?:[:.]([0-9]{2}))? *([aApP][mM])?")
private val CLOCK = Regex(" *([0-9]{1,2})(?:[:.]([0-9]{2}))? *([aApP][mM]|[aApP][.][mM][.])? *")
private val BETWEEN = Regex(" *[-–—] *| +(?:to|s[.]?d[.]?|sampai) +", RegexOption.IGNORE_CASE)

private fun plain(text: String): String = text.map { if (isSpace(it)) ' ' else it }.joinToString("")

/** "Wed 8.10.25", "8 Oct 2025" and "Rab, 8 Okt 2025" as "2025-10-08"; null when no date is found. */
internal fun dateKeyOf(text: String): String? {
    val numbers = NUMBERS_DATE.find(plain(text))
    if (numbers != null) {
        val (day, month, year) = numbers.destructured
        return dateKey(day.toInt(), month.toInt(), year)
    }
    val (day, month, year) = (NAMED_DATE.find(plain(text)) ?: return null).destructured
    return dateKey(day.toInt(), MONTHS[month.lowercase()] ?: return null, year)
}

/** A day or month past its end runs on into the next one, as 1.2.0 counts it. */
private fun dateKey(day: Int, month: Int, year: String): String {
    val start = LocalDate(if (year.length == 2) 2000 + year.toInt() else year.toInt(), 1, 1)
    return start.plus(month - 1, DateTimeUnit.MONTH).plus(day - 1, DateTimeUnit.DAY).toString()
}

/** Minutes after midnight of the first time in "7:30AM - 10AM" or "07.30 - 10.00". */
internal fun startMinuteOf(text: String): Int? {
    val (hours, minutes, half) = (FIRST_TIME.find(plain(text)) ?: return null).destructured
    val minute = minutes.ifEmpty { "0" }.toInt()
    val hour = hours.toInt().let { if (half.lowercase() == "pm" && it < 12) it + 12 else if (half.lowercase() == "am" && it == 12) 0 else it }
    return if (hour < 24 && minute < 60) hour * 60 + minute else null
}

internal class DateAndTime(val date: String, val time: String)

/** SIKOLA writes them on two lines, or on one line: "Thu 20 Aug 2026 7:50AM - 10:20AM". */
internal fun splitDateTime(cell: String): DateAndTime {
    val rows = cell.split('\n')
    val first = rows[0]
    val second = rows.getOrElse(1) { "" }
    if (second.isNotEmpty()) return DateAndTime(first.trimSpace(), second.trimSpace())
    val range = RANGE_AT_END.find(plain(first)) ?: return DateAndTime(first.trimSpace(), "")
    return DateAndTime(first.substring(0, range.range.first).trimSpace(), range.groupValues[1].trimSpace())
}

/** Minutes after midnight. */
public data class TimeRange(val start: Int, val end: Int)

private class Clock(val hour: Int, val minute: Int, /** "am", "pm" or empty. */ val half: String) {
    fun minutes(half: String): Int? {
        val isRight = minute <= 59 && if (half.isEmpty()) hour <= 23 else hour in 1..12
        if (!isRight) return null
        return minute + 60 * if (half == "pm") hour % 12 + 12 else if (half == "am") hour % 12 else hour
    }
}

private fun readClock(text: String): Clock? = CLOCK.matchEntire(text)?.destructured?.let { (hour, minute, half) ->
    Clock(hour.toInt(), minute.ifEmpty { "0" }.toInt(), half.lowercase().replace(".", ""))
}

/** Both ends of "10:20AM - 12PM", "07.30 - 10.00" or "10:20 - 12PM"; null when it is not a range. */
public fun parseTimeRange(text: String): TimeRange? {
    val parts = plain(text).split(BETWEEN)
    if (parts.size != 2) return null
    val from = readClock(parts[0]) ?: return null
    val to = readClock(parts[1]) ?: return null
    val end = to.minutes(to.half) ?: return null
    // A start without AM or PM takes the end's, unless that would put it after the end ("10:20 - 12PM").
    var start = from.minutes(from.half.ifEmpty { to.half }) ?: return null
    if (from.half.isEmpty() && to.half.isNotEmpty() && start > end) start = from.minutes(if (to.half == "pm") "am" else "pm") ?: return null
    return if (end > start) TimeRange(start, end) else null
}
