package dev.ikrar.sulo.shared

import kotlinx.datetime.TimeZone

/** [saving]: the file being saved right now, as "course/file". */
internal fun weeksOf(weeks: List<MaterialWeek>, saving: String?, zone: TimeZone, courseId: String = ""): List<CourseWeek> =
    weeks.filter { it.materials.isNotEmpty() }.map { week ->
        CourseWeek(week.title, week.fresh, week.materials.map { file ->
            val end = when {
                file.kind == FileKind.LINK || file.kind == FileKind.QUIZ -> FileEnd.OPEN_PAGE
                file.saved -> FileEnd.SAVED
                saving == null -> FileEnd.SAVE
                saving == fileKey(courseId, file.id) -> FileEnd.CANCEL
                else -> FileEnd.WAIT
            }
            CourseFile(file.id, shownName(file), if (end == FileEnd.CANCEL) CourseTexts.SAVING else lineOf(file, zone), file.kind, end, file.link)
        })
    }

internal fun fileKey(courseId: String, materialId: String) = "$courseId/$materialId"

/** The paper beside it already says what kind it is. An ending Sulo does not know may be part of the name, so it stays. */
internal fun shownName(file: Material): String {
    // A lecturer's title may have a dot of its own: "Bab 1.2 Fluida".
    val known = file.kind !in setOf(FileKind.OTHER, FileKind.LINK, FileKind.QUIZ) && fileKindOf(file.name) == file.kind
    return if (known) file.name.dropLast(extensionOf(file.name).length).ifEmpty { file.name } else file.name
}

private fun lineOf(file: Material, zone: TimeZone): String {
    val kind = CourseTexts.kind(file.kind)
    return when {
        file.kind == FileKind.QUIZ && file.dueAt != null -> "$kind, tenggat ${dayLabel(file.dueAt, zone)}"
        file.bytes != null -> "$kind, ${sizeLabel(file.bytes)}"
        else -> kind
    }
}

/** Null when there is no meeting at all. */
internal fun attendanceOf(meetings: List<Meeting>, percent: Int?, now: Long, zone: TimeZone): Attendance? {
    if (meetings.isEmpty()) return null
    val inOrder = meetings.sortedWith(compareBy({ it.at }, { it.number }))
    val recorded = inOrder.map { it.status }.filter { it != MeetingStatus.NOT_YET }
    // A whole semester may be listed ahead of time: what is still to come stays below what has been.
    val (ahead, past) = inOrder.partition { it.status == MeetingStatus.NOT_YET && it.at > now && !isToday(it.at, now, zone) }
    return Attendance(
        heading = if (percent == null) CourseTexts.ATTENDANCE else "${CourseTexts.ATTENDANCE} $percent%",
        count = "${recorded.size} pertemuan",
        pieces = recorded,
        legend = MeetingStatus.entries.filter { it in recorded }.map { status ->
            LegendItem(status, "${recorded.count { it == status }} ${CourseTexts.counted(status)}")
        },
        meetings = (past.asReversed() + ahead).map {
            MeetingRow(
                id = it.id,
                title = it.written.ifEmpty { if (isToday(it.at, now, zone)) "Hari ini" else dateLabel(it.at, zone) },
                line = "Pertemuan ${it.number}" + if (it.written.isEmpty()) ", ${clockLabel(it.at, zone)}" else "",
                remark = remarkOf(it.remark),
                label = when {
                    it in ahead -> CourseTexts.AHEAD
                    it.status == MeetingStatus.UNKNOWN -> it.words.ifEmpty { CourseTexts.status(it.status) }
                    else -> CourseTexts.status(it.status)
                },
                status = it.status,
            )
        },
    )
}

private val SELF_RECORDED = Regex("""^self[- ]?recorded\.?$""", RegexOption.IGNORE_CASE)

/** SIKOLA's own remark in Indonesian; a lecturer's words stay as written. */
private fun remarkOf(raw: String): String = if (SELF_RECORDED.matches(raw.trim())) "Dicatat sendiri" else raw.trim()

internal fun gradesOf(book: GradeBook, now: Long, zone: TimeZone): CourseGrades {
    val age = now - book.readAt
    return CourseGrades(
        count = "${book.items.count { it.grade != null }} dinilai",
        rows = book.items.map {
            val line = when {
                it.grade != null && it.gradedAt != null -> "Dinilai ${dateLabel(it.gradedAt, zone)}"
                it.grade != null -> "Sudah dinilai"
                it.handedIn == false -> "Belum dikumpulkan"
                else -> "Menunggu dinilai"
            }
            GradeRow(it.name, line, it.grade.orEmpty())
        },
        source = "Dari halaman nilai SIKOLA, " + if (age < 60) "baru saja diperbarui" else "diperbarui ${spanLabel(age)} lalu",
    )
}

internal fun courseTasksOf(tasks: List<SuloTask>, now: Long, zone: TimeZone): CourseTasks {
    val (done, open) = tasks.partition { it.done }
    return CourseTasks(
        shows = if (tasks.isEmpty()) PartShows.EMPTY else PartShows.READY,
        open = open.sortedWith(compareBy({ it.due ?: Long.MAX_VALUE }, { it.name })).map { openRow(it, now, zone) },
        done = done.sortedWith(compareBy({ -(finishedAt(it) ?: 0L) }, { it.name })).map { doneRow(it, zone) },
        openCount = "${open.size} tugas",
        doneCount = "${done.size} tugas",
    )
}

private fun finishedAt(task: SuloTask): Long? = task.handedInAt ?: task.tickedAt ?: task.due

private fun openRow(task: SuloTask, now: Long, zone: TimeZone): CourseTaskRow {
    val due = task.due
    val group = groupOf(due, now, zone)
    val line = when {
        due == null -> "Tanpa tenggat"
        task.isPast -> "Sudah lama lewat"
        due < now -> "Terlambat"
        isToday(due, now, zone) -> "Hari ini"
        else -> dueLabel(due, now, zone).takeIf { it == "Besok" } ?: dayLabel(due, zone)
    }
    val end = when {
        due == null -> ""
        task.isPast -> dateLabel(due, zone)
        due < now -> spanLabel(now - due)
        else -> clockLabel(due, zone)
    }
    return CourseTaskRow(task.id, task.name, line, end, if (task.isPast) Urgency.CALM else urgencyOf(group), done = false, graded = false)
}

private fun doneRow(task: SuloTask, zone: TimeZone): CourseTaskRow {
    val line = when {
        task.handedInAt != null -> "Terkumpul ${dateLabel(task.handedInAt, zone)}"
        task.tickedAt != null -> "Ditandai selesai ${dateLabel(task.tickedAt, zone)}"
        else -> "Selesai"
    }
    return CourseTaskRow(task.id, task.name, line, "", Urgency.CALM, done = true, graded = task.grade != null)
}
