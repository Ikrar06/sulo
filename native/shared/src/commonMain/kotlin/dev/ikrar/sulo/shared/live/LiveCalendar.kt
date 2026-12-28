package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.calendar.Audience
import dev.ikrar.sulo.core.calendar.EventCategory
import dev.ikrar.sulo.core.calendar.StudyLevel
import dev.ikrar.sulo.shared.AcademicCalendar
import dev.ikrar.sulo.shared.AcademicEvent
import dev.ikrar.sulo.shared.AcademicKind
import dev.ikrar.sulo.shared.Holiday
import dev.ikrar.sulo.shared.TeachingWeeks
import kotlinx.datetime.LocalDate
import dev.ikrar.sulo.core.calendar.AcademicCalendar as KeptCalendar
import dev.ikrar.sulo.core.calendar.AcademicEvent as KeptEvent
import dev.ikrar.sulo.core.calendar.TeachingWeeks as KeptWeeks

/** The campus's published dates as the calendar page knows them. What only applicants need stays out. */
internal fun KeptCalendar.forScreen(): AcademicCalendar = AcademicCalendar(
    events = events.filter { it.audience != Audience.APPLICANTS && it.category != EventCategory.ADMISSION }.map(::eventOf),
    holidays = holidays.map { Holiday(it.id, it.name, LocalDate.parse(it.start), LocalDate.parse(it.end), it.isJointLeave) },
    semesters = listOfNotNull(firstSemester, secondSemester).map(::weeksOf),
    lastDay = LocalDate.parse(validUntil),
    checkedOn = LocalDate.parse(verifiedOn),
    official = pageUrl,
)

private fun eventOf(event: KeptEvent): AcademicEvent {
    val start = LocalDate.parse(event.start)
    // Without a published end only its first day is certain.
    return AcademicEvent(event.id, event.title, kindOf(event), start, event.end?.let(LocalDate::parse) ?: start, event.isEstimate)
}

private fun kindOf(event: KeptEvent): AcademicKind = when (event.category) {
    // A date that leaves out S1 is still shown on its day, but nobody is counted down to it.
    EventCategory.CLASSES -> if (event.isForS1) AcademicKind.LECTURES else AcademicKind.OTHER
    EventCategory.UTS, EventCategory.UAS -> if (event.isForS1) AcademicKind.EXAM else AcademicKind.OTHER
    EventCategory.KRS, EventCategory.ADMINISTRATION, EventCategory.GRADES, EventCategory.APPEAL, EventCategory.EVALUATION ->
        if (event.isForS1) AcademicKind.ADMIN else AcademicKind.OTHER
    EventCategory.HOLIDAY -> AcademicKind.BREAK
    EventCategory.GRADUATION -> AcademicKind.GRADUATION
    // Entering the timetable is the study programme's work, not the student's.
    EventCategory.SCHEDULE, EventCategory.KKN, EventCategory.ADMISSION, EventCategory.OTHER -> AcademicKind.OTHER
}

private val KeptEvent.isForS1: Boolean get() = StudyLevel.ALL in levels || StudyLevel.S1 in levels

private fun weeksOf(weeks: KeptWeeks) =
    TeachingWeeks(weeks.weeks.map { LocalDate.parse(it.monday) }, weeks.skipped.map { LocalDate.parse(it.monday) })
