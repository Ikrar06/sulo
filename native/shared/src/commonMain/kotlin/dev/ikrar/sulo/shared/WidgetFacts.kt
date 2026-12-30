package dev.ikrar.sulo.shared

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** So many days ahead a widget stays right without Sulo being opened. */
private const val CLASS_DAYS = 14
private const val WIDGET_TASKS = 20

/** [start] and [end] in unix seconds. */
public data class WidgetClass(
    val title: String,
    val initials: String,
    val room: String,
    val color: CourseColor,
    val from: String,
    val until: String,
    val start: Long,
    val end: Long,
    /** Empty: not on SIKOLA. */
    val course: String,
)

public data class WidgetDay(
    /** "2026-11-16" */
    val key: String,
    /** When it begins, in unix seconds. */
    val start: Long,
    val number: Int,
    /** "Pekan ke-12", or empty. */
    val week: String,
    /** The holiday's name, or empty. */
    val holiday: String,
    val exam: Boolean,
    val deadlines: Int,
    val classes: List<WidgetClass>,
)

public data class WidgetTask(val id: String, val name: String, val course: String, val color: CourseColor?, val due: Long?, val clock: String)

/**
 * All that a widget may show. Never grades, attendance, or who the student is: others can see a widget.
 * [days] run from the first of this month, or the Monday of this week, to the end of the next month.
 */
public data class WidgetFacts(
    /** False: nobody knows when there are classes, which is not the same as having none. */
    val hasTimetable: Boolean,
    val scan: Boolean,
    val openTasks: Int,
    val days: List<WidgetDay>,
    /** The nearest deadline first, then what is late, then what has none. */
    val tasks: List<WidgetTask>,
)

internal fun widgetFactsOf(f: CalendarFacts, courses: List<Course>, hasTimetable: Boolean, scan: Boolean): WidgetFacts {
    val colors = colorsOf(courses)
    val byName = courses.associateBy { it.name }
    val first = LocalDate(f.today.year, f.today.month, 1)
    val monday = f.today.minus(f.today.dayOfWeek.ordinal, DateTimeUnit.DAY)
    val last = first.plus(2, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY)
    val days = generateSequence(minOf(first, monday)) { it.plus(1, DateTimeUnit.DAY) }.takeWhile { it <= last }.map { day ->
        val free = f.holiday(day)
        val near = day >= monday && day <= f.today.plus(CLASS_DAYS, DateTimeUnit.DAY)
        WidgetDay(
            key = day.toString(),
            start = day.atStartOfDayIn(f.zone).epochSeconds,
            number = day.day,
            week = (f.academic?.weekOf(day) as? WeekInfo.Numbered)?.let { "Pekan ke-${it.number}" }.orEmpty(),
            holiday = free?.name.orEmpty(),
            exam = f.exam(day),
            deadlines = f.deadlines(day).size,
            classes = if (free != null || !near) emptyList() else f.meets(day).sortedBy { it.slot.start }.map { it.onDay(day, colors, f.zone) },
        )
    }.toList()
    val open = f.tasks.sortedWith(compareBy({ it.due == null }, { (it.due ?: 0) < f.now }, { it.due }, { it.name }))
    return WidgetFacts(
        hasTimetable, scan, open.size, days,
        open.take(WIDGET_TASKS).map { task ->
            WidgetTask(task.id, task.name, task.course, byName[task.course]?.let { colors[it.id] }, task.due, task.due?.let { clockLabel(it, f.zone) }.orEmpty())
        },
    )
}

private fun WeeklyClass.onDay(day: LocalDate, colors: Map<String, CourseColor>, zone: TimeZone) = WidgetClass(
    title, initialsOf(title), slot.room, colors[target] ?: CourseColor.BLUE, clockLabel(slot.start), clockLabel(slot.end),
    Deadlines.at(day.toEpochDays(), slot.start, zone), Deadlines.at(day.toEpochDays(), slot.end, zone),
    if (opens == RowOpens.COURSE) target else "",
)
