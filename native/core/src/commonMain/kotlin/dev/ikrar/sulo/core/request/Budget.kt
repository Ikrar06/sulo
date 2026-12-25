package dev.ikrar.sulo.core.request

import dev.ikrar.sulo.core.model.BudgetState
import dev.ikrar.sulo.core.model.RequestSource
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.time.Clock
import dev.ikrar.sulo.core.time.localDate

public const val BUDGET_KEY: String = "global:budget"

/** Why nothing is sent any more today: a pause of minutes, or until the local day ends. */
public enum class RestKind { SHORT, DAY }

public fun restKind(state: BudgetState, now: Long): RestKind = if (isPaused(state, now)) RestKind.SHORT else RestKind.DAY

private fun isPaused(state: BudgetState, now: Long): Boolean = state.pausedUntil != null && now < state.pausedUntil

public data class Quota(val posts: Int, val calls: Int)

public fun remainingQuota(state: BudgetState): Quota =
    Quota(maxOf(0, Limits.DAILY_BUDGET - state.used), maxOf(0, Limits.DAILY_CALL_BUDGET - (state.calls ?: 0)))

/** Today's count by the device's own calendar. What another day left behind counts as nothing. */
public suspend fun readBudget(store: KeyValueStore, clock: Clock): BudgetState {
    val today = clock.localDate()
    return store.readJson<BudgetState>(BUDGET_KEY)?.takeIf { it.date == today } ?: BudgetState(today, used = 0)
}

/** What a request takes from the day. */
internal data class Reservation(
    val source: RequestSource,
    val calls: Int = 0,
    val withCourseList: Boolean = false,
    val dailyBudget: Int = Limits.DAILY_BUDGET,
    val dailyCallBudget: Int = Limits.DAILY_CALL_BUDGET,
)

/**
 * Takes one request from the day and stores that before anything is sent, so the count survives a restart. Only
 * called from inside a domain's queue: two at once would lose a count.
 */
internal suspend fun reserveRequest(store: KeyValueStore, clock: Clock, wanted: Reservation): Boolean {
    val current = readBudget(store, clock)
    val now = clock.nowSeconds()
    if (current.used >= wanted.dailyBudget) return false
    if (wanted.calls > 0 && (current.calls ?: 0) + wanted.calls > wanted.dailyCallBudget) return false
    if (isPaused(current, now)) return false
    // Grade pages have limits of their own, so one sync can read every course without tripping the loop guard.
    val guarded = wanted.source != RequestSource.ASSIGN
    val recent = current.recent.orEmpty().filter { now - it < Limits.LOOP_GUARD_WINDOW_SEC }
    if (guarded && recent.size >= Limits.LOOP_GUARD_POSTS) {
        store.writeJson(BUDGET_KEY, current.copy(recent = recent, pausedUntil = now + Limits.LOOP_GUARD_PAUSE_SEC))
        return false
    }
    val source = wanted.source.key
    val bySource = current.bySource.orEmpty()
    val next = BudgetState(
        date = current.date,
        used = current.used + 1,
        bySource = bySource + (source to (bySource[source] ?: 0) + 1),
        withCourseList = (current.withCourseList ?: 0) + if (wanted.withCourseList) 1 else 0,
        calls = if (wanted.calls > 0 || current.calls != null) (current.calls ?: 0) + wanted.calls else null,
        recent = if (guarded) recent + now else recent,
    )
    store.writeJson(BUDGET_KEY, next)
    return true
}
