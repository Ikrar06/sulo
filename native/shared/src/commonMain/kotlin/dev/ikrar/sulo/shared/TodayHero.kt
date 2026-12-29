package dev.ikrar.sulo.shared

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus

/** From this many minutes before it starts a class counts as now: the scan is needed at the door. */
internal const val CLASS_LEAD = 10
private const val HOUR = 60
private const val LOOK_AHEAD = 21
private const val KRS_LEAD_DAYS = 14

/** A deadline this many minutes away comes before anything that is only new. */
private const val PRESSING = 3 * HOUR

internal data class NextClass(val day: LocalDate, val meeting: WeeklyClass)

/** Everything the page is worked out from, read once so its parts cannot disagree. */
internal data class TodayFacts(
    val calendar: CalendarFacts,
    val tasks: List<SuloTask>,
    val courses: List<Course>,
    val study: StudyFacts,
    val scanOn: Boolean,
    val canSubmit: (String) -> Boolean,
    val countdown: Boolean = false,
    /** Attendance is not told while someone may be looking along. */
    val privacy: Boolean = false,
    /** False for a course that was opened since its materials were read. */
    val hasNew: (String) -> Boolean = { true },
    val greeting: Pair<String, String>? = null,
) {
    val now = calendar.now
    val zone = calendar.zone
    val today = calendar.today
    val minute = Deadlines.minuteOf(now, zone)
    val holiday = calendar.holiday(today)
    val classes: List<WeeklyClass> = if (holiday != null) emptyList() else calendar.meets(today).sortedBy { it.slot.start }

    /** The nearest deadline that can still be met. */
    val nearest: SuloTask? = calendar.tasks.filter { (it.due ?: 0) >= now }.minWithOrNull(compareBy({ it.due }, { it.name }))
    val dueToday: SuloTask? = nearest?.takeIf { isToday(it.due!!, now, zone) }

    val pressing: Boolean = nearest != null && nearest.due!! - now <= PRESSING * 60L

    val running: WeeklyClass? = classes.filter { minute in it.slot.start - CLASS_LEAD until it.slot.end }.maxByOrNull { it.slot.start }
    val coming: WeeklyClass? = classes.firstOrNull { it.slot.start > minute }

    /** From tomorrow on. A holiday has none. */
    val next: NextClass? = (1..LOOK_AHEAD).firstNotNullOfOrNull { n ->
        val day = today.plus(n, DateTimeUnit.DAY)
        if (calendar.holiday(day) != null) null else calendar.meets(day).minByOrNull { it.slot.start }?.let { NextClass(day, it) }
    }

    /** The class a quiet day's card names: only when nothing is due today. */
    val quietClass: NextClass? = next?.takeIf { dueToday == null }

    /** Null as soon as it is approved: then there is nothing left to do. */
    val krs: KrsFacts? = study.krs?.takeIf { !it.approved && today <= it.end && today.daysUntil(it.start) <= KRS_LEAD_DAYS }

    /** "besok", "Senin", "9 Desember" */
    fun dayName(day: LocalDate): String = when (today.daysUntil(day)) {
        0 -> "hari ini"
        1 -> "besok"
        in 2..6 -> weekday(day.dayOfWeek.ordinal)
        else -> dateLabel(day, today)
    }
}

/** [meeting] and [task] lead the page, [cardMeeting] and [cardTask] stand on its card: none is told again further down. */
internal data class Top(
    val hero: Hero, val card: TodayCard?, val meeting: String? = null, val task: String? = null, val cardMeeting: String? = null,
) {
    val cardTask: String? get() = card?.takeIf { it.icon == TodayIcon.TASK }?.main?.target
}

/**
 * While SIKOLA is being read its parts arrive one after the other. The card stays what it was until all of it is there, so that no
 * button changes under a finger. Not for attendance, which the student is waiting for, nor for what is done or opened meanwhile.
 */
internal fun Top.steadied(before: Top?, f: TodayFacts): Top {
    val old = before?.card ?: return this
    val same = before.hero.kind == hero.kind && before.meeting == meeting && before.task == task
    val stands = when (old.icon) {
        TodayIcon.ATTENDANCE -> false
        TodayIcon.MATERIAL -> old.main?.target?.let(f.hasNew) == true
        TodayIcon.TASK -> f.tasks.any { it.id == before.cardTask && !it.done }
        else -> true
    }
    return if (same && stands) copy(card = old, cardMeeting = before.cardMeeting) else this
}

