package dev.ikrar.sulo.core.check

import dev.ikrar.sulo.core.moodle.CourseUpdate
import kotlinx.serialization.Serializable

/** How far one course was looked at. */
@Serializable
internal data class CourseMark(
    /** SIKOLA's own time of the last look. */
    val askedAt: Long,
    /** The marks of change known at that look, as [CourseUpdate.key]. */
    val seen: List<String> = emptyList(),
    /** SIKOLA did not give this course's grades. */
    val gradesFailedAt: Long? = null,
)

@Serializable
internal data class CheckNotes(
    /** When everything was last compared. */
    val fullAt: Long? = null,
    /** By course id. */
    val courses: Map<String, CourseMark> = emptyMap(),
)

/** Asked again a little back in time, so nothing is lost that SIKOLA was just writing down. */
private const val OVERLAP_SEC = 600L

internal val CourseMark.askSince: Long get() = maxOf(0L, askedAt - OVERLAP_SEC)

/** Away this much longer than the others: the student stopped following it for a while. */
private const val AWAY_SEC = 7 * 86_400L

/** Followed again after a while: all of its old changes at once would be no news, so it starts over in silence. */
internal fun CheckNotes.returning(courseIds: List<Long>): Set<Long> {
    val newest = courses.values.maxOfOrNull { it.askedAt } ?: return emptySet()
    return courseIds.filter { id -> courses[id.toString()]?.let { newest - it.askedAt > AWAY_SEC } == true }.toSet()
}

/** What of a course has to be read. */
internal data class Moved(
    val contents: Boolean,
    val grades: Boolean,
    /** Assignments where the student's own hand-in moved, by whoever, by cmId. */
    val handIns: Set<Long> = emptySet(),
    /** Forums with something new in them, by cmId. */
    val discussions: Set<Long> = emptySet(),
    /** What counts as done or not done since, by cmId. */
    val completed: Set<Long> = emptySet(),
)

/** They name the grade without a time, so one given twice looks the same: always read again. */
private val GRADES = setOf("gradeitems", "grades", "outcomes")

/** What the student did, or others wrote: nothing in the course's own list changes with it. */
private val NOT_THE_COURSE = setOf(
    "completion", "submissions", "usersubmissions", "usergrades", "comments", "ratings", "discussions",
    "attempts", "questions", "userattempts", "userquestions", "entries", "answers", "userresponses",
)

/** A name that is not known here counts as a change of the course: reading once too often loses nothing. */
internal fun movedSince(mark: CourseMark, updates: List<CourseUpdate>): Moved {
    val fresh = updates.filter { it.key !in mark.seen }
    return Moved(
        contents = fresh.any { it.name !in GRADES && it.name !in NOT_THE_COURSE },
        grades = updates.any { it.name in GRADES },
        // Without a time either.
        handIns = updates.filter { it.name == "submissions" }.map { it.cmId }.toSet(),
        completed = updates.filter { it.name == "completion" }.map { it.cmId }.toSet(),
        discussions = updates.filter { it.name == "discussions" }.map { it.cmId }.toSet(),
    )
}
