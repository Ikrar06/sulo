package dev.ikrar.sulo.core.presensi

import dev.ikrar.sulo.core.courses.courseAlias
import dev.ikrar.sulo.core.model.CourseRecord
import dev.ikrar.sulo.core.net.roundHalfUp
import dev.ikrar.sulo.core.text.trimSpace
import dev.ikrar.sulo.core.time.localDateKey
import kotlin.math.abs

private fun oneDecimal(value: Double): Double = roundHalfUp(value * 10) / 10.0

/** Null while no session with points was held. */
private val RecapRow.heldPoints: Points? get() = points?.takeIf { it.max > 0 }
private val RecapRow.shownPercent: Double? get() = percent ?: heldPoints?.let { it.got / it.max * 100 }

/** Points over all courses together, one decimal; null without any. */
public fun averagePercent(rows: List<RecapRow>): Double? {
    val points = rows.mapNotNull { it.heldPoints }
    val most = points.sumOf { it.max }
    return if (most > 0) roundHalfUp(points.sumOf { it.got } / most * 1000) / 10.0 else null
}

public data class LowestCourse(val courseId: Long, val percent: Double)

/** Only when it is below the average. */
public fun lowestBelowAverage(rows: List<RecapRow>): LowestCourse? {
    val average = averagePercent(rows) ?: return null
    var lowest: LowestCourse? = null
    for (row in rows) {
        val percent = row.shownPercent
        if (percent == null || row.taken == 0) continue
        if (lowest == null || percent < lowest.percent) lowest = LowestCourse(row.courseId, oneDecimal(percent))
    }
    return lowest?.takeIf { it.percent < average }
}

/** Whether courses differ at all. Only then is a lowest one worth a line. */
public fun hasAttendanceSpread(rows: List<RecapRow>): Boolean =
    rows.filter { it.taken > 0 }.mapNotNull { it.shownPercent }.map(::oneDecimal).distinct().size > 1

public data class AttendanceSummary(val average: Double, /** By the name the user sees. */ val lowestName: String?, val lowestPercent: Double?)

public fun attendanceSummary(rows: List<RecapRow>, courses: List<CourseRecord>): AttendanceSummary? {
    val average = averagePercent(rows) ?: return null
    val lowest = lowestBelowAverage(rows)
    val course = courses.firstOrNull { it.id == lowest?.courseId }
    return AttendanceSummary(average, course?.let(::courseAlias), lowest?.percent.takeIf { course != null })
}

public enum class CourseAttendance {
    /** The recap was never read. Not the same as "no attendance". */
    NOT_FETCHED,

    /** Not in the recap: this course has no attendance in SIKOLA. */
    NO_MODULE,
    NO_SESSIONS,
    NUMBERS,
}

public fun courseAttendance(row: RecapRow?, isRecapFetched: Boolean): CourseAttendance = when {
    !isRecapFetched -> CourseAttendance.NOT_FETCHED
    row == null -> CourseAttendance.NO_MODULE
    row.taken == 0 -> CourseAttendance.NO_SESSIONS
    else -> CourseAttendance.NUMBERS
}

/**
 * After "Pindai presensi", once the course's sessions were read again: today's session nearest to now that has a
 * status. Null means only that SIKOLA does not show one yet, never that it failed.
 */
public fun recordedToday(sessions: List<SessionRow>, now: Long, timeZone: String): SessionRow? {
    val today = localDateKey(now, timeZone)
    return sessions.filter { it.status != AttendanceStatus.UNKNOWN && it.at != null && localDateKey(it.at, timeZone) == today }
        .minByOrNull { abs((it.at ?: 0L) - now) }
}

private val SELF_RECORDED = Regex("self[- ]?recorded[.]?", RegexOption.IGNORE_CASE)

/** SIKOLA's own remark, which the app says in its language. Every other remark is the lecturer's, shown as written. */
public fun isSelfRecorded(remarks: String): Boolean = SELF_RECORDED.matches(remarks.trimSpace())
