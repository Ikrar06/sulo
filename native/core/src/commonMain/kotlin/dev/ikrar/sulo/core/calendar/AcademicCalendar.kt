package dev.ikrar.sulo.core.calendar

/** One study year of the campus calendar, from the file Sulo publishes. Days are written YYYY-MM-DD. */
public data class AcademicCalendar(
    /** "2026/2027". */
    val year: String,
    val revision: Long,
    /** After this day the file says nothing any more. */
    val validUntil: String,
    /** The day the dates were last compared with the decree. */
    val verifiedOn: String,
    /** The decree the dates come from. */
    val decree: String,
    val pdfUrl: String,
    val pageUrl: String,
    val events: List<AcademicEvent>,
    /** National holidays and joint leave. */
    val holidays: List<Holiday>,
    /** Null while the campus has not published the weeks. */
    val firstSemester: TeachingWeeks?,
    val secondSemester: TeachingWeeks?,
) {
    internal val startYear: Int get() = year.substring(0, 4).toInt()

    public fun isOutOfDate(today: String): Boolean = today > validUntil

    /** A download replaces this one only for a newer study year, or a higher revision of the same. */
    internal fun isReplacedBy(incoming: AcademicCalendar): Boolean =
        incoming.startYear > startYear || incoming.startYear == startYear && incoming.revision > revision
}

public data class Holiday(
    val id: String, val name: String, val start: String, val end: String,
    /** "Cuti bersama", not a national holiday itself. */
    val isJointLeave: Boolean = false,
)

/** The numbered weeks of one semester. They are listed, never counted from a date: a holiday may shift them. */
public data class TeachingWeeks(
    val weeks: List<TeachingWeek>,
    val skipped: List<SkippedWeek>,
    val utsWeek: Int?,
    val uasWeek: Int?,
)

public data class TeachingWeek(val number: Int, val monday: String)

public data class SkippedWeek(val monday: String, val reason: String)
