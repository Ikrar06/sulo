package dev.ikrar.sulo.core.sipakamase

import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.remote.SipakamaseSwitches
import kotlinx.serialization.Serializable

// When Sulo may read SIPAKAMASE by itself: one page at a time in turn, every three hours or slower, ten a day for the
// app and the background worker together, and only while something is waited for.

private const val KEEPER_KEY = "${SIPAKAMASE_DATA_PREFIX}keeper"
internal const val DAILY_MAX = 10
private const val REFRESH_GAP_SEC = 120
private const val FASTEST_MIN = 180

/** A phone wakes a little early at times. */
private const val SLACK_SEC = 300

@Serializable
internal data class KeeperState(
    /** The place in [Fragment] of the next read. */
    val next: Int,
    /** The local day of [autoCount]. */
    val autoDate: String,
    val autoCount: Int,
    val lastAutoAt: Long?,
    val lastRefreshAt: Long?,
    /** The worker's reads of today that [autoCount] holds already. */
    val workerCounted: Int? = null,
) {
    fun usedOn(today: String): Int = if (autoDate == today) autoCount else 0

    /** Without the worker's: it adds its own. */
    fun ownOn(today: String): Int = maxOf(0, usedOn(today) - if (autoDate == today) workerCounted ?: 0 else 0)
}

private val START = KeeperState(0, "", 0, null, null)

public enum class KeepWait {
    /** Not connected, or another account waits for an answer. */
    OFF,
    SOURCE_OFF,
    KEEP_OFF,
    NOTHING_TO_WAIT_FOR,
    NOT_YET,
    DAILY_MAX,
}

/** Null when a read is due. */
internal fun keepWait(state: KeeperState, connection: Connection, switches: SipakamaseSwitches, now: Long, today: String): KeepWait? = when {
    !switches.enabled -> KeepWait.SOURCE_OFF
    !switches.keep -> KeepWait.KEEP_OFF
    !connection.isKept -> KeepWait.NOTHING_TO_WAIT_FOR
    state.lastAutoAt != null && now - state.lastAutoAt in 0 until switches.keepIntervalMinutes * 60 - SLACK_SEC -> KeepWait.NOT_YET
    state.usedOn(today) >= DAILY_MAX -> KeepWait.DAILY_MAX
    else -> null
}

internal fun KeeperState.fragment(): Fragment = Fragment.entries[next.mod(Fragment.entries.size)]

internal fun KeeperState.afterRead(now: Long, today: String): KeeperState =
    copy(next = (next + 1).mod(Fragment.entries.size), autoDate = today, autoCount = usedOn(today) + 1, lastAutoAt = now)

/** When "Perbarui sekarang" works again; null for now. */
internal fun KeeperState.refreshWait(now: Long): Long? = lastRefreshAt?.plus(REFRESH_GAP_SEC)?.takeIf { it > now }

internal suspend fun readKeeper(store: KeyValueStore): KeeperState = store.readJson<KeeperState>(KEEPER_KEY) ?: START

internal suspend fun writeKeeper(store: KeyValueStore, state: KeeperState): Unit = store.writeJson(KEEPER_KEY, state)

/** What the background worker needs to keep the session while the app is closed; part of the watch plan. */
@Serializable
public data class KeepPlan(
    val intervalMin: Int,
    val next: Int,
    /** The app's own reads on [date]. */
    val usedToday: Int,
    val date: String,
    /** 0 for never. */
    val lastAutoAt: Long,
)

/** What the worker did. The app stores it for the worker; the core never reads it by itself. */
@Serializable
public data class WorkerKeep(
    val lastAt: Long = 0,
    val date: String = "",
    val count: Int = 0,
    val next: Int = 0,
    /** The plan's place when [next] was set: a plan with another one starts from its own. */
    val planNext: Int = -1,
    /** The last read that met the login page; 0 for never. */
    val loginAt: Long = 0,
    /** The last read that was signed in; 0 for never. */
    val okAt: Long = 0,
)

/** The page the worker reads now, or null. [isAllowed] is the switch from the worker's own read of the config. */
public fun workerRead(plan: KeepPlan?, isAllowed: Boolean, state: WorkerKeep, now: Long, today: String): Fragment? {
    if (plan == null || !isAllowed || plan.intervalMin < FASTEST_MIN) return null
    val used = (if (state.date == today) state.count else 0) + (if (plan.date == today) plan.usedToday else 0)
    val last = maxOf(state.lastAt, plan.lastAutoAt)
    if (used >= DAILY_MAX || last > 0 && now - last in 0 until plan.intervalMin * 60 - SLACK_SEC) return null
    val next = if (plan.next != state.planNext) plan.next else state.next
    return Fragment.entries[next.mod(Fragment.entries.size)]
}

/** After every read that was sent, whatever came back. */
public fun afterWorkerRead(plan: KeepPlan, state: WorkerKeep, fragment: Fragment, answer: ReadKind, now: Long, today: String): WorkerKeep = WorkerKeep(
    lastAt = now,
    date = today,
    count = (if (state.date == today) state.count else 0) + 1,
    next = fragment.ordinal + 1,
    planNext = plan.next,
    loginAt = if (answer == ReadKind.LOGIN) now else state.loginAt,
    // A page that changed is still an answer to someone signed in.
    okAt = if (answer == ReadKind.OK || answer == ReadKind.CHANGED) now else state.okAt,
)

/** One interval and one daily limit for both: the worker's reads count as the app's. */
internal fun KeeperState.withWorker(worker: WorkerKeep, today: String): KeeperState {
    val workerToday = if (worker.date == today) worker.count else 0
    val counted = if (autoDate == today) workerCounted ?: 0 else 0
    val last = maxOf(lastAutoAt ?: 0, worker.lastAt)
    return copy(
        autoDate = today,
        autoCount = maxOf(usedOn(today), usedOn(today) + workerToday - counted),
        workerCounted = workerToday,
        lastAutoAt = last.takeIf { it > 0 },
    )
}
