package dev.ikrar.sulo.core.sync

import dev.ikrar.sulo.core.radar.RadarPlan
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.request.MoodleCall
import dev.ikrar.sulo.core.request.MoodleCalls
import dev.ikrar.sulo.core.request.Quota

/** One sync is one request. The session and the calendar are always in it; the rest is what is due. */
internal class BatchPlan(now: Long, val withCourseList: Boolean, /** Null while no account is known. */ val radar: RadarPlan?) {
    private val head: List<MoodleCall> = listOf(MoodleCalls.sessionTimeRemaining(), MoodleCalls.calendarActionEvents(now)) +
        if (withCourseList) listOf(MoodleCalls.enrolledCourses(), MoodleCalls.enrolledCourses(inProgressOnly = true)) else emptyList()

    val calls: List<MoodleCall> = head + radar?.calls.orEmpty()

    /** Where the radar's answers begin. */
    val radarStart: Int = head.size
}

private fun Quota.isBelow(posts: Int, calls: Int): Boolean = this.posts < posts || this.calls < calls

/** Near the day's end of the budget the optional parts go: structures first, then the course list, then the news. */
internal fun planBatch(now: Long, isCourseListDue: Boolean, isCourseListMissing: Boolean, radar: RadarPlan?, left: Quota): BatchPlan {
    val dropsStructures = left.isBelow(Limits.QUOTA_LOW_POSTS, Limits.QUOTA_LOW_CALLS)
    val dropsList = left.isBelow(Limits.QUOTA_LOWER_POSTS, Limits.QUOTA_LOWER_CALLS)
    val dropsNews = left.isBelow(Limits.QUOTA_LOWEST_POSTS, Limits.QUOTA_LOWEST_CALLS)
    val rest = radar?.copy(
        courseIds = if (dropsStructures) emptyList() else radar.courseIds,
        withNotifications = radar.withNotifications && !dropsNews,
    )
    // Without any list yet there is nothing to show, so that one is never dropped.
    return BatchPlan(now, isCourseListMissing || isCourseListDue && !dropsList, rest)
}
