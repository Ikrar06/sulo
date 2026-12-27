package dev.ikrar.sulo.core.neosia

import dev.ikrar.sulo.core.calendar.AcademicCalendar
import dev.ikrar.sulo.core.calendar.CAMPUS_ZONE_LINES
import dev.ikrar.sulo.core.calendar.DayRange
import dev.ikrar.sulo.core.calendar.EventCategory
import dev.ikrar.sulo.core.calendar.Semester
import dev.ikrar.sulo.core.calendar.TeachingWeeks
import dev.ikrar.sulo.core.calendar.WeeklyClass
import dev.ikrar.sulo.core.calendar.foldIcsLine
import dev.ikrar.sulo.core.calendar.holidayOn
import dev.ikrar.sulo.core.calendar.repeatsOf
import dev.ikrar.sulo.core.calendar.weeklyEventLines
import dev.ikrar.sulo.core.time.addDays

/** Days without class: national holidays, joint leave and the calendar's own holidays. */
public fun holidayRanges(calendar: AcademicCalendar): List<DayRange> =
    calendar.holidays.map { DayRange(it.start, it.end, it.name) } +
        calendar.events.filter { it.category == EventCategory.HOLIDAY && !it.isEstimate }.map { DayRange(it.start, it.lastDay, it.title) }

private const val NEXT_CLASS_DAYS = 21

public data class NextClass(val meeting: LinkedMeeting, val day: String)

/** The nearest class that has not started, holidays skipped; null when there is none within three weeks. */
public fun nextClass(meetings: List<LinkedMeeting>, today: String, minuteOfDay: Int, holidays: List<DayRange>): NextClass? =
    (0..NEXT_CLASS_DAYS).firstNotNullOfOrNull { ahead ->
        val day = addDays(today, ahead)
        if (holidayOn(holidays, day) != null) return@firstNotNullOfOrNull null
        meetings.filter { it.meeting.weekday == weekday(day) && (ahead > 0 || minutesOf(it.meeting.start) > minuteOfDay) }
            .minByOrNull { it.meeting.start }?.let { NextClass(it, day) }
    }

/** A class counts as running a little before it starts: the attendance code is often shown as people sit down. */
private const val EARLY_MINUTES = 10

/** The class of this minute; of two at once, the one that started last. */
public fun classNow(meetings: List<LinkedMeeting>, today: String, minuteOfDay: Int, holidays: List<DayRange>): LinkedMeeting? {
    if (holidayOn(holidays, today) != null) return null
    val day = weekday(today)
    return meetings.filter { it.meeting.weekday == day && minuteOfDay in minutesOf(it.meeting.start) - EARLY_MINUTES until minutesOf(it.meeting.end) }
        .maxByOrNull { it.meeting.start }
}

/** A meeting on one day; [holiday] names the holiday it falls on. */
public data class MeetingOnDay(val meeting: LinkedMeeting, val day: String, val holiday: String?)

/** Every meeting from [from] to [to], both included. */
public fun meetingsBetween(meetings: List<LinkedMeeting>, from: String, to: String, holidays: List<DayRange>): List<MeetingOnDay> =
    generateSequence(from) { addDays(it, 1) }.takeWhile { it <= to }.flatMap { day ->
        meetings.filter { it.meeting.weekday == weekday(day) }.map { MeetingOnDay(it, day, holidayOn(holidays, day)) }
    }.toList()

private class TeachingPeriod(val semester: Semester, val weeks: TeachingWeeks, val uasStart: String?) {
    val start = weeks.weeks.first().monday
    val end = addDays(weeks.weeks.last().monday, 6)
}

/** The semester whose weeks hold today, else the next one. */
private fun periodOf(calendar: AcademicCalendar, today: String): TeachingPeriod? {
    val periods = listOf(Semester.FIRST to calendar.firstSemester, Semester.SECOND to calendar.secondSemester).mapNotNull { (semester, weeks) ->
        val uas = calendar.events.firstOrNull { it.category == EventCategory.UAS && it.semester == semester.key }
        weeks?.let { TeachingPeriod(semester, it, uas?.start) }
    }.sortedBy { it.start }
    return periods.firstOrNull { today in it.start..it.end } ?: periods.firstOrNull { it.start > today }
}

private fun uidPart(text: String?): String =
    (text ?: "x").lowercase().map { if (it in 'a'..'z' || it in '0'..'9') it else '-' }.joinToString("").split('-').filter { it.isNotEmpty() }.joinToString("-").ifEmpty { "x" }

/**
 * The schedule as a calendar file for the student's own device: one repeating event for each meeting, from the first
 * week to the day before UAS, without holidays and the UTS week. Null while the campus has no weeks for the semester.
 * [writtenAt] is "20270701T000000Z".
 */
public fun scheduleFile(data: NeosiaData, calendar: AcademicCalendar, today: String, writtenAt: String): String? {
    val period = periodOf(calendar, today) ?: return null
    val uasStart = period.uasStart ?: return null
    val holidays = holidayRanges(calendar)
    val semester = data[NeosiaEndpoint.KRS].child("kartu_rencana_studi").child("prodi_semester").child("semester")
        ?: data[NeosiaEndpoint.ACTIVE_SEMESTER].child("activeProdiSemester").child("semester")
    val year = uidPart(semester.words("tahun_ajaran") ?: calendar.year)
    val term = uidPart(semester.words("jenis") ?: period.semester.key)
    val events = classMeetings(data).flatMapIndexed { index, meeting ->
        val weekly = WeeklyClass(
            uid = "jadwal-${uidPart(meeting.code ?: meeting.name)}-${uidPart(meeting.className)}-$year-$term-$index",
            title = listOfNotNull(meeting.name, meeting.className).joinToString(" "),
            room = meeting.room,
            firstDay = addDays(period.start, (meeting.weekday - weekday(period.start)).mod(7)),
            start = meeting.start,
            end = meeting.end,
        )
        weeklyEventLines(weekly, repeatsOf(weekly, period.weeks, uasStart, holidays), writtenAt).orEmpty()
    }
    if (events.isEmpty()) return null
    val head = listOf(
        "BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//Sulo//Kalender Akademik Unhas (tidak resmi)//ID", "CALSCALE:GREGORIAN", "METHOD:PUBLISH",
        "X-WR-CALNAME:Jadwal kuliah (Sulo)",
    )
    return ((head + CAMPUS_ZONE_LINES).map(::foldIcsLine) + events + "END:VCALENDAR").joinToString("\r\n", postfix = "\r\n")
}
