package dev.ikrar.sulo.core.presensi

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** "12 / 14" as SIKOLA shows it. */
@Serializable
public data class Points(val got: Double, val max: Double)

/** One course in the recap of all courses. */
@Serializable
public data class RecapRow(
    val courseId: Long,
    /** The course's attendance activity. */
    val cmid: Long,
    /** Sessions already held. */
    val taken: Int,
    val points: Points?,
    /** 0 to 100; null while nothing was held. */
    val percent: Double?,
)

@Serializable
public enum class AttendanceStatus {
    @SerialName("present") PRESENT,
    @SerialName("late") LATE,
    @SerialName("excused") EXCUSED,
    @SerialName("absent") ABSENT,

    /** A word Sulo does not know: the screen shows it as written. */
    @SerialName("unknown") UNKNOWN,
}

@Serializable
public data class SessionRow(
    val dateText: String,
    val timeText: String,
    /** Null when the date and time could not be read. */
    val at: Long?,
    val description: String,
    val status: AttendanceStatus,
    val statusText: String,
    val points: Points?,
    /** Free text of the lecturer; hidden in privacy mode. */
    val remarks: String,
)

@Serializable
public data class Recap(val fetchedAt: Long, val rows: List<RecapRow>)

@Serializable
public data class CourseSessions(val fetchedAt: Long, val sessions: List<SessionRow>)

/** How the last request went, in codes, for the diagnosis. */
@Serializable
public data class AttendanceNote(
    val at: Long,
    val status: String,
    val reason: String? = null,
    /** Where the attendance activity was found: "snapshot", "known" or "probe". */
    val via: String? = null,
    val probes: Int? = null,
)

/** Everything kept about attendance, of followed courses only. */
@Serializable
public data class AttendanceData(
    val recap: Recap?,
    /** By attendance activity. */
    val details: Map<String, CourseSessions>,
    val lastRequestAt: Long?,
    val detailRequestAt: Map<String, Long>? = null,
    /** The last answer had another shape. */
    val unknownShapeAt: Long?,
    /** Attendance activities seen before, newest first. Any one of them opens the recap of all courses. */
    val knownCmids: List<Long>? = null,
    val lastOutcome: AttendanceNote? = null,
)

internal val NO_ATTENDANCE_DATA =
    AttendanceData(recap = null, details = emptyMap(), lastRequestAt = null, unknownShapeAt = null, knownCmids = emptyList())
