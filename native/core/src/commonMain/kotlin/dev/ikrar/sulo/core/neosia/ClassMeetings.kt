package dev.ikrar.sulo.core.neosia

import dev.ikrar.sulo.core.courses.activeCourseIds
import dev.ikrar.sulo.core.courses.assignCourseColors
import dev.ikrar.sulo.core.courses.courseAlias
import dev.ikrar.sulo.core.courses.toDisplayCase
import dev.ikrar.sulo.core.model.CourseRecord
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.text.collapseSpace
import dev.ikrar.sulo.core.text.isSpace
import dev.ikrar.sulo.core.text.trimSpace
import kotlinx.serialization.json.JsonObject

/** One weekly meeting of a class in the KRS. */
public data class ClassMeeting(
    /** The same 11 characters SIKOLA writes between brackets. */
    val code: String?,
    val name: String,
    val shortName: String?,
    /** The class's own name, such as "A". */
    val className: String?,
    val credits: Double?,
    /** 0 is Sunday, 6 is Saturday. */
    val weekday: Int,
    /** Local, "07:30". */
    val start: String,
    val end: String,
    val room: String?,
    val lecturers: List<String>,
)

private val CLOCK = Regex("^([0-9]{1,2})[:.]([0-9]{2})")

/** "07:30:00" and "7.30" as "07:30". */
private fun JsonObject.clock(name: String): String? {
    val (hour, minute) = words(name)?.let(CLOCK::find)?.destructured ?: return null
    return if (hour.toInt() < 24 && minute.toInt() < 60) "${hour.padStart(2, '0')}:$minute" else null
}

/** NEOSIA counts from Monday as 1; Sunday is 7 or 0. */
private fun JsonObject.weekday(name: String): Int? = amount(name)?.takeIf { it % 1.0 == 0.0 && it in 0.0..7.0 }?.let { it.toInt() % 7 }

/** By day, start and name; cancelled classes are left out. */
public fun classMeetings(data: NeosiaData): List<ClassMeeting> = data[NeosiaEndpoint.KRS].child("kartu_rencana_studi").rows("kelas_kuliahs")
    .filterNot { it.isCancelled() }
    .flatMap(::meetingsOf)
    .sortedWith(compareBy({ it.weekday }, { it.start }, { it.name }))

private fun meetingsOf(row: JsonObject): List<ClassMeeting> {
    val course = row.child("mata_kuliah")
    val name = course.words("nama_resmi") ?: course.words("nama_singkat") ?: return emptyList()
    return row.rows("jadwal_kuliahs").mapNotNull { slot ->
        val day = slot.weekday("day_of_week")
        val start = slot.clock("start_time")
        val end = slot.clock("end_time")
        if (day == null || start == null || end == null || end <= start) return@mapNotNull null
        val room = slot.child("ruang")
        ClassMeeting(
            code = course.words("kode"),
            name = name,
            shortName = course.words("nama_singkat"),
            className = row.words("nama"),
            credits = row.amount("sks"),
            weekday = day,
            start = start,
            end = end,
            room = room.words("nama") ?: room.words("kode"),
            lecturers = row.rows("dosens").mapNotNull { it.words("nama") },
        )
    }
}

/** A course of this semester's KRS, also one without a timetable. */
public data class EnrolledCourse(val key: String, val name: String, val credits: Double)

public fun enrolledCourses(data: NeosiaData): List<EnrolledCourse> = data[NeosiaEndpoint.KRS].child("kartu_rencana_studi").rows("kelas_kuliahs")
    .filterNot { it.isCancelled() }
    .mapNotNull { row ->
        val course = row.child("mata_kuliah")
        val name = course.words("nama_resmi") ?: course.words("nama_singkat") ?: return@mapNotNull null
        EnrolledCourse(linkKeyOf(course.words("kode"), name), name, row.amount("sks") ?: 0.0)
    }
    .distinctBy { it.key }

private const val COURSE_MAP_KEY = "${NEOSIA_DATA_PREFIX}courseMap"

/** What the student linked by hand: a class's [linkKey] to a SIKOLA course, or to null for "Tidak ada di SIKOLA". */
public suspend fun readCourseLinks(store: KeyValueStore): Map<String, Long?> = store.readJson<Map<String, Long?>>(COURSE_MAP_KEY).orEmpty()