internal fun topOf(f: TodayFacts): Top {
    val running = f.running
    val coming = f.coming
    return when {
        running != null -> Top(runningHero(running, f), runningCard(running, f), meeting = running.id)
        coming != null && coming.slot.start - f.minute <= HOUR ->
            Top(waitingHero(HeroKind.SOON, "${coming.slot.start - f.minute} menit lagi", coming), taskCard(f).takeIf { f.pressing } ?: freshCard(coming, f) ?: taskCard(f), coming.id)
        coming != null -> Top(waitingHero(HeroKind.LATER, "Kelas berikutnya", coming), taskCard(f), coming.id)
        f.krs != null && f.classes.isEmpty() -> Top(krsHero(f.krs, f), krsCard(f.krs))
        f.holiday != null -> Top(Hero(HeroKind.HOLIDAY, "Hari libur", f.holiday.name, "Tidak ada kelas hari ini").greeted(f), quietCard(f), cardMeeting = f.quietClass?.meeting?.id)
        f.classes.isNotEmpty() -> doneTop(f)
        f.calendar.classes.isEmpty() && f.study.neosiaAt == null -> noTimetableTop(f)
        else -> Top(freeHero(f).greeted(f), quietCard(f), cardMeeting = f.quietClass?.meeting?.id)
    }
}

/** Only where nothing of the student's own is said; the card under it names the next class or task as always. */
private fun Hero.greeted(f: TodayFacts): Hero = f.greeting?.let { (title, line) -> copy(title = title, line = line) } ?: this

private fun runningHero(meeting: WeeklyClass, f: TodayFacts): Hero {
    val (start, end) = meeting.slot.start to meeting.slot.end
    if (f.minute < start) return Hero(HeroKind.RUNNING, "Mulai ${start - f.minute} menit lagi", meeting.title, meeting.slot.room)
    return Hero(
        HeroKind.RUNNING, "Sedang berlangsung", meeting.title, meeting.slot.room,
        progress = (f.minute - start).toFloat() / (end - start),
        from = clockLabel(start),
        left = "${TodayTexts.left((end - f.minute) * 60L)} lagi selesai",
    )
}

private fun waitingHero(kind: HeroKind, chip: String, meeting: WeeklyClass) =
    Hero(kind, chip, meeting.title, listOf("Mulai ${clockLabel(meeting.slot.start)}", meeting.slot.room).filter { it.isNotEmpty() }.joinToString(", "))

/** Its line names the next class, unless the card under it does. */
private fun freeHero(f: TodayFacts): Hero {
    val chip = when {
        f.calendar.academic?.events.orEmpty().any { it.kind == AcademicKind.BREAK && !it.estimate && f.today in it.start..it.end } -> "Libur semester"
        f.today.dayOfWeek.ordinal >= 5 -> "Akhir pekan"
        else -> "Hari tanpa kelas"
    }
    return Hero(HeroKind.FREE, chip, "Tidak ada kelas", f.next?.takeIf { f.quietClass == null }?.let { "Kelas berikutnya ${f.dayName(it.day)} ${clockLabel(it.meeting.slot.start)}" }.orEmpty())
}

private fun doneTop(f: TodayFacts): Top {
    val due = f.dueToday
    if (due != null) {
        val hero = Hero(HeroKind.DONE, "Kelas hari ini selesai", due.name, "Tenggat ${clockLabel(due.due!!, f.zone)}, ${TodayTexts.left(due.due!! - f.now)} lagi")
        return Top(hero, buttons(due, f, "Belum dikumpulkan", due.course), task = due.id)
    }
    val handedIn = f.tasks.count { task -> task.done && (task.handedInAt ?: task.tickedAt)?.let { isToday(it, f.now, f.zone) } == true }
    val line = listOfNotNull("${TodayTexts.word(f.classes.size)} kelas selesai", "${TodayTexts.word(handedIn)} tugas terkumpul".takeIf { handedIn > 0 })
    return Top(Hero(HeroKind.DONE, "Hari ini beres", "Selamat istirahat", line.joinToString(", ").replaceFirstChar { it.uppercase() }), quietCard(f), cardMeeting = f.quietClass?.meeting?.id)
}

