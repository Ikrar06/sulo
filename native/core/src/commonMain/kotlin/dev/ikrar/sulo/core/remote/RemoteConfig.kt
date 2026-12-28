package dev.ikrar.sulo.core.remote

import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.request.Limits
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

public const val REMOTE_CONFIG_KEY: String = "global:remoteConfig"

/** The maintainer's switches from the public repository. Data only, checked before it is stored. */
@Serializable
public data class RemoteConfig(
    val enabled: Boolean,
    val minIntervalMinutes: Int,
    val message: String,
    val fetchedAt: Long,
    val okAt: Long? = null,
    // Sections, each checked by whoever reads it.
    internal val mobile: JsonElement? = null,
    internal val sources: JsonElement? = null,
    internal val announcement: JsonElement? = null,
    internal val write: JsonElement? = null,
    internal val broadcasts: JsonElement? = null,
    internal val themes: JsonElement? = null,
    internal val rollout: JsonElement? = null,
)

/** Nothing stored yet means on. Something stored that cannot be read means off: a broken switch is never permission. */
public suspend fun readRemoteConfig(store: KeyValueStore): RemoteConfig {
    val stored = store.readJson<RemoteConfig>(REMOTE_CONFIG_KEY)
    if (stored != null) return stored
    val unreadable = store.get(REMOTE_CONFIG_KEY) != null
    return RemoteConfig(enabled = !unreadable, Limits.BACKGROUND_INTERVAL_MIN, message = "", fetchedAt = 0)
}
