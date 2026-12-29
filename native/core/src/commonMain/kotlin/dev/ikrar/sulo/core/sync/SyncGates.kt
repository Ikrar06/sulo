package dev.ikrar.sulo.core.sync

import dev.ikrar.sulo.core.model.SkipReason
import dev.ikrar.sulo.core.model.SyncTrigger
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.radar.RadarMode
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.request.readBudget
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.time.BackgroundBlock
import dev.ikrar.sulo.core.time.Clock
import dev.ikrar.sulo.core.time.IdleState
import dev.ikrar.sulo.core.time.backgroundBlockReason
import dev.ikrar.sulo.core.time.localHour

/** Nobody asked for these: quiet hours and an unused device hold them back. */
private val UNATTENDED = setOf(SyncTrigger.BACKGROUND, SyncTrigger.STARTUP, SyncTrigger.IDLE, SyncTrigger.WATCH)

/** Session, calendar and news every time, course structures in their own turn, and no attendance or grades. */
internal fun isLight(trigger: SyncTrigger): Boolean = trigger == SyncTrigger.WATCH || trigger == SyncTrigger.POPUP

/** The user's own refresh is always whole; what runs by itself saves once the day's soft limit is passed. */
internal fun syncMode(trigger: SyncTrigger, postsToday: Int): RadarMode = when {
    trigger == SyncTrigger.MANUAL -> RadarMode.FULL
    trigger in UNATTENDED && postsToday >= Limits.SOFT_DAILY_POSTS -> RadarMode.SAVER
    else -> RadarMode.NORMAL
}

/** What the app knows about this one sync. */
public class SyncRequest(
    public val trigger: SyncTrigger,
    /** Of the device, for a sync that nobody asked for. Unknown counts as not in use. */
    public val idle: IdleState? = null,
    /** "Segarkan daftar": the course list, however new it is. */
    public val wantsCourseList: Boolean = false,
    /** The browser's light check, from the remote config. */
    public val watchActiveMinutes: Int = Limits.WATCH_ACTIVE_MIN,
    public val watchIdleMinutes: Int = Limits.WATCH_IDLE_MIN,
)

/** Data younger than this many seconds is left as it is. */
private fun freshSeconds(request: SyncRequest, mode: RadarMode): Int {
    val minutes = when (request.trigger) {
        SyncTrigger.MANUAL -> return Limits.MANUAL_COOLDOWN_SEC
        SyncTrigger.BACKGROUND -> Limits.TASKS_TTL_MIN - Limits.TTL_TOLERANCE_MIN
        SyncTrigger.STARTUP, SyncTrigger.IDLE -> Limits.CATCHUP_FRESH_MIN
        SyncTrigger.ONBOARDING -> Limits.ONBOARDING_FRESH_MIN
        SyncTrigger.RELOGIN -> Limits.RELOGIN_FRESH_MIN
        SyncTrigger.WATCH -> (if (request.idle == IdleState.IDLE) request.watchIdleMinutes else request.watchActiveMinutes) - Limits.WATCH_SLACK_MIN
        SyncTrigger.POPUP -> Limits.POPUP_FRESH_MIN
        SyncTrigger.SESSKEY -> 0
    }
    return 60 * if (mode == RadarMode.SAVER) maxOf(Limits.SAVER_MIN_GAP_MIN, minutes) else minutes
}

/** Why this sync sends nothing, or null when it may go. */
internal suspend fun skipReason(request: SyncRequest, store: KeyValueStore, clock: Clock): SkipReason? {
    blockedBy(request, clock)?.let { return it }
    val used = readBudget(store, clock).used
    if (isLight(request.trigger) && used >= Limits.WATCH_STOP_POSTS) return SkipReason.WATCH_STOPPED
    if (request.wantsCourseList) return null
    val meta = readUser(store, currentUser(store) ?: return null, UserKeys.sync)
    // Setting up needs the course list too.
    if (request.trigger == SyncTrigger.ONBOARDING && meta.lastCourseListAt == null) return null
    // 0 is "never", as in 1.2.0.
    val last = meta.lastSyncAt?.takeIf { it != 0L } ?: return null
    return SkipReason.FRESH.takeIf { clock.nowSeconds() - last in 0 until freshSeconds(request, syncMode(request.trigger, used)) }
}

private fun blockedBy(request: SyncRequest, clock: Clock): SkipReason? {
    if (request.trigger !in UNATTENDED) return null
    val idle = when {
        // The light check also runs, less often, while the computer is idle; never while it is locked.
        request.trigger == SyncTrigger.WATCH -> if (request.idle == IdleState.IDLE) IdleState.ACTIVE else request.idle ?: IdleState.LOCKED
        else -> request.idle ?: IdleState.IDLE
    }
    return when (backgroundBlockReason(clock.localHour(), idle)) {
        BackgroundBlock.QUIET_HOURS -> SkipReason.QUIET_HOURS
        BackgroundBlock.IDLE -> SkipReason.IDLE
        null -> null
    }
}
