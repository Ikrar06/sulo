package dev.ikrar.sulo.core.radar

import dev.ikrar.sulo.core.model.RadarMeta
import dev.ikrar.sulo.core.model.Task
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.request.MoodleCall
import dev.ikrar.sulo.core.request.MoodleCalls

private const val HOUR = 3600L
private const val DAY = 24 * HOUR
private const val STATE_MIN_GAP_H = 6

/** A deadline this near lets its course go first. */
private const val SOON_DAYS = 7

/** A course this user may not open is left alone this long, and after [ACCESS_FLAG_AFTER] times a week. */
private const val ACCESS_SKIP_H = 24
private const val ACCESS_SKIP_WEEK_H = 7 * 24
internal const val ACCESS_FLAG_AFTER = 3

/** How much of the radar a sync carries. */
internal enum class RadarMode {
    /** Every followed course, for the user's own refresh. */
    FULL,

    /** A few courses in turns. */
    NORMAL,

    /** No course structures, once the day's soft limit is passed. */
    SAVER,
}

/** The radar's part of a batch: notifications first, then one course structure per id, in this order. */
internal data class RadarPlan(
    val userId: Long,
    val courseIds: List<Long>,
    val withNotifications: Boolean,
    val notificationsLimit: Int,
) {
    val calls: List<MoodleCall>
        get() = listOfNotNull(MoodleCalls.popupNotifications(userId, notificationsLimit).takeIf { withNotifications }) +
            courseIds.map(MoodleCalls::courseState)
}

private fun notificationsDue(radar: RadarMeta, now: Long): Boolean {
    val at = radar.notificationsFetchedAt ?: return true
    return now - at >= (Limits.TASKS_TTL_MIN - Limits.TTL_TOLERANCE_MIN) * 60
}

internal fun coursesDueSoon(tasks: List<Task>, now: Long): Set<Long> =
    tasks.filter { it.missingSince == null && it.dueAt != null && it.dueAt in now..now + SOON_DAYS * DAY }.map { it.courseId }.toSet()

/** SIKOLA said not long ago that this user may not open the course. */
internal fun isLeftAlone(radar: RadarMeta, courseId: Long, now: Long): Boolean {
    val access = radar.courseAccess?.get(courseId.toString()) ?: return false
    val skipH = if (access.failures >= ACCESS_FLAG_AFTER) ACCESS_SKIP_WEEK_H else ACCESS_SKIP_H
    return now - access.lastFailedAt < skipH * HOUR
}

/** The courses to look at: those with a deadline soon first, then the ones not looked at for longest. */
internal fun pickCourses(active: Set<Long>, radar: RadarMeta, soon: Set<Long>, mode: RadarMode, now: Long): List<Long> {
    if (mode == RadarMode.SAVER) return emptyList()
    fun checkedAt(id: Long) = radar.stateCheckedAt[id.toString()]
    fun isDue(id: Long): Boolean {
        if (isLeftAlone(radar, id, now)) return false
        val at = checkedAt(id)
        return mode == RadarMode.FULL || at == null || now - at >= STATE_MIN_GAP_H * HOUR
    }
    val order = compareBy<Long>({ it !in soon }, { checkedAt(it) ?: -1L }, { it })
    val most = if (mode == RadarMode.FULL) Limits.MAX_STATE_CALLS_PER_BATCH else Limits.RADAR_AUTO_MAX
    return active.filter(::isDue).sortedWith(order).take(most)
}

/** [alwaysNews]: a light check exists to find news, so it asks for notifications every time. */
internal fun planRadar(userId: Long, active: Set<Long>, radar: RadarMeta, tasks: List<Task>, mode: RadarMode, alwaysNews: Boolean, now: Long): RadarPlan {
    val wide = radar.notificationsLastId == null || radar.notificationsWide == true
    return RadarPlan(
        userId,
        pickCourses(active, radar, coursesDueSoon(tasks, now), mode, now),
        withNotifications = alwaysNews || notificationsDue(radar, now),
        notificationsLimit = if (wide) Limits.NOTIFICATIONS_LIMIT else Limits.NOTIFICATIONS_LIMIT_SMALL,
    )
}
