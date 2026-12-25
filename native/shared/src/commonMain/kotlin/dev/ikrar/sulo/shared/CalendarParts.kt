package dev.ikrar.sulo.shared

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** One class as the timetable has it, before it falls on a day. */
internal data class WeeklyClass(val id: String, val title: String, val slot: ClassSlot, val opens: RowOpens, val target: String, val note: String = "")

/** Everything that can stand on a day, already without what the student hides or has finished. */
internal data class CalendarFacts(
    val tasks: List<SuloTask>,
    val classes: List<WeeklyClass>,
    val academic: AcademicCalendar?,
    val now: Long,
    val zone: TimeZone,
) {
    val today: LocalDate = localDate(now, zone)
    private val minute = Deadlines.minuteOf(now, zone)
    private val byDay: Map<LocalDate, List<SuloTask>> = tasks.filter { it.due != null }.groupBy { localDate(it.due!!, zone) }

    fun deadlines(day: LocalDate): List<SuloTask> = byDay[day].orEmpty()

    fun holiday(day: LocalDate): Holiday? = academic?.holidays?.firstOrNull { day in it.start..it.end }

    fun exam(day: LocalDate): Boolean = academic?.events.orEmpty().any { it.kind == AcademicKind.EXAM && !it.estimate && day in it.start..it.end }

    /** The timetable is of this semester. Without the campus's weeks nobody knows when that ends, so it goes on. */
    private fun taught(day: LocalDate): Boolean = academic == null || day > academic.lastDay || academic.weekOf(day) is WeekInfo.Numbered

    /** By the timetable, holiday or not: a lecturer may still hold one. */
    fun meets(day: LocalDate): List<WeeklyClass> = if (taught(day)) classes.filter { it.slot.day == day.dayOfWeek.ordinal } else emptyList()

    fun timed(day: LocalDate): List<TimedRow> {
        val free = holiday(day) != null
        val rows = meets(day).map { it.slot.start to classRow(it, day, free) } +
            deadlines(day).map { Deadlines.minuteOf(it.due!!, zone) to deadlineRow(it) }
        return rows.sortedWith(compareBy({ it.first }, { it.second.kind }, { it.second.title })).map { it.second }
    }

    private fun classRow(meeting: WeeklyClass, day: LocalDate, free: Boolean) = TimedRow(
        id = "class-${meeting.id}-$day",
        kind = TimedKind.CLASS,
        time = clockLabel(meeting.slot.start),
        title = meeting.title,
        line = listOf(meeting.slot.room, meeting.note, if (free) "bertepatan dengan hari libur" else "").filter { it.isNotEmpty() }.joinToString(", ").replaceFirstChar { it.uppercase() },
        now = day == today && minute in meeting.slot.start until meeting.slot.end,
        opens = meeting.opens,
        target = meeting.target,
    )

    private fun deadlineRow(task: SuloTask) = TimedRow(
        id = "task-${task.id}",
        kind = TimedKind.DEADLINE,
        time = clockLabel(task.due!!, zone),
        title = task.name,
        line = if (task.course == Texts.OWN_COURSE) "Tenggat, tugas sendiri" else "Tenggat, ${task.course}",
        now = false,
        opens = RowOpens.TASK,
        target = task.id,
    )

    /** What lasts through [day]. An estimate knows no days, so it is never here. */
    fun dated(day: LocalDate): List<DatedRow> =
        academic?.holidays.orEmpty().filter { day in it.start..it.end }.map(::row) +
            academic?.events.orEmpty().filter { !it.estimate && day in it.start..it.end }.sortedWith(NEAREST).map(::row)

    /** What begins on [day], and on the list's first day also what is still going on. */
    fun listed(day: LocalDate, first: Boolean, filter: CalendarFilter): List<DatedRow> {
        fun shown(start: LocalDate, end: LocalDate) = start == day || first && day in start..end
        val holidays = academic?.holidays.orEmpty()
            .filter { filter in FREE_DAYS && shown(it.start, it.end) }.map(::row)
        val events = academic?.events.orEmpty()
            .filter { if (it.estimate) it.start == day else shown(it.start, it.end) }
            .filter {
                when (filter) {
                    CalendarFilter.ALL, CalendarFilter.ACADEMIC -> true
                    CalendarFilter.EXAMS -> it.kind == AcademicKind.EXAM
                    CalendarFilter.HOLIDAYS -> it.kind == AcademicKind.BREAK
                    CalendarFilter.TASKS, CalendarFilter.CLASSES -> false
                }
            }
            .sortedWith(NEAREST).map(::row)
        return holidays + events
    }

    fun ahead(): DatedRow? = academic?.nextImportant(today)?.let(::row)

    fun aheadIn(): String = academic?.nextImportant(today)?.let {
        val days = today.daysUntil(it.start)
        if (days == 1) "Besok" else "$days hari lagi"
    }.orEmpty()

    private fun row(holiday: Holiday) =
        DatedRow(holiday.id, holiday.name, if (holiday.jointLeave) "Cuti bersama" else "Libur nasional")

    private fun row(event: AcademicEvent) = DatedRow(event.id, event.title, rangeLabel(event, today))

    private companion object {
        val FREE_DAYS = setOf(CalendarFilter.ALL, CalendarFilter.HOLIDAYS)
        val NEAREST = compareBy<AcademicEvent>({ it.end }, { it.start }, { it.id })
    }
}

