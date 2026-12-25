package dev.ikrar.sulo.core.watch

import dev.ikrar.sulo.core.account.isAccountPending
import dev.ikrar.sulo.core.courses.activeCourseIds
import dev.ikrar.sulo.core.courses.courseAlias
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.prefs.readPrefs
import dev.ikrar.sulo.core.radar.NewsCategory
import dev.ikrar.sulo.core.radar.allows
import dev.ikrar.sulo.core.radar.isNewActivity
import dev.ikrar.sulo.core.remote.androidRelease
import dev.ikrar.sulo.core.remote.keepAliveOf
import dev.ikrar.sulo.core.remote.readRemoteConfig
import dev.ikrar.sulo.core.request.MoodleCall
import dev.ikrar.sulo.core.request.MoodleCalls
import dev.ikrar.sulo.core.sipakamase.KeepPlan
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import kotlinx.serialization.Serializable

/** An older plan is not followed any more: the worker stays silent until the app is opened. */
private const val PLAN_STALE_SEC = 48 * 3600L

@Serializable
public data class KnownTask(val eventId: Long, val dueAt: Long?, val cmId: Long?)

/** What the app knew when it wrote the plan. Only what is not in here is news. */
@Serializable
public data class WatchBaseline(
    /** False before the first calendar answer: no news about tasks. */
    val tasksReady: Boolean,
    val tasks: List<KnownTask>,
    /** Null before the first notifications answer: no news from them. */
    val notificationLastId: Long?,
    /** Known activities by course id, only for courses looked at before. */
    val courseCms: Map<String, List<Long>>,
    /** Told as new material already. */
    val announcedCms: List<Long>,
)

/** The config as the app last read it, for a worker that has not read it itself yet. */
@Serializable
public data class PlanConfig(val config: WorkerConfig?, val okAt: Long, val readAt: Long)

@Serializable
public data class PlanQuiet(val enabled: Boolean, val startMin: Int, val endMin: Int)

@Serializable
public data class PlanRadar(/** Checked longest ago first. */ val courseIds: List<Long>)

/** Everything one background check needs, written whenever the app is open. */
@Serializable
public data class WatchPlan(
    val writtenAt: Long,
    val userId: Long,
    /** The user's switch, and a connected session. The remote switches are not in it: the worker reads them itself. */
    val enabled: Boolean,
    val remote: PlanConfig,
    val radar: PlanRadar,
    val baseline: WatchBaseline,
    /** The kinds of news that may notify, by [NewsCategory] in small letters. */
    val notify: Map<String, Boolean>,
    val quiet: PlanQuiet,
    /** By course id. */
    val courseNames: Map<String, String>,
    /** SIPAKAMASE's session, kept in the same wake-up; null when there is nothing to keep. */
    val sipakamase: KeepPlan? = null,
)

public fun isPlanStale(plan: WatchPlan, now: Long): Boolean = now - plan.writtenAt > PLAN_STALE_SEC

/** [keep] from readKeepPlan. Null without an account, or while another one waits for the user's answer: then nothing may run. */
public suspend fun readWatchPlan(store: KeyValueStore, now: Long, isSwitchedOn: Boolean, isConnected: Boolean, keep: KeepPlan? = null): WatchPlan? {
    val userId = currentUser(store) ?: return null
    if (isAccountPending(store)) return null
    val courses = readUser(store, userId, UserKeys.courses)
    val active = activeCourseIds(courses)
    val prefs = readPrefs(store)
    val checkedAt = readUser(store, userId, UserKeys.radar).stateCheckedAt
    return WatchPlan(
        now, userId, enabled = isSwitchedOn && isConnected, planConfig(store),
        PlanRadar(active.sortedBy { checkedAt[it.toString()] ?: 0L }),
        baseline(store, userId, active),
        NewsCategory.entries.associate { it.name.lowercase() to prefs.news.allows(it) },
        PlanQuiet(prefs.reminders.quiet.enabled, prefs.reminders.quiet.startMin, prefs.reminders.quiet.endMin),
        courses.associate { it.id.toString() to courseAlias(it) },
        keep,
    )
}

private suspend fun planConfig(store: KeyValueStore): PlanConfig {
    val config = readRemoteConfig(store)
    val okAt = config.okAt ?: 0L
    val least = androidRelease(config)?.minVersionCode?.takeIf { it > 0 }
    return PlanConfig(WorkerConfig(config.enabled, keepAliveOf(config), least).takeIf { okAt > 0 }, okAt, config.fetchedAt)
}

private suspend fun baseline(store: KeyValueStore, userId: Long, active: Set<Long>): WatchBaseline {
    val radar = readUser(store, userId, UserKeys.radar)
    val snapshots = readUser(store, userId, UserKeys.snapshots).filterKeys { it.toLongOrNull() in active }
    return WatchBaseline(
        tasksReady = radar.calendarBaseline,
        tasks = readUser(store, userId, UserKeys.tasks).filter { it.missingSince == null }.map { KnownTask(it.eventId, it.dueAt, it.cmId) },
        notificationLastId = radar.notificationsLastId,
        courseCms = snapshots.mapValues { (_, snapshot) -> snapshot.items.keys.mapNotNull(String::toLongOrNull) },
        announcedCms = readUser(store, userId, UserKeys.changes).filter { it.notify && it.change.isNewActivity }.mapNotNull { it.change.cmId },
    )
}

/** Session, calendar and notifications every time, then one structure per course whose turn it is. */
public fun watchCalls(plan: WatchPlan, now: Long, radarIds: List<Long>): List<MoodleCall> = baseCalls(plan.userId, now) + radarIds.map(MoodleCalls::courseState)

internal fun baseCalls(userId: Long, now: Long): List<MoodleCall> =
    listOf(MoodleCalls.sessionTimeRemaining(), MoodleCalls.calendarActionEvents(now), MoodleCalls.popupNotifications(userId))
