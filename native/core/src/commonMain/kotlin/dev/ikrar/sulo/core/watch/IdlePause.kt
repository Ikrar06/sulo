package dev.ikrar.sulo.core.watch

import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson

// After a week without Sulo being opened, everything that keeps a connection alive stops, with one notification.

private const val LAST_OPEN_KEY = "global:lastOpenedAt"
private const val PAUSED_KEY = "global:idlePausedAt"
private const val IDLE_SEC = 7 * 86_400L

/** Moves the marker and ends a pause. Gives the time of the opening before; null for the first. */
public suspend fun markOpened(store: KeyValueStore, now: Long): Long? {
    val previous = store.readJson<Long>(LAST_OPEN_KEY)
    store.writeJson(LAST_OPEN_KEY, now)
    store.remove(listOf(PAUSED_KEY))
    return previous
}

/** Since when everything is paused, or null. */
public suspend fun readIdlePause(store: KeyValueStore): Long? = store.readJson<Long>(PAUSED_KEY)

/** True only the first time: then the one notification is due. Never before a first opening is known. */
public suspend fun pauseIfIdle(store: KeyValueStore, now: Long): Boolean {
    if (readIdlePause(store) != null) return false
    val lastOpen = store.readJson<Long>(LAST_OPEN_KEY) ?: return false
    if (now - lastOpen < IDLE_SEC) return false
    store.writeJson(PAUSED_KEY, now)
    return true
}
