package dev.ikrar.sulo.core.account

import dev.ikrar.sulo.core.model.SyncTrigger
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.request.Limits
import kotlinx.serialization.Serializable

public const val ACCOUNT_PENDING_KEY: String = "global:accountPending"

/**
 * Another account signed in to SIKOLA. Until the user answers, the earlier account's data is hidden and nothing of it
 * runs, but nothing is deleted.
 */
@Serializable
public data class AccountPending(
    /** The account now signed in. */
    val userId: Long,
    val detectedAt: Long,
    val lastCheckAt: Long,
    /** "Nanti": the user will sign in with the earlier account. */
    val deferredAt: Long?,
)

/** A note that cannot be read is one about account 0: the next refresh asks SIKOLA again and writes it anew. */
public suspend fun readPending(store: KeyValueStore): AccountPending? =
    if (isAccountPending(store)) store.readJson<AccountPending>(ACCOUNT_PENDING_KEY) ?: AccountPending(0, 0, 0, null) else null

/** True while another account waits for the user's answer. */
internal suspend fun isAccountPending(store: KeyValueStore): Boolean =
    store.get(ACCOUNT_PENDING_KEY).let { it != null && it != "null" }

internal suspend fun markPending(store: KeyValueStore, userId: Long, now: Long): Unit =
    store.writeJson(ACCOUNT_PENDING_KEY, AccountPending(userId, detectedAt = now, lastCheckAt = now, deferredAt = null))

/** The user's own refresh may always look which account it is, a new session key every few minutes, nothing else. */
internal fun mayCheckWhilePending(pending: AccountPending, trigger: SyncTrigger, now: Long): Boolean = when (trigger) {
    SyncTrigger.MANUAL -> true
    SyncTrigger.SESSKEY -> now - pending.lastCheckAt >= Limits.MISMATCH_CHECK_GAP_MIN * 60
    else -> false
}
