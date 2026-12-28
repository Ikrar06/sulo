package dev.ikrar.sulo.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Raised when the snapshot's meaning changes: the next check is then a silent baseline. */
public const val PARSER_VERSION: Int = 1

@Serializable
public data class SnapshotItem(
    val cmId: Long,
    /** Module code, not `modname`, which is translated. */
    val module: String,
    val name: String,
    val sectionId: Long,
    /** The section's name as SIKOLA shows it, often its week. Kept since 2.0.0. */
    val section: String? = null,
    val visible: Boolean,
    /** False when access restrictions hide it from this user. */
    val uservisible: Boolean,
    val url: String?,
    val firstSeenAt: Long,
    /** Consecutive checks in which this item was absent. */
    val missCount: Int,
)

@Serializable
public data class CourseSnapshot(
    val userId: Long,
    val courseId: Long,
    val fetchedAt: Long,
    val parserVersion: Int,
    /** Keyed by cmId. JavaScript walks such keys in rising order, so sort before anything that depends on order. */
    val items: Map<String, SnapshotItem>,
)

/** A Moodle notification reduced to the fields Sulo may keep. */
@Serializable
public data class KeptNotification(
    val id: Long,
    val subject: String,
    val component: String,
    val eventtype: String,
    val timecreated: Long,
    val read: Boolean,
    /** SIKOLA only, a known path, id parameters only; else null. */
    val contexturl: String?,
)

@Serializable
public enum class ChangeKind {
    @SerialName("added") ADDED,
    @SerialName("removed") REMOVED,
    @SerialName("renamed") RENAMED,
    @SerialName("hidden") HIDDEN,
    @SerialName("shown") SHOWN,
    @SerialName("due_changed") DUE_CHANGED,
    @SerialName("task_added") TASK_ADDED,

    /** What the lecturer wrote about an assignment, or a file with it, is not the same any more. */
    @SerialName("task_text") TASK_TEXT,
    @SerialName("grade_feedback") GRADE_FEEDBACK,
    @SerialName("forum") FORUM,
    @SerialName("neosia_grade") NEOSIA_GRADE,

    /** The first grade for something the lecturer shows. Never the grade itself. */
    @SerialName("grade") GRADE,
    @SerialName("grade_changed") GRADE_CHANGED,

    /** The lecturer wrote a comment. Never what it says. */
    @SerialName("comment") COMMENT,

    /** Given back to be handed in again. */
    @SerialName("returned") RETURNED,

    /** Someone of the group handed it in. Never who. */
    @SerialName("group_handed_in") GROUP_HANDED_IN,
    @SerialName("announcement") ANNOUNCEMENT,
    @SerialName("other_notification") OTHER_NOTIFICATION,

    /** A meeting was recorded and brought no points. Never "absent": leave may bring none either. */
    @SerialName("no_points") NO_POINTS,

    /** A date of the academic calendar that matters to students moved. */
    @SerialName("calendar_moved") CALENDAR_MOVED,

    /** The day, hours or room of a class changed in NEOSIA, within one semester. */
    @SerialName("schedule_changed") SCHEDULE_CHANGED,
    @SerialName("krs_approved") KRS_APPROVED,

    /** SIPAKAMASE names another status for an activity. */
    @SerialName("activity_status") ACTIVITY_STATUS,

    /** SIPAKAMASE lists an activity it did not list before; who added it is not known. */
    @SerialName("activity_new") ACTIVITY_NEW,
    @SerialName("activity_companion") ACTIVITY_COMPANION,

    /** There is a score now; Sulo never reads which. */
    @SerialName("activity_scored") ACTIVITY_SCORED,

    /** A passed MKPK course is in NEOSIA now. */
    @SerialName("course_in_neosia") COURSE_IN_NEOSIA,
}
