package dev.ikrar.sulo.shared

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlin.math.roundToInt

private const val WEEK = 7
private const val MOST_ROWS = 4
private const val MOST_MIXED = 3
private const val MOST_TASKS = 3

/** What comes after the top. Whatever leads the page is left out. */
internal fun upcomingOf(f: TodayFacts, top: Top): Upcoming? {
    val told = setOf("class-${top.meeting}", "class-${top.cardMeeting}", "task-${top.task}", "task-${top.cardTask}")
    fun rows(day: LocalDate) = rowsOf(day, f).filter { it.id !in told }
    val later = rows(f.today)
    if (later.isNotEmpty() && top.task == null) return section("Nanti hari ini", later.take(MOST_ROWS), later)
    val days = (1 until WEEK).map { f.today.plus(it, DateTimeUnit.DAY) }
    if (top.task != null) {
        // The top is one deadline among others: here they go on, today or not.
        val mixed = (later + days.flatMap { day -> rows(day).map { it.copy(time = f.dayName(day).replaceFirstChar { c -> c.uppercase() }) } }).take(MOST_MIXED)
        return mixed.takeIf { it.isNotEmpty() }?.let { section("Berikutnya", it, it) }
    }
    val day = days.firstOrNull { rows(it).isNotEmpty() } ?: return null
    val all = rows(day)
    return section(f.dayName(day).replaceFirstChar { it.uppercase() }, all.take(MOST_ROWS), all)
}

private fun section(title: String, shown: List<UpcomingRow>, all: List<UpcomingRow>) =
    Upcoming(title, TodayTexts.count(all.count { it.kind == TimedKind.CLASS }, all.count { it.kind == TimedKind.DEADLINE }), shown)

/** What is still to come on [day]. */
private fun rowsOf(day: LocalDate, f: TodayFacts): List<UpcomingRow> {
    val today = day == f.today
    val meets = if (f.calendar.holiday(day) != null) emptyList() else f.calendar.meets(day).filter { !today || it.slot.start > f.minute }
    val classes = meets.map { it.slot.start to UpcomingRow("class-${it.id}", clockLabel(it.slot.start), it.title, it.slot.room, TimedKind.CLASS, it.opens, it.target) }
    val deadlines = f.calendar.deadlines(day).filter { it.due!! >= f.now }
        .map { Deadlines.minuteOf(it.due!!, f.zone) to UpcomingRow("task-${it.id}", clockLabel(it.due!!, f.zone), it.name, it.course, TimedKind.DEADLINE, RowOpens.TASK, it.id) }
    return (classes + deadlines).sortedWith(compareBy({ it.first }, { it.second.kind }, { it.second.title })).map { it.second }
}

internal fun unfinishedOf(f: TodayFacts, top: Top, upcoming: Upcoming?): List<TaskRow> {
    val told = upcoming?.rows.orEmpty().filter { it.kind == TimedKind.DEADLINE }.map { it.target }.toSet() + setOfNotNull(top.task, top.cardTask)
    return f.calendar.tasks.filter { it.id !in told }
        .sortedWith(compareBy({ it.due ?: Long.MAX_VALUE }, { it.name }))
        .take(MOST_TASKS)
        .map {
            val urgency = urgencyOf(groupOf(it.due, f.now, f.zone))
            val due = when {
                it.due == null -> "Tanpa tenggat"
                urgency == Urgency.LATE -> "Terlambat ${dueLabel(it.due, f.now, f.zone)}"
                else -> dueLabel(it.due, f.now, f.zone, f.countdown)
            }
            TaskRow(it.id, it.name, it.course, due, urgency, it.done)
        }
}

internal fun needsOf(f: TodayFacts): List<NeedRow> {
    fun read(at: Long) = "data ${if (isToday(at, f.now, f.zone)) "hari ini" else dateLabel(localDate(at, f.zone), f.today)}"
    val survey = f.study.neosiaAt?.takeIf { f.study.surveyMissing && f.krs == null }
        ?.let { NeedRow(TodayIcon.SURVEY, "Survei dosen belum diisi", "NEOSIA, ${read(it)}", TodayAction.OPEN_NEOSIA) }
    val loose = f.study.sipakamaseAt?.takeIf { f.study.loose > 0 }?.let {
        NeedRow(TodayIcon.ACTIVITY, "${TodayTexts.word(f.study.loose).replaceFirstChar { c -> c.uppercase() }} kegiatan belum dikonversi", "SIPAKAMASE, ${read(it)}", TodayAction.OPEN_SIPAKAMASE)
    }
    return listOfNotNull(survey, loose)
}

