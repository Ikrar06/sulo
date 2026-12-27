package dev.ikrar.sulo.core.view

import dev.ikrar.sulo.core.account.readPending
import dev.ikrar.sulo.core.model.BudgetState
import dev.ikrar.sulo.core.model.SessionState
import dev.ikrar.sulo.core.model.SkipReason
import dev.ikrar.sulo.core.model.SyncOutcome
import dev.ikrar.sulo.core.model.SyncResult
import dev.ikrar.sulo.core.model.SyncStatus
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.remote.RemoteConfig
import dev.ikrar.sulo.core.remote.readRemoteConfig
import dev.ikrar.sulo.core.request.GateSettings
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.request.readBudget
import dev.ikrar.sulo.core.request.readSession
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.sync.SYNC_STATUS_KEY
import dev.ikrar.sulo.core.sync.isSyncRunning
import dev.ikrar.sulo.core.time.Clock
import dev.ikrar.sulo.core.time.isStale
import dev.ikrar.sulo.core.time.localDateKey
import dev.ikrar.sulo.core.token.needsSignIn

/** The one thing the app says about its state, the first that is true. The last data stays on screen under all of them. */
public enum class StatusLine {
    /** The maintainer stopped Sulo; [RemoteConfig.message] may say why. */
    DISABLED_REMOTELY,
    SESSION_EXPIRED,
    OFFLINE,
    SYNCING,

    /** SIKOLA answered in another shape. Not the same as nothing to show. */
    PARSER_BROKEN,

    /** Something has to be done on SIKOLA's own page first. */
    SIKOLA_ACTION,

    /** Nothing more is sent today. */
    DAY_LIMIT,

    /** Automatic syncs come less often for the rest of today. */
    SAVER,
    STALE,
    NOTIFICATIONS_OFF,
}

public data class StatusInput(
    val config: RemoteConfig,
    val session: SessionState,
    val lastOutcome: SyncOutcome?,
    val budget: BudgetState,
    val lastSyncAt: Long?,
    val now: Long,
    val timeZone: String,
    val isSyncing: Boolean,
    /** What the device says of its own connection. */
    val isOnline: Boolean,
    val areNotificationsAllowed: Boolean,
    val settings: GateSettings = GateSettings(),
)

public fun statusLine(input: StatusInput): StatusLine? {
    val outcome = input.lastOutcome?.status
    val isToday = input.budget.date == localDateKey(input.now, input.timeZone)
    return when {
        !input.config.enabled -> StatusLine.DISABLED_REMOTELY
        input.session == SessionState.EXPIRED -> StatusLine.SESSION_EXPIRED
        !input.isOnline || outcome == SyncResult.OFFLINE || input.session == SessionState.OFFLINE -> StatusLine.OFFLINE
        input.isSyncing -> StatusLine.SYNCING
        outcome == SyncResult.PARSER_BROKEN -> StatusLine.PARSER_BROKEN
        outcome == SyncResult.SIKOLA_ACTION_NEEDED -> StatusLine.SIKOLA_ACTION
        isToday && isSpent(input) -> StatusLine.DAY_LIMIT
        isToday && input.settings.saverPosts.let { it != null && input.budget.used >= it } -> StatusLine.SAVER
        // Never synced is no old data: the setup is on screen then.
        hasSynced(input.lastSyncAt) && isStale(input.lastSyncAt, input.now) -> StatusLine.STALE
        !input.areNotificationsAllowed -> StatusLine.NOTIFICATIONS_OFF
        else -> null
    }
}

private fun isSpent(input: StatusInput): Boolean =
    input.budget.used >= input.settings.dailyBudget || (input.budget.calls ?: 0) >= input.settings.dailyCallBudget

private fun hasSynced(lastSyncAt: Long?): Boolean = lastSyncAt != null && lastSyncAt != 0L

/** The line for what is stored now. Null while another account waits for an answer: that screen shows nothing of this one. */
public suspend fun readStatusLine(
    store: KeyValueStore,
    clock: Clock,
    isOnline: Boolean,
    areNotificationsAllowed: Boolean,
    settings: GateSettings = GateSettings(),
): StatusLine? {
    if (readPending(store) != null) return null
    val now = clock.nowSeconds()
    return statusLine(
        StatusInput(
            config = readRemoteConfig(store),
            // A web session that ended is no news while the token still reads.
            session = readSession(store).state.takeIf { it != SessionState.EXPIRED || needsSignIn(store) } ?: SessionState.OK,
            lastOutcome = store.readJson<SyncStatus>(SYNC_STATUS_KEY)?.lastOutcome,
            budget = readBudget(store, clock),
            lastSyncAt = currentUser(store)?.let { readUser(store, it, UserKeys.sync).lastSyncAt },
            now = now,
            timeZone = clock.timeZone(),
            isSyncing = isSyncRunning(store, now),
            isOnline = isOnline,
            areNotificationsAllowed = areNotificationsAllowed,
            settings = settings,
        ),
    )
}

/** "Sudah terbaru": a tap on Perbarui sent nothing, and the data is new enough to say so. Otherwise the status line speaks. */
public fun isAlreadyUpToDate(outcome: SyncOutcome, lastSyncAt: Long?, now: Long): Boolean {
    val sentNothing = outcome.reason == SkipReason.FRESH || outcome.reason == SkipReason.BUDGET_EXHAUSTED || outcome.reason == SkipReason.BACKING_OFF
    return sentNothing && lastSyncAt != null && now - lastSyncAt < Limits.STALE_WARNING_H * 3600L
}
