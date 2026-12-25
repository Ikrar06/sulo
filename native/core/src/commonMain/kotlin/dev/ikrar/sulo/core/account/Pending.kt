package dev.ikrar.sulo.core.account

import dev.ikrar.sulo.core.platform.KeyValueStore

public const val ACCOUNT_PENDING_KEY: String = "global:accountPending"

/** True while another account waits for the user's answer. A note that cannot be read still counts as one. */
internal suspend fun isAccountPending(store: KeyValueStore): Boolean =
    store.get(ACCOUNT_PENDING_KEY).let { it != null && it != "null" }
