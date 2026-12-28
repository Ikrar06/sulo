package dev.ikrar.sulo.core.remote

import dev.ikrar.sulo.core.json.asInteger
import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.platform.KeyValueStore
import kotlinx.serialization.json.JsonElement

internal const val ROLLOUT_KEY: String = "global:rolloutNumber"

/**
 * Whether a new feature is offered on this phone yet: the config's `rollout` names a percentage, e.g.
 * { "write.submit": 10 }. It stands beside the switch and never replaces it. Which phones: a number from 0 to 99,
 * drawn once, kept here and never sent.
 */
public suspend fun isReached(config: RemoteConfig, feature: String, store: KeyValueStore, random: () -> Double): Boolean =
    isReached(config.rollout, feature, rolloutNumber(store, random))

private suspend fun rolloutNumber(store: KeyValueStore, random: () -> Double): Int {
    store.get(ROLLOUT_KEY)?.toIntOrNull()?.takeIf { it in 0..99 }?.let { return it }
    return (random() * 100).toInt().coerceIn(0, 99).also { store.set(ROLLOUT_KEY, it.toString()) }
}

/** Not named: everyone. Named with anything but a whole 0 to 100, or in an unreadable section: nobody. A mistake is never permission. */
internal fun isReached(rollout: JsonElement?, feature: String, number: Int): Boolean {
    if (rollout == null) return true
    val named = rollout.asObject() ?: return false
    if (feature !in named) return true
    val percent = named[feature].asInteger() ?: return false
    return percent in 0..100 && number < percent
}
