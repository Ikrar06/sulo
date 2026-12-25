package dev.ikrar.sulo.core.request

import dev.ikrar.sulo.core.model.SessionInfo
import dev.ikrar.sulo.core.model.SessionState
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.time.Clock

public const val SESSION_KEY: String = "global:session"

public suspend fun readSession(store: KeyValueStore): SessionInfo =
    store.readJson<SessionInfo>(SESSION_KEY) ?: SessionInfo(SessionState.UNKNOWN, userId = null, checkedAt = 0)

/** Keeps the account unless [userId] names one. */
internal suspend fun writeSession(store: KeyValueStore, clock: Clock, state: SessionState, userId: Long? = null): SessionInfo {
    val previous = readSession(store)
    val now = clock.nowSeconds()
    val expiredAt = when {
        state != SessionState.EXPIRED -> null
        // Staying expired is the same event and keeps its time.
        previous.state == SessionState.EXPIRED -> previous.expiredAt ?: now
        else -> now
    }
    val next = SessionInfo(state, userId ?: previous.userId, now, expiredAt)
    store.writeJson(SESSION_KEY, next)
    return next
}

/** The user signed in again: requests may go, and the next one confirms the session. */
public suspend fun onSesskeyReceived(store: KeyValueStore, clock: Clock) {
    if (readSession(store).state == SessionState.EXPIRED) writeSession(store, clock, SessionState.UNKNOWN)
}

/** Moodle's session keys are short plain text. */
public fun isValidSesskey(value: String?): Boolean =
    value != null && value.length in 8..32 && value.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' }