public suspend fun setCourseLink(store: KeyValueStore, turn: StoreTurn, key: String, courseId: Long?): Unit = turn.run {
    store.writeJson(COURSE_MAP_KEY, readCourseLinks(store) + (key to courseId))
}

internal fun linkKeyOf(code: String?, name: String): String = code ?: "name:$name"
public val ClassMeeting.linkKey: String get() = linkKeyOf(code, name)

/**
 * The SIKOLA course of a class. The student's own choice wins. Classes A and B share a code, so the same letter comes
 * first, then a course in progress.
 */
internal fun linkedCourse(code: String?, name: String, className: String?, courses: List<CourseRecord>, links: Map<String, Long?>): CourseRecord? {
    val key = linkKeyOf(code, name)
    if (key in links) return links[key]?.let { id -> courses.firstOrNull { it.id == id } }
    if (code == null) return null
    val same = courses.filter { it.parsed.code == code }
    val letter = className?.trimSpace()?.uppercase()
    return same.firstOrNull { letter != null && it.parsed.classLetter == letter } ?: same.firstOrNull { it.inProgress } ?: same.firstOrNull()
}

/** A meeting under the name and colour the rest of Sulo uses. */
public data class LinkedMeeting(
    val meeting: ClassMeeting,
    val course: CourseRecord?,
    /** The student chose the course, or chose none. */
    val isChosen: Boolean,
    val displayName: String,
    /** What the class's name adds to it, such as "B" or "Kls. Informatika". */
    val classLabel: String?,
    /** 1 to 8, only for a course that is followed. */
    val color: Int?,
) {
    /** "Tidak ada di SIKOLA": no mark that it is not linked. */
    val isOptedOut: Boolean get() = isChosen && course == null
}

/** [names] orders names the way the reader's language does. */
public fun linkedMeetings(
    meetings: List<ClassMeeting>, courses: List<CourseRecord>, links: Map<String, Long?>, names: Comparator<String>,
): List<LinkedMeeting> {
    val followed = activeCourseIds(courses)
    val colors = assignCourseColors(courses.filter { it.id in followed }, names)
    return meetings.map { meeting ->
        val course = linkedCourse(meeting.code, meeting.name, meeting.className, courses, links)
        val name = displayNameOf(meeting, course)
        LinkedMeeting(
            meeting = meeting,
            course = course,
            isChosen = meeting.linkKey in links && (course != null || links[meeting.linkKey] == null),
            displayName = name,
            classLabel = classLabel(meeting.className, listOf(meeting.name, meeting.shortName, name)),
            color = course?.let { colors[it.id] },
        )
    }
}

internal fun displayNameOf(meeting: ClassMeeting, course: CourseRecord?): String =
    course?.let(::courseAlias) ?: toDisplayCase(meeting.shortName?.takeUnless { isCutOff(it, meeting.name) } ?: meeting.name)

/** One per class: most meet more than once a week. */
public fun distinctClasses(meetings: List<LinkedMeeting>): List<LinkedMeeting> = meetings.distinctBy { it.meeting.linkKey }

private fun isSeparator(char: Char) = isSpace(char) || char in "-–—:,()/"

/** A class name without the course's name in front of it; null when nothing is left. */
internal fun classLabel(className: String?, courseNames: List<String?>): String? {
    val whole = className?.collapseSpace() ?: return null
    val doubled = courseNames.filterNotNull().filter { it.trimSpace().isNotEmpty() }.sortedByDescending { it.length }
        .map { it.collapseSpace() }.firstOrNull { whole.startsWith(it, ignoreCase = true) }
    return whole.drop(doubled?.length ?: 0).trimStart { isSeparator(it) || it == '.' }.trimEnd(::isSeparator).ifEmpty { null }
}

private val gaps = Regex("""[\s.]+""")
private fun plain(name: String) = name.lowercase().replace(gaps, " ").trim()

/** The short name is only the start of the official one ("Kerja Lapang"); "PBO" is a name of its own. */
private fun isCutOff(short: String, name: String): Boolean = plain(short) != plain(name) && plain(name).startsWith(plain(short))
