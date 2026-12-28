package dev.ikrar.sulo.shared

/** [NONE_YET]: no followed course, whether or not there are others. */
public enum class CoursesShow { LOADING, LIST, NONE_YET }

/** What one part of a course page holds. [OFF]: switched off from afar for now. [FAILED]: never read, and not just now either. */
public enum class PartShows { LOADING, READY, EMPTY, OFF, FAILED }

public enum class CourseTab { MATERIALS, TASKS, ATTENDANCE, GRADES }

public data class CourseRow(
    val id: String,
    val name: String,
    val initials: String,
    val color: CourseColor,
    val line: String,
    val fresh: Boolean,
    /** Null: no ring at all, which is not the same as 0. */
    val percent: Int?,
)

public data class OtherCourse(val id: String, val name: String, val initials: String, val line: String, val followed: Boolean)

/** Asked before a large file, because it may be on mobile data. */
public data class SaveQuestion(val title: String, val hint: String)

public data class CourseListState(
    val shows: CoursesShow = CoursesShow.LOADING,
    /** "6 mata kuliah, 18 SKS" */
    val count: String = "",
    val rows: List<CourseRow> = emptyList(),
    /** "4 mata kuliah lain tidak dipantau"; empty when there is none. */
    val othersLabel: String = "",
    val others: List<OtherCourse> = emptyList(),
    /** Whether an empty list has anything to choose from. */
    val canChoose: Boolean = false,
    /** `mobile.attendanceScan.enabled` from Sulo's public data. */
    val scanOn: Boolean = false,
    val refreshing: Boolean = false,
    val notice: String = "",
    val question: SaveQuestion? = null,
    /** One higher with every change, for the same reason as [TaskListState.revision]. */
    val revision: Int = 0,
)

/** What stands at the end of a file's row. */
public enum class FileEnd {
    SAVE,
    /** Being saved; the button stops it. */
    CANCEL,
    /** Another file is being saved first. */
    WAIT,
    SAVED,
    /** A link or a quiz: opened where it lives. */
    OPEN_PAGE,
}

public data class CourseFile(val id: String, val name: String, val line: String, val kind: FileKind, val end: FileEnd, val link: String)

public data class CourseWeek(val title: String, val fresh: Boolean, val files: List<CourseFile>)

public data class LegendItem(val status: MeetingStatus, val label: String)

public data class MeetingRow(val id: String, val title: String, val line: String, val remark: String, val label: String, val status: MeetingStatus)

public data class Attendance(
    val heading: String,
    val count: String,
    /** The oldest meeting first. */
    val pieces: List<MeetingStatus>,
    val legend: List<LegendItem>,
    /** The newest first, today's unrecorded one included. */
    val meetings: List<MeetingRow>,
)

/** [grade] is empty when there is none; the screens keep it covered until the student asks. */
public data class GradeRow(val name: String, val line: String, val grade: String)

public data class CourseGrades(val count: String, val rows: List<GradeRow>, val source: String)

public data class CourseTaskRow(
    val id: String,
    val name: String,
    val line: String,
    val end: String,
    val urgency: Urgency,
    val done: Boolean,
    val graded: Boolean,
)

public data class CourseTasks(
    val shows: PartShows,
    val open: List<CourseTaskRow>,
    val done: List<CourseTaskRow>,
    val openCount: String,
    val doneCount: String,
)

public data class CourseDetail(
    val id: String,
    val name: String,
    val line: String,
    val lecturer: String,
    val link: String,
    val materialsShow: PartShows,
    val weeks: List<CourseWeek>,
    val attendanceShows: PartShows,
    val attendance: Attendance?,
    val gradesShow: PartShows,
    val grades: CourseGrades?,
)

/** What the settings sheet starts with. */
public data class CourseSettings(
    val id: String,
    val nickname: String,
    /** SIKOLA's own name, shown while there is no nickname and kept in sight when there is one. */
    val name: String,
    val color: CourseColor?,
    val followed: Boolean,
    val link: String,
)
