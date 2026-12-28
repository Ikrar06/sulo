package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.materials.CourseMaterials
import dev.ikrar.sulo.core.materials.SavedFile
import dev.ikrar.sulo.core.materials.SavedState
import dev.ikrar.sulo.core.materials.SikolaFile
import dev.ikrar.sulo.core.materials.savedState
import dev.ikrar.sulo.core.model.CourseSnapshot
import dev.ikrar.sulo.core.model.GradeRead
import dev.ikrar.sulo.core.model.SnapshotItem
import dev.ikrar.sulo.core.model.Task
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.presensi.AttendanceData
import dev.ikrar.sulo.core.presensi.AttendanceStatus
import dev.ikrar.sulo.core.presensi.SessionRow
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.tasks.AssignGrade
import dev.ikrar.sulo.core.tasks.GradeKind
import dev.ikrar.sulo.shared.Course
import dev.ikrar.sulo.shared.FileKind
import dev.ikrar.sulo.shared.GradeBook
import dev.ikrar.sulo.shared.GradeItem
import dev.ikrar.sulo.shared.Material
import dev.ikrar.sulo.shared.MaterialWeek
import dev.ikrar.sulo.shared.Meeting
import dev.ikrar.sulo.shared.MeetingStatus
import dev.ikrar.sulo.shared.fileKindOf

/** What the core keeps of the four tabs of a course. */
internal class KeptParts(
    /** By course. */
    val snapshots: Map<String, CourseSnapshot> = emptyMap(),
    /** By course; missing until the student opened its materials. */
    val materials: Map<String, CourseMaterials> = emptyMap(),
    /** The files on this phone, by name in the folder. */
    val saved: Map<String, SavedFile> = emptyMap(),
    val attendance: AttendanceData? = null,
    /** By course. */
    val gradeReads: Map<String, GradeRead> = emptyMap(),
)

internal suspend fun readParts(store: KeyValueStore, user: Long, saved: Map<String, SavedFile>): KeptParts = KeptParts(
    snapshots = readUser(store, user, UserKeys.snapshots),
    materials = readUser(store, user, UserKeys.materials),
    saved = saved,
    attendance = readUser(store, user, UserKeys.attendance),
    gradeReads = readUser(store, user, UserKeys.gradeReads),
)

/** Each part stays null for as long as it was never read, which is not the same as empty. */
internal fun Course.withParts(parts: KeptParts, kept: KeptTasks): Course {
    val course = id.toLongOrNull() ?: return this
    val tasks = kept.tasks.filter { it.courseId == course }
    val recap = parts.attendance?.recap
    val row = recap?.rows?.firstOrNull { it.courseId == course }
    val sessions = row?.let { parts.attendance?.details?.get(it.cmid.toString()) }
    return copy(
        materials = parts.materials[id]?.let { weeksOf(parts.snapshots[id], it, parts.saved, tasks) },
        // In SIKOLA's list of all courses, one without attendance is missing.
        meetings = sessions?.sessions?.let(::meetingsOf) ?: emptyList<Meeting>().takeIf { recap != null && (row == null || row.taken == 0) },
        meetingsReadAt = sessions?.fetchedAt,
        // Down, never up: the ring must not look better than what SIKOLA has.
        attendancePercent = row?.takeIf { it.taken > 0 }?.percent?.toInt(),
        grades = parts.gradeReads[id]?.fetchedAt?.let { GradeBook(gradeItemsOf(tasks, kept.grades), it) },
    )
}

/** The newest week first. SIKOLA numbers a course's sections in the order they stand there. */
private fun weeksOf(snapshot: CourseSnapshot?, read: CourseMaterials, saved: Map<String, SavedFile>, tasks: List<Task>): List<MaterialWeek> =
    snapshot?.items?.values.orEmpty()
        .filter { it.visible && it.uservisible && it.missCount == 0 && it.module in SHOWN }
        .groupBy { it.sectionId }
        .toSortedMapDescending()
        .map { items -> MaterialWeek(items.firstNotNullOfOrNull { it.section }.orEmpty().ifBlank { "Materi" }, items.sortedBy { it.cmId }.flatMap { materialsOf(it, read, saved, tasks) }) }

private fun Map<Long, List<SnapshotItem>>.toSortedMapDescending() = entries.sortedByDescending { it.key }.map { it.value }

private fun materialsOf(item: SnapshotItem, read: CourseMaterials, saved: Map<String, SavedFile>, tasks: List<Task>): List<Material> {
    val id = "cm${item.cmId}"
    if (item.module == QUIZ) return listOf(Material(id, item.name, FileKind.QUIZ, link = item.url.orEmpty(), dueAt = tasks.firstOrNull { it.cmId == item.cmId }?.dueAt))
    val material = read.items[item.cmId.toString()]
    val files = material?.files.orEmpty()
    return when {
        files.size == 1 && item.module == FILE -> listOf(materialOf(files.single(), item.name, saved))
        files.isNotEmpty() -> files.map { materialOf(it, it.name, saved) }
        // Empty, or nothing Sulo can read: SIKOLA shows it.
        else -> listOf(Material(id, item.name, FileKind.LINK, link = material?.link ?: item.url.orEmpty()))
    }
}

private fun materialOf(file: SikolaFile, name: String, saved: Map<String, SavedFile>) =
    Material(file.path, name, fileKindOf(file.name), file.size, saved = savedState(file, saved) == SavedState.SAVED, link = file.url)

/** Numbered by when they are: SIKOLA lists the recorded ones first. A row without a readable date stays after the one before it. */
internal fun meetingsOf(rows: List<SessionRow>): List<Meeting> {
    var last = rows.firstNotNullOfOrNull { it.at } ?: 0
    val dated = rows.map { row -> (row.at ?: last).also { last = it } to row }
    return dated.sortedBy { it.first }.mapIndexed { i, (at, row) ->
        Meeting(
            id = "m$i",
            number = i + 1,
            at = at,
            status = statusOf(row),
            words = row.statusText,
            remark = row.remarks,
            written = if (row.at == null) "${row.dateText} ${row.timeText}".trim() else "",
        )
    }
}

private fun statusOf(row: SessionRow): MeetingStatus = when (row.status) {
    AttendanceStatus.PRESENT -> MeetingStatus.PRESENT
    AttendanceStatus.LATE -> MeetingStatus.LATE
    AttendanceStatus.EXCUSED -> MeetingStatus.EXCUSED
    AttendanceStatus.ABSENT -> MeetingStatus.ABSENT
    // SIKOLA's own mark for "nobody filled this in".
    AttendanceStatus.UNKNOWN -> if (row.statusText.trim() in setOf("", "?")) MeetingStatus.NOT_YET else MeetingStatus.UNKNOWN
}

/** What the grade page names; the newest deadline first. */
private fun gradeItemsOf(tasks: List<Task>, grades: Map<String, AssignGrade>): List<GradeItem> =
    tasks.sortedByDescending { it.dueAt }.mapNotNull { task ->
        val grade = grades[task.cmId?.toString()]?.takeIf { it.kind != GradeKind.UNKNOWN } ?: return@mapNotNull null
        // On SIKOLA's own list of what is still to do: not handed in. Off it says nothing: the deadline may just be long past.
        GradeItem(task.name, grade.text.takeIf { grade.kind == GradeKind.GRADED }, handedIn = false.takeIf { task.missingSince == null })
    }

private const val FILE = "resource"
private const val QUIZ = "quiz"
private val SHOWN = setOf(FILE, "folder", "url", QUIZ)
