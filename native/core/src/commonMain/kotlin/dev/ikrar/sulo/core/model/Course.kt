package dev.ikrar.sulo.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
public data class ParsedCourseName(
    /** Without class letter, program and code; the full name when nothing matched. */
    val name: String,
    val classLetter: String?,
    val program: String?,
    val code: String?,
    val matched: Boolean,
)

@Serializable
public enum class ActiveReason {
    @SerialName("inprogress") IN_PROGRESS,
    @SerialName("enddate_future") END_DATE_FUTURE,
    @SerialName("upcoming_events") UPCOMING_EVENTS,
    @SerialName("past") PAST,
    @SerialName("ended_long_ago") ENDED_LONG_AGO,
}

@Serializable
public data class CourseRecord(
    val id: Long,
    val fullname: String,
    val shortname: String,
    val startdate: Long,
    /** 0 when not set. */
    val enddate: Long,
    val parsed: ParsedCourseName,
    val inProgress: Boolean,
    val past: Boolean,
    val activeScore: Int,
    val activeReasons: List<ActiveReason>,
    /** The user's own choice; null means "follow the score". */
    val activePin: Boolean?,
    val alias: String?,
    /** "course-1" to "course-8" when the user chose one; null means automatic. */
    val color: String?,
)
