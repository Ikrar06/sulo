package dev.ikrar.sulo.shared

/** The eight tiles of the settings sheet, in the order they are drawn. */
public enum class CourseColor { ORANGE, YELLOW, GREEN, TEAL, BLUE, PURPLE, PINK, RED }

/** One weekly class, as the campus writes it: a day and minutes of that day, never turned into another time zone. */
public data class ClassSlot(
    /** 0 is Monday. */
    val day: Int,
    val start: Int,
    val end: Int,
    val room: String = "",
)

public data class Course(
    val id: String,
    /** The name from SIKOLA. A task points at its course by this name. */
    val name: String,
    val code: String = "",
    /** The student's own, shorter name; empty: SIKOLA's. */
    val nickname: String = "",
    /** Null: Sulo picks one. */
    val color: CourseColor? = null,
    val followed: Boolean = true,
    /** From NEOSIA, so null for everyone who has not connected it. */
    val credits: Int? = null,
    val semester: Int? = null,
    val slots: List<ClassSlot> = emptyList(),
    val lecturer: String = "",
    val link: String = "",
    /** The newest week first. Null, here and below: not read yet. */
    val materials: List<MaterialWeek>? = null,
    val meetings: List<Meeting>? = null,
    /** When [meetings] was read. Only a reading from during the class can say that today's is missing. */
    val meetingsReadAt: Long? = null,
    /** As SIKOLA counts it. Only the lecturer's settings know what a late meeting is worth, so Sulo never works it out. */
    val attendancePercent: Int? = null,
    val grades: GradeBook? = null,
) {
    public val shownName: String get() = nickname.ifEmpty { name }
}

/** Each kind has its own sheet of paper. */
public enum class FileKind { PDF, SLIDES, SPREADSHEET, DOCUMENT, PICTURE, OTHER, LINK, QUIZ }

public data class Material(
    val id: String,
    val name: String,
    /** By the name's extension unless SIKOLA says it is a link or a quiz. */
    val kind: FileKind = fileKindOf(name),
    val bytes: Long? = null,
    val saved: Boolean = false,
    val link: String = "",
    /** A quiz has a title and a deadline here, never its questions. */
    val dueAt: Long? = null,
)

/** [fresh]: something in it came since the course was last opened. */
public data class MaterialWeek(val title: String, val materials: List<Material>, val fresh: Boolean = false)

/** Read from SIKOLA's status code. [UNKNOWN] shows SIKOLA's own words, so nobody is told something Sulo guessed. */
public enum class MeetingStatus { PRESENT, LATE, EXCUSED, ABSENT, UNKNOWN, NOT_YET }

public data class Meeting(
    val id: String,
    val number: Int,
    val at: Long,
    val status: MeetingStatus,
    /** What SIKOLA calls the status. */
    val words: String = "",
    val remark: String = "",
    /** SIKOLA's own words for the date, where Sulo could not read it: then [at] only gives the order. */
    val written: String = "",
)

public data class GradeItem(
    val name: String,
    /** As written on SIKOLA; null: none yet. */
    val grade: String?,
    val gradedAt: Long? = null,
    /** Null: nothing to hand in, or not known. */
    val handedIn: Boolean? = null,
)

public data class GradeBook(val items: List<GradeItem>, val readAt: Long)

/** The way to a file on SIKOLA. Each call follows a tap of the student's own. False: it is not on the phone. */
public fun interface MaterialGate {
    public suspend fun save(courseId: String, materialId: String): Boolean
}

private val KINDS = mapOf(
    FileKind.PDF to setOf(".pdf"),
    FileKind.SLIDES to setOf(".ppt", ".pptx", ".pps", ".ppsx", ".odp", ".key"),
    FileKind.SPREADSHEET to setOf(".xls", ".xlsx", ".csv", ".ods"),
    FileKind.DOCUMENT to setOf(".doc", ".docx", ".odt", ".rtf", ".txt"),
    FileKind.PICTURE to setOf(".jpg", ".jpeg", ".png", ".gif", ".webp", ".heic", ".svg"),
)

internal fun fileKindOf(name: String): FileKind {
    val extension = extensionOf(name)
    return KINDS.entries.firstOrNull { extension in it.value }?.key ?: FileKind.OTHER
}