/** "13.00" */
public fun clockLabel(minute: Int): String = "${(minute / 60).toString().padStart(2, '0')}.${(minute % 60).toString().padStart(2, '0')}"

/** "30 November sampai 5 Desember", "9 sampai 14 November", "Perkiraan Desember sampai Februari 2027" */
internal fun rangeLabel(event: AcademicEvent, today: LocalDate): String {
    val (start, end) = event.start to event.end
    fun month(day: LocalDate) = monthName(day) + if (day.year == today.year) "" else " ${day.year}"
    return when {
        event.estimate && sameMonth(start, end) -> "Perkiraan ${month(start)}"
        event.estimate -> "Perkiraan ${month(start)} sampai ${month(end)}"
        start == end -> dateLabel(start, today)
        sameMonth(start, end) -> "${start.day} sampai ${dateLabel(end, today)}"
        start.year == end.year && end.year != today.year -> "${start.day} ${monthName(start)} sampai ${dateLabel(end, today)}"
        else -> "${dateLabel(start, today)} sampai ${dateLabel(end, today)}"
    }
}

private fun sameMonth(a: LocalDate, b: LocalDate) = a.year == b.year && a.month == b.month

internal fun firstOfMonth(day: LocalDate): LocalDate = LocalDate(day.year, day.month, 1)

/** Whole weeks from Monday that cover the month: four to six. */
internal fun monthDays(first: LocalDate): List<List<LocalDate>> {
    val start = first.minus(first.dayOfWeek.ordinal, DateTimeUnit.DAY)
    val next = first.plus(1, DateTimeUnit.MONTH)
    return generateSequence(start) { it.plus(7, DateTimeUnit.DAY) }.takeWhile { it < next }
        .map { monday -> List(7) { monday.plus(it, DateTimeUnit.DAY) } }.toList()
}

internal fun weeksOf(first: LocalDate, chosen: LocalDate, facts: CalendarFacts): List<List<DayCell>> = monthDays(first).map { week ->
    val exams = week.map(facts::exam)
    week.mapIndexed { i, day ->
        val dots = facts.deadlines(day).size
        val before = i > 0 && exams[i - 1]
        val after = i < 6 && exams[i + 1]
        DayCell(
            key = day.toString(),
            number = day.day.toString(),
            spoken = spokenDay(day, dots, facts),
            inMonth = day.month == first.month,
            today = day == facts.today,
            chosen = day == chosen,
            dots = minOf(dots, 3),
            band = when {
                !exams[i] -> Band.NONE
                before && after -> Band.MIDDLE
                before -> Band.LAST
                after -> Band.FIRST
                else -> Band.ALONE
            },
            holiday = facts.holiday(day) != null,
        )
    }
}

private fun spokenDay(day: LocalDate, deadlines: Int, facts: CalendarFacts): String = listOfNotNull(
    "Hari ini".takeIf { day == facts.today },
    "${weekday(day.dayOfWeek.ordinal)}, ${dateLabel(day, facts.today)}",
    "$deadlines tenggat".takeIf { deadlines > 0 },
    "pekan ujian".takeIf { facts.exam(day) },
    facts.holiday(day)?.name,
).joinToString(", ")