internal fun studyOf(study: StudyFacts, shown: Boolean): List<StudyTile> {
    fun tile(label: String, value: String, line: String, done: Int, all: Int) = StudyTile(
        label, if (shown) value else "", line,
        share = if (all == 0) 0f else (done.toFloat() / all).coerceIn(0f, 1f),
        spoken = if (shown) "$label $value" else "$label disembunyikan",
    )
    return listOfNotNull(
        study.gpa?.let { tile("IPK", it, "${study.creditsDone} dari ${study.creditsAll} SKS lulus", study.creditsDone, study.creditsAll) },
        study.mkpkDone?.let { tile("MKPK", "$it SKS", "dari ${study.mkpkAll} di transkrip", // Its bar would tell what the covered number may not; the one under IPK is about credits, which stand beside it.
            if (shown) it else 0, study.mkpkAll) },
    )
}

internal fun semesterOf(f: TodayFacts): SemesterPart? {
    val academic = f.calendar.academic ?: return null
    val week = (academic.weekOf(f.today) as? WeekInfo.Numbered)?.number ?: return null
    val mondays = academic.semesters.first { weeks -> weeks.mondays.any { it.daysUntil(f.today) in 0 until WEEK } }.mondays
    val blocks = mondays.mapIndexed { i, monday ->
        val part = if (i + 1 < week) WeekPart.PAST else if (i + 1 == week) WeekPart.NOW else WeekPart.AHEAD
        WeekBlock(part, exam = (0 until WEEK).any { f.calendar.exam(monday.plus(it, DateTimeUnit.DAY)) })
    }
    return SemesterPart("Pekan ke-$week dari ${mondays.size}", blocks, listOfNotNull(if (f.privacy) null else attendanceTile(f), examTile(f, academic)))
}

private fun attendanceTile(f: TodayFacts): SemesterTile? {
    val known = f.courses.filter { it.attendancePercent != null }
    val lowest = known.minByOrNull { it.attendancePercent!! } ?: return null
    return SemesterTile("Presensi", "${known.map { it.attendancePercent!! }.average().roundToInt()}%", "Terendah ${lowest.attendancePercent}%", lowest.shownName)
}

private fun examTile(f: TodayFacts, academic: AcademicCalendar): SemesterTile? {
    val exam = academic.events.filter { it.kind == AcademicKind.EXAM && !it.estimate && it.end >= f.today }.minByOrNull { it.start } ?: return null
    val days = f.today.daysUntil(exam.start)
    return SemesterTile(
        label = exam.title.removeSuffix(" semester"),
        value = if (days <= 0) "Sekarang" else "$days hari",
        line = if (exam.start.month == exam.end.month) rangeLabel(exam, f.today) else "${exam.start.day} ${monthShort(exam.start)} sampai ${dateLabel(exam.end, f.today)}",
        more = "",
    )
}

internal fun daysOf(f: TodayFacts): List<DayTile> = (0 until WEEK).map {
    val day = f.today.plus(it, DateTimeUnit.DAY)
    val dots = f.calendar.deadlines(day).size
    DayTile(
        day.toString(), weekday(day.dayOfWeek.ordinal).take(3), day.day.toString(), minOf(dots, 3), it == 0,
        "${if (it == 0) "Hari ini, " else ""}${weekday(day.dayOfWeek.ordinal)} ${day.day}" + if (dots == 0) "" else ", $dots tenggat",
    )
}

internal fun daysCountOf(f: TodayFacts): String =
    (0 until WEEK).sumOf { f.calendar.deadlines(f.today.plus(it, DateTimeUnit.DAY)).size }.let { if (it == 0) "Tanpa tenggat" else "$it tenggat" }

internal fun dateLineOf(f: TodayFacts): String {
    val week = f.calendar.academic?.weekOf(f.today) as? WeekInfo.Numbered
    return "${weekday(f.today.dayOfWeek.ordinal)}, " + if (week != null && f.holiday == null) "pekan ke-${week.number}" else dateLabel(f.today, f.today)
}
