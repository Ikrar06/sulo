package dev.ikrar.sulo.core.calendar

import dev.ikrar.sulo.core.neosia.minutesOf
import dev.ikrar.sulo.core.neosia.weekday
import dev.ikrar.sulo.core.time.addDays
import dev.ikrar.sulo.core.time.zonedToUnix
import kotlin.time.Instant

internal const val CAMPUS_TIME_ZONE = "Asia/Makassar"

private val DAY_CODES = listOf("SU", "MO", "TU", "WE", "TH", "FR", "SA")

/** The file must carry its own zone, offset written out. Makassar has had no daylight saving since 1932. */
internal val CAMPUS_ZONE_LINES: List<String> = listOf(
    "BEGIN:VTIMEZONE", "TZID:$CAMPUS_TIME_ZONE", "BEGIN:STANDARD", "DTSTART:19700101T000000", "TZOFFSETFROM:+0800", "TZOFFSETTO:+0800",
    "TZNAME:WITA", "END:STANDARD", "END:VTIMEZONE",
)

/** One class that meets every week from [firstDay], at local "07:30". */
internal data class WeeklyClass(val uid: String, val title: String, val room: String?, val firstDay: String, val start: String, val end: String)

/** Until when the class repeats, and the days it skips. */
internal data class Repeats(val until: String, val skipped: List<String>)

/** Up to the day before UAS, without holidays and the UTS week. */
internal fun repeatsOf(weekly: WeeklyClass, weeks: TeachingWeeks, uasStart: String, holidays: List<DayRange>): Repeats {
    val until = addDays(uasStart, -1)
    val uts = weeks.weeks.firstOrNull { it.number == weeks.utsWeek }?.monday
    val skipped = generateSequence(weekly.firstDay) { addDays(it, 7) }.takeWhile { it <= until }
        .filter { day -> holidayOn(holidays, day) != null || uts != null && day in uts..addDays(uts, 6) }
    return Repeats(until, skipped.toList())
}

private fun stamp(day: String, clock: String) = "${day.replace("-", "")}T${clock.replace(":", "")}00"

/** "20261129T155959Z". */
private fun utcStamp(at: Long) = Instant.fromEpochSeconds(at).toString().replace("-", "").replace(":", "")

/** The folded lines of one repeating event, or null when the class ends before it starts. */
internal fun weeklyEventLines(weekly: WeeklyClass, repeats: Repeats, writtenAt: String): List<String>? {
    if (minutesOf(weekly.end) <= minutesOf(weekly.start)) return null
    // A repeat rule must end in UTC when the start names a zone: the last second of that local day.
    val until = utcStamp(zonedToUnix(repeats.until, 23 * 60 + 59, CAMPUS_TIME_ZONE) + 59)
    val zone = "TZID=$CAMPUS_TIME_ZONE"
    return listOfNotNull(
        "BEGIN:VEVENT",
        "UID:${weekly.uid}@sulo",
        "DTSTAMP:$writtenAt",
        "DTSTART;$zone:${stamp(weekly.firstDay, weekly.start)}",
        "DTEND;$zone:${stamp(weekly.firstDay, weekly.end)}",
        "RRULE:FREQ=WEEKLY;BYDAY=${DAY_CODES[weekday(weekly.firstDay)]};UNTIL=$until",
        repeats.skipped.takeIf { it.isNotEmpty() }?.let { days -> "EXDATE;$zone:${days.joinToString(",") { stamp(it, weekly.start) }}" },
        "SUMMARY:${escapeIcsText(weekly.title)}",
        weekly.room?.takeIf { it.isNotEmpty() }?.let { "LOCATION:${escapeIcsText(it)}" },
        "END:VEVENT",
    ).map(::foldIcsLine)
}
