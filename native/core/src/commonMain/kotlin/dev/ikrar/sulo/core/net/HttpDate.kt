package dev.ikrar.sulo.core.net

import kotlin.time.Instant

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
private val SHAPE = Regex("[A-Z][a-z]{2}, ([0-9]{2}) ([A-Z][a-z]{2}) ([0-9]{4}) ([0-9]{2}:[0-9]{2}:[0-9]{2}) GMT")

/** The time in a "Date" header, "Sun, 27 Dec 2026 12:43:00 GMT", in seconds; null for anything else. */
internal fun httpDate(text: String): Long? {
    val (day, name, year, time) = SHAPE.matchEntire(text)?.destructured ?: return null
    val month = (MONTHS.indexOf(name) + 1).takeIf { it > 0 }?.toString()?.padStart(2, '0') ?: return null
    return Instant.parseOrNull("$year-$month-${day}T${time}Z")?.epochSeconds
}
