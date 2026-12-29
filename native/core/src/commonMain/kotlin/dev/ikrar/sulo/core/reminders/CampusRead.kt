package dev.ikrar.sulo.core.reminders

import dev.ikrar.sulo.core.calendar.AcademicCalendar
import dev.ikrar.sulo.core.calendar.AcademicEvent
import dev.ikrar.sulo.core.calendar.EventCategory
import dev.ikrar.sulo.core.neosia.ClassTime
import dev.ikrar.sulo.core.neosia.classMeetings
import dev.ikrar.sulo.core.neosia.displayNameOf
import dev.ikrar.sulo.core.neosia.holidayRanges
import dev.ikrar.sulo.core.neosia.isNeosiaOn
import dev.ikrar.sulo.core.neosia.krsWindows
import dev.ikrar.sulo.core.neosia.linkedCourse
import dev.ikrar.sulo.core.neosia.readCourseLinks
import dev.ikrar.sulo.core.neosia.readNeosia
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.prefs.CalendarNotice
import dev.ikrar.sulo.core.prefs.readPrefs
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser

/** Periods in which opening a page of NEOSIA is worth it: grades come in, or the KRS is open. */
internal fun nudgePeriods(events: List<AcademicEvent>, wanted: Set<CalendarNotice>): List<NudgePeriod> = events.filter { it.isForStudents }.mapNotNull { event ->
    val nudge = when (event.category) {
        EventCategory.GRADES, EventCategory.APPEAL -> Nudge.GRADES.takeIf { CalendarNotice.SANGGAH in wanted }
        EventCategory.KRS -> Nudge.KRS.takeIf { CalendarNotice.KRS in wanted }
        else -> null
    }
    nudge?.let { NudgePeriod(event.id, it, event.start, event.lastDay) }
}

/** What the reminders take from the academic calendar, and from NEOSIA while it is connected. Reads no grades. */
public suspend fun readCampusDates(store: KeyValueStore, calendar: AcademicCalendar): CampusDates {
    if (!isNeosiaOn(store)) return CampusDates(events = calendar.events, daysOff = calendar.holidays)
    val wanted = readPrefs(store).calendarNotices
    val data = readNeosia(store)
    val courses = currentUser(store)?.let { readUser(store, it, UserKeys.courses) }.orEmpty()
    val links = readCourseLinks(store)
    return CampusDates(
        events = calendar.events,
        krsWindows = if (CalendarNotice.KRS in wanted) krsWindows(data) else emptyList(),
        nudges = nudgePeriods(calendar.events, wanted),
        classes = classMeetings(data).map { meeting ->
            val course = linkedCourse(meeting.code, meeting.name, meeting.className, courses, links)
            ClassTime(displayNameOf(meeting, course), meeting.weekday, meeting.start, meeting.end)
        },
        holidays = holidayRanges(calendar),
        daysOff = calendar.holidays,
    )
}
