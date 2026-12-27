package dev.ikrar.sulo.core.time

import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.request.Limits
import kotlinx.serialization.Serializable

public const val JITTER_KEY: String = "global:jitterMinutes"

@Serializable
internal data class StoredJitter(val minutes: Int, val range: Int)

public data class Jitter(val minutes: Int, /** The caller must move the periodic alarm. */ val changed: Boolean)

/**
 * A fixed random offset per installation, so installs do not reach SIKOLA in the same minute. Drawn once, and
 * again only when the range changed or an old version stored something else. [random] returns [0, 1].
 */
public suspend fun ensureJitter(
    store: KeyValueStore,
    random: () -> Double,
    range: Int = Limits.JITTER_MAX_MIN,
): Jitter {
    val stored = store.readJson<StoredJitter>(JITTER_KEY)
    if (stored != null && stored.range == range) return Jitter(stored.minutes, changed = false)
    val minutes = minOf(range, (random() * (range + 1)).toInt())
    store.writeJson(JITTER_KEY, StoredJitter(minutes, range))
    return Jitter(minutes, changed = true)
}

public fun isQuietHour(
    localHour: Int,
    startHour: Int = Limits.QUIET_START_HOUR,
    endHour: Int = Limits.QUIET_END_HOUR,
): Boolean = when {
    startHour == endHour -> false
    startHour < endHour -> localHour in startHour until endHour
    else -> localHour >= startHour || localHour < endHour
}

public enum class IdleState { ACTIVE, IDLE, LOCKED }

public enum class BackgroundBlock { QUIET_HOURS, IDLE }

/** Automatic syncs only run while the device is in use and outside quiet hours; null means go ahead. */
public fun backgroundBlockReason(localHour: Int, idle: IdleState): BackgroundBlock? = when {
    isQuietHour(localHour) -> BackgroundBlock.QUIET_HOURS
    idle != IdleState.ACTIVE -> BackgroundBlock.IDLE
    else -> null
}
