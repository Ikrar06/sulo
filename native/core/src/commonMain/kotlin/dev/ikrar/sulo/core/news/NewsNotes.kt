package dev.ikrar.sulo.core.news

import dev.ikrar.sulo.core.model.ForumSetup
import kotlinx.serialization.Serializable

/** What was known of one grade. Only to compare with: it is never shown, told or exported. */
@Serializable
internal data class GradeNote(
    /** Null while there is none to see. */
    val raw: Double? = null,
    val hasComment: Boolean = false,
    /** When it was first seen like this. */
    val at: Long,
)

/** An assignment one student hands in for the whole group. */
@Serializable
internal data class GroupWork(
    val courseId: Long,
    /** The student can tick it off by hand, which takes it off the calendar too. */
    val hasOwnTick: Boolean = false,
)

/** What later checks compare with. A course or thing that is not in here has never been looked at. */
@Serializable
internal data class NewsNotes(
    /** By course id, then by the grade book's own id. */
    val grades: Map<String, Map<String, GradeNote>> = emptyMap(),
    /** By cmId. */
    val groupWork: Map<String, GroupWork> = emptyMap(),
    /** By cmId. */
    val forums: Map<String, ForumSetup> = emptyMap(),
    /** The newest announcement seen, by the forum's cmId. */
    val announcements: Map<String, Long> = emptyMap(),
) {
    /** As if these courses were never looked at. */
    fun without(courseIds: Set<Long>): NewsNotes {
        if (courseIds.isEmpty()) return this
        val gone = forums.filterValues { it.courseId in courseIds }.keys
        return copy(
            grades = grades.filterKeys { it.toLong() !in courseIds },
            groupWork = groupWork.filterValues { it.courseId !in courseIds },
            forums = forums - gone,
            announcements = announcements - gone,
        )
    }
}
