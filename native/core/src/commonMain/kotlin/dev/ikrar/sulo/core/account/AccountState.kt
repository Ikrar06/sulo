package dev.ikrar.sulo.core.account

import dev.ikrar.sulo.core.model.SessionState
import dev.ikrar.sulo.core.neosia.NEOSIA_DATA_PREFIX
import dev.ikrar.sulo.core.neosia.NEOSIA_MODULE_KEY
import dev.ikrar.sulo.core.platform.FileFolder
import dev.ikrar.sulo.core.platform.FileShelf
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.clear
import dev.ikrar.sulo.core.request.writeSession
import dev.ikrar.sulo.core.secret.SecretKeeper
import dev.ikrar.sulo.core.secret.SecretSlot
import dev.ikrar.sulo.core.signin.SIGN_IN_NOTES_KEY
import dev.ikrar.sulo.core.sipakamase.SIPAKAMASE_DATA_PREFIX
import dev.ikrar.sulo.core.sipakamase.SIPAKAMASE_MODULE_KEY
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.switchUser
import dev.ikrar.sulo.core.sync.isSyncRunning
import dev.ikrar.sulo.core.time.Clock
import dev.ikrar.sulo.core.token.SIKOLA_TOKEN_KEY
import kotlinx.coroutines.delay

public enum class AccountStatus { NONE, CONNECTED, EXPIRED, MISMATCH }

public fun accountStatus(hasUser: Boolean, session: SessionState, pending: AccountPending?): AccountStatus = when {
    !hasUser -> AccountStatus.NONE
    pending != null -> AccountStatus.MISMATCH
    session == SessionState.EXPIRED -> AccountStatus.EXPIRED
    else -> AccountStatus.CONNECTED
}

public enum class SetupStatus { NOT_STARTED, IN_PROGRESS, DONE }

/** Per account: done once its courses were confirmed. */
public fun setupStatus(hasUser: Boolean, completedAt: Long?): SetupStatus =
    if (completedAt != null) SetupStatus.DONE else if (hasUser) SetupStatus.IN_PROGRESS else SetupStatus.NOT_STARTED

public enum class FirstScreen { SETUP, MISMATCH, MAIN }

/** Another account always comes first, because its data stays hidden. An ended session is a line on MAIN, not a screen. */
public fun firstScreen(account: AccountStatus, setup: SetupStatus): FirstScreen = when {
    account == AccountStatus.MISMATCH -> FirstScreen.MISMATCH
    account == AccountStatus.NONE || setup != SetupStatus.DONE -> FirstScreen.SETUP
    else -> FirstScreen.MAIN
}

/** Data is being deleted. Still there at the next start, it was cut short, and all of it is deleted then. */
private const val WIPING_KEY = "global:wiping"

/** Nothing that is stored may be shown or used until [wipeAllData] has run. */
public suspend fun isWiping(store: KeyValueStore): Boolean = store.get(WIPING_KEY) != null

/**
 * "Batal" on the question about another account: that account's session and token go, and the one whose data is here
 * signs in again. The question itself goes last, so that whatever was cut short is done over. True when it was open.
 */
public suspend fun keepEarlierAccount(store: KeyValueStore, clock: Clock, turn: StoreTurn, secrets: SecretKeeper, forgetSikola: suspend () -> Unit): Boolean {
    if (readPending(store) == null) return false
    forgetSikola()
    secrets.forget(listOf(SecretSlot.SIKOLA_TOKEN))
    turn.run {
        writeSession(store, clock, SessionState.EXPIRED, currentUser(store))
        store.remove(listOf(SIKOLA_TOKEN_KEY, ACCOUNT_PENDING_KEY))
    }
    return true
}

/**
 * "Pakai akun ini": the earlier account's data is deleted now, because the user said so, with what NEOSIA and SIPAKAMASE
 * told about that student; [forgetSites] drops their cookies. True when there was another account; then the app takes its
 * notifications down and opens the setup.
 */
public suspend fun useNewAccount(store: KeyValueStore, turn: StoreTurn, secrets: SecretKeeper, files: FileShelf, forgetSites: suspend () -> Unit = {}): Boolean = turn.run {
    val pending = readPending(store)?.takeIf { it.userId > 0 }
    if (pending != null) {
        store.set(WIPING_KEY, "true")
        // Around it all, so a token of the earlier account never meets the new one.
        secrets.forgetAll {
            forgetSites()
            store.remove(store.keys(NEOSIA_DATA_PREFIX) + store.keys(SIPAKAMASE_DATA_PREFIX) + NEOSIA_MODULE_KEY + SIPAKAMASE_MODULE_KEY)
            switchUser(store, pending.userId)
            store.remove(listOf(ACCOUNT_PENDING_KEY, SIKOLA_TOKEN_KEY, SIGN_IN_NOTES_KEY))
            files.clear(FileFolder.MATERIALS)
        }
        store.remove(listOf(WIPING_KEY))
    }
    pending != null
}

private const val WIPE_WAIT_MS = 30_000
private const val WIPE_POLL_MS = 500L

/** What the app does around "Hapus semua data"; the core knows nothing of alarms and notifications. */
public interface WipeHost {
    public suspend fun stopSchedules()
    public suspend fun clearNotifications()

    /** SIKOLA, NEOSIA and SIPAKAMASE: their sessions and cookies. */
    public suspend fun forgetSessions()
}

/**
 * Deletes everything Sulo keeps. A sync that still runs is waited for, or it would write its data back. Cut short or
 * failed, it leaves its mark ([isWiping]).
 */
public suspend fun wipeAllData(store: KeyValueStore, clock: Clock, turn: StoreTurn, secrets: SecretKeeper, files: FileShelf, host: WipeHost) {
    store.set(WIPING_KEY, "true")
    var waited = 0
    while (waited < WIPE_WAIT_MS && isSyncRunning(store, clock.nowSeconds())) {
        delay(WIPE_POLL_MS)
        waited += WIPE_POLL_MS.toInt()
    }
    host.stopSchedules()
    host.clearNotifications()
    // Until all of it is gone, no request can store a token or open a session, also one that starts only now.
    secrets.forgetAll {
        try {
            host.forgetSessions()
        } finally {
            turn.run { store.clear(kept = setOf(WIPING_KEY)) }
            FileFolder.entries.forEach { files.clear(it) }
        }
    }
    store.remove(listOf(WIPING_KEY))
}
