package dev.ikrar.sulo.core.calendar

import dev.ikrar.sulo.core.model.Change
import dev.ikrar.sulo.core.model.ChangeKind

/** The dates with a reminder that moved between two revisions of one study year, unless they are over either way. */
internal fun movedDates(before: AcademicCalendar, after: AcademicCalendar, today: String): List<Change> {
    if (before.year != after.year) return emptyList()
    val old = before.events.associateBy { it.id }
    return after.events.filter { event ->
        val was = old[event.id]
        was != null && noticeKind(event) != null && (was.start != event.start || was.end != event.end) && maxOf(was.lastDay, event.lastDay) >= today
    }.map { Change(ChangeKind.CALENDAR_MOVED, name = it.title, key = it.id, startDay = it.start, endDay = it.end) }
}