private fun noTimetableTop(f: TodayFacts): Top {
    val invite = TodayCard(TodayIcon.CALENDAR, "Jadwal kuliahmu belum ada", "Hubungkan NEOSIA untuk melihatnya", TodayButton("Hubungkan NEOSIA", TodayAction.CONNECT_NEOSIA))
    val task = f.nearest ?: return Top(Hero(HeroKind.NO_TIMETABLE, "Hari ini", "Tidak ada tenggat", ""), invite)
    val due = task.due!!
    val line = "${f.dayName(localDate(due, f.zone))} ${clockLabel(due, f.zone)}".replaceFirstChar { it.uppercase() } +
        if (f.dueToday == null) "" else ", ${TodayTexts.left(due - f.now)} lagi"
    return Top(Hero(HeroKind.NO_TIMETABLE, "Tenggat terdekat", task.name, line), invite, task = task.id)
}

private fun TodayFacts.courseOf(meeting: WeeklyClass): Course? = courses.firstOrNull { it.id == meeting.target && meeting.opens == RowOpens.COURSE }

private fun TodayFacts.meetingOf(meeting: WeeklyClass): Meeting? = courseOf(meeting)?.meetings
    ?.firstOrNull { isToday(it.at, now, zone) && Deadlines.minuteOf(it.at, zone) in meeting.slot.start - HOUR until meeting.slot.end }

/** Attendance until it is recorded; after that whatever presses or is new, and otherwise that it was recorded. */
private fun runningCard(meeting: WeeklyClass, f: TodayFacts): TodayCard? {
    val there = f.meetingOf(meeting)?.status.let { it == MeetingStatus.PRESENT || it == MeetingStatus.LATE }
    val next = if (there) taskCard(f).takeIf { f.pressing } ?: freshCard(meeting, f) else null
    return next ?: attendanceCard(meeting, f)
}

private fun attendanceCard(meeting: WeeklyClass, f: TodayFacts): TodayCard? {
    val course = f.courseOf(meeting)
    val today = f.meetingOf(meeting)
    val begun = Deadlines.at(f.today.toEpochDays(), meeting.slot.start, f.zone)
    val fresh = (course?.meetingsReadAt ?: 0) >= begun
    val page = course?.let { TodayButton("Buka mata kuliah", TodayAction.COURSE, it.id) }
    if (today != null && today.status != MeetingStatus.NOT_YET) {
        val words = if (today.status == MeetingStatus.UNKNOWN) today.words.ifEmpty { CourseTexts.status(today.status) } else CourseTexts.status(today.status)
        return TodayCard(TodayIcon.ATTENDANCE, "Presensi tercatat", words, page)
    }
    if (!f.scanOn) return page?.let { TodayCard(TodayIcon.ATTENDANCE, "Cek presensi", "Lihat catatannya di mata kuliah ini", it) }
    return TodayCard(
        TodayIcon.ATTENDANCE,
        if (today != null && fresh) "Presensi belum tercatat" else "Cek presensi",
        "Pindai kode QR dari dosenmu",
        TodayButton("Pindai QR", TodayAction.SCAN),
        // A code is typed for one course on SIKOLA; a class that is not linked has none.
        course?.let { TodayButton("Masukkan kode", TodayAction.CODE, it.id) },
    )
}

private fun freshCard(meeting: WeeklyClass, f: TodayFacts): TodayCard? {
    val course = f.courseOf(meeting)?.takeIf { f.hasNew(it.id) } ?: return null
    val file = course.materials.orEmpty().firstOrNull { it.fresh }?.materials?.firstOrNull() ?: return null
    return TodayCard(TodayIcon.MATERIAL, "Materi baru", shownName(file), TodayButton("Buka materi", TodayAction.COURSE, course.id))
}

private fun taskCard(f: TodayFacts): TodayCard? = f.nearest?.let { task ->
    val due = task.due!!
    buttons(task, f, task.name, "${task.course}, ${f.dayName(localDate(due, f.zone))} ${clockLabel(due, f.zone)}")
}

private fun buttons(task: SuloTask, f: TodayFacts, title: String, line: String): TodayCard {
    val look = TodayButton("Lihat tugas", TodayAction.TASK, task.id)
    val send = f.canSubmit(task.id)
    return TodayCard(TodayIcon.TASK, title, line, if (send) TodayButton("Kumpulkan", TodayAction.HAND_IN, task.id) else look, look.takeIf { send })
}

/** Without a class today: what is due today first, then the next class, then any deadline. */
private fun quietCard(f: TodayFacts): TodayCard? = f.quietClass?.let {
    val room = it.meeting.slot.room
    TodayCard(
        TodayIcon.CLOCK,
        "${f.dayName(it.day).replaceFirstChar { c -> c.uppercase() }} mulai ${clockLabel(it.meeting.slot.start)}",
        listOf(it.meeting.title, room).filter { part -> part.isNotEmpty() }.joinToString(", "),
    )
} ?: taskCard(f)
