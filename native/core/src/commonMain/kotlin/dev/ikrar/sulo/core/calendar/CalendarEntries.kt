package dev.ikrar.sulo.core.calendar

import dev.ikrar.sulo.core.neosia.weekday
import dev.ikrar.sulo.core.prefs.CalendarGroup
import dev.ikrar.sulo.core.time.addDays

/** Every category belongs to one group, and so has one colour. */
public val EventCategory.group: CalendarGroup get() = when (this) {
    EventCategory.UTS, EventCategory.UAS -> CalendarGroup.UJIAN
    EventCategory.KRS, EventCategory.ADMINISTRATION, EventCategory.SCHEDULE, EventCategory.GRADES, EventCategory.APPEAL,
    EventCategory.EVALUATION -> CalendarGroup.ADMINISTRASI
    EventCategory.HOLIDAY -> CalendarGroup.LIBUR
    EventCategory.GRADUATION -> CalendarGroup.WISUDA
    EventCategory.CLASSES, EventCategory.KKN, EventCategory.OTHER -> CalendarGroup.AKADEMIK
    EventCategory.ADMISSION -> CalendarGroup.PENERIMAAN
}

/** Weeks or months long: a tint behind the days, never a bar. */
private val PERIODS = setOf(EventCategory.HOLIDAY, EventCategory.KKN, EventCategory.ADMISSION)

/** A task with a due time, on its local [day]. */
public data class TaskOnDay(val eventId: Long, val name: String, val courseName: String, val courseColor: Int, val dueAt: Long, val day: String)

/** One class meeting on one [day]; [holiday] names the holiday it falls on. */
public data class ClassOnDay(
    val id: String, val day: String, val name: String, val courseColor: Int?, val start: String, val end: String, val room: String?,
    val holiday: String?,
)

/** One thing in the calendar, first and last day included. Exactly one of the last four is set. */
public data class CalendarEntry(
    val id: String,
    val group: CalendarGroup,
    val title: String,
    val start: String,
    val end: String,
    val isPeriod: Boolean = false,
    val event: AcademicEvent? = null,
    val holiday: Holiday? = null,
    val task: TaskOnDay? = null,
    val meeting: ClassOnDay? = null,
)

/**
 * What passes the filter. Events known only by their month are for the list, not the grid, where they would fill
 * whole months. An open end lasts one day.
 */
public fun calendarEntries(
    calendar: AcademicCalendar,
    shown: Set<CalendarGroup>,
    tasks: List<TaskOnDay> = emptyList(),
    classes: List<ClassOnDay> = emptyList(),
    withEstimates: Boolean = false,
): List<CalendarEntry> {
    val holidays = calendar.holidays.map { CalendarEntry(it.id, CalendarGroup.LIBUR, it.name, it.start, it.end, holiday = it) }
    val events = calendar.events
        .filter { withEstimates || !it.isEstimate }
        .filter { it.audience != Audience.APPLICANTS || CalendarGroup.PENERIMAAN in shown }
        .map { CalendarEntry(it.id, it.category.group, it.title, it.start, it.lastDay, it.category in PERIODS, event = it) }
    val due = tasks.map { CalendarEntry("tugas-${it.eventId}", CalendarGroup.TUGAS, it.name, it.day, it.day, task = it) }
    val meetings = classes.map { CalendarEntry(it.id, CalendarGroup.KULIAH, "${it.start} ${it.name}", it.day, it.day, meeting = it) }
    return (holidays + events + due + meetings).filter { it.group in shown }
}

private val CalendarEntry.rank: Int get() = when {
    holiday != null -> 0
    event != null -> 1
    meeting != null -> 2
    else -> 3
}

/** Holidays, then events, classes by clock, and tasks by due time. */
public fun entriesOn(entries: List<CalendarEntry>, day: String): List<CalendarEntry> = entries
    .filter { day in it.start..it.end }
    .sortedWith(compareBy({ it.rank }, { it.task?.dueAt ?: 0L }, { it.meeting?.start.orEmpty() }, { it.start }))

/** The next events and holidays that have not started before [today]. */
public fun nextEntries(entries: List<CalendarEntry>, today: String, count: Int = 5): List<CalendarEntry> = entries
    .filter { it.task == null && it.meeting == null && it.start >= today }
    .sortedWith(compareBy({ it.start }, { it.end }, { it.id }))
    .take(count)

/** Days whose number is shown in red. */
public fun holidayDays(calendar: AcademicCalendar): Set<String> =
    calendar.holidays.flatMap { holiday -> generateSequence(holiday.start) { addDays(it, 1) }.takeWhile { it <= holiday.end } }.toSet()

/** "2026-11" as the weeks, Monday to Sunday, that cover it. */
public fun monthGrid(month: String): List<List<String>> {
    val first = "$month-01"
    val monday = addDays(first, -((weekday(first) + 6) % 7))
    return generateSequence(monday) { addDays(it, 7) }.takeWhile { it.substring(0, 7) <= month }.map { start -> List(7) { addDays(start, it) } }.toList()
}

public fun shiftMonth(month: String, by: Int): String {
    val (year, number) = month.split('-').map(String::toInt)
    val index = year * 12 + number - 1 + by
    return "${index.floorDiv(12)}-${(index.mod(12) + 1).toString().padStart(2, '0')}"
}
