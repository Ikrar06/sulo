package dev.ikrar.sulo.core.courses

import dev.ikrar.sulo.core.model.ActiveReason
import dev.ikrar.sulo.core.model.CourseRecord
import dev.ikrar.sulo.core.moodle.EnrolledCourse

public const val ACTIVE_THRESHOLD: Int = 4

private const val DAY = 86_400L

private fun weight(reason: ActiveReason): Int = when (reason) {
    ActiveReason.IN_PROGRESS -> 4
    ActiveReason.END_DATE_FUTURE -> 2
    ActiveReason.UPCOMING_EVENTS -> 2
    ActiveReason.PAST -> -3
    ActiveReason.ENDED_LONG_AGO -> -4
}

/** A course's score is the sum of what these reasons weigh. */
private fun reasonsFor(inProgress: Boolean, past: Boolean, enddate: Long, hasUpcomingEvents: Boolean, now: Long): List<ActiveReason> =
    listOfNotNull(
        ActiveReason.IN_PROGRESS.takeIf { inProgress },
        ActiveReason.END_DATE_FUTURE.takeIf { enddate > now },
        ActiveReason.UPCOMING_EVENTS.takeIf { hasUpcomingEvents },
        ActiveReason.PAST.takeIf { past },
        ActiveReason.ENDED_LONG_AGO.takeIf { enddate > 0 && enddate < now - 30 * DAY },
    )

internal fun CourseRecord.scored(hasUpcomingEvents: Boolean, now: Long): CourseRecord {
    val reasons = reasonsFor(inProgress, past, enddate, hasUpcomingEvents, now)
    return copy(activeScore = reasons.sumOf(::weight), activeReasons = reasons)
}

/** The user's own choice always wins over the score. */
public fun isCourseActive(course: CourseRecord): Boolean = course.activePin ?: (course.activeScore >= ACTIVE_THRESHOLD)

public fun activeCourseIds(courses: List<CourseRecord>): Set<Long> = courses.filter(::isCourseActive).map { it.id }.toSet()

/**
 * The records for a fresh course list, with the user's names, colors and choices kept. SIKOLA is asked for "all" and
 * for "in progress" in one batch; what is in neither state and ended before now is past.
 */
internal fun buildCourses(
    all: List<EnrolledCourse>,
    inProgressIds: Set<Long>,
    upcomingCourseIds: Set<Long>,
    previous: List<CourseRecord>,
    now: Long,
): List<CourseRecord> {
    val known = previous.associateBy { it.id }
    return all.map { course ->
        val before = known[course.id]
        val inProgress = course.id in inProgressIds
        CourseRecord(
            id = course.id,
            fullname = course.fullName,
            shortname = course.shortName,
            startdate = course.startsAt,
            enddate = course.endsAt,
            parsed = parseCourseName(course.fullName),
            inProgress = inProgress,
            past = !inProgress && course.endsAt > 0 && course.endsAt < now,
            activeScore = 0,
            activeReasons = emptyList(),
            activePin = before?.activePin,
            alias = before?.alias,
            color = before?.color,
        ).scored(course.id in upcomingCourseIds, now)
    }
}

/** Courses in progress that the user has not seen when they last confirmed their list. */
public fun newInProgressIds(current: List<CourseRecord>, confirmed: List<Long>): List<Long> =
    current.filter { it.inProgress && it.id !in confirmed }.map { it.id }
