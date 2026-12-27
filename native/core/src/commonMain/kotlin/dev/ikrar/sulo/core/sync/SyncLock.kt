package dev.ikrar.sulo.core.sync

import dev.ikrar.sulo.core.model.SkipReason
import dev.ikrar.sulo.core.model.SyncOutcome
import dev.ikrar.sulo.core.model.SyncResult
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.time.Clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

public const val SYNC_LOCK_KEY: String = "global:syncLock"

/** A lock that was not renewed for this long belongs to a sync that died with its process. */
private const val LOCK_TTL_S = 120
private const val LOCK_RENEW_MS = 30_000L

@Serializable
internal data class SyncLock(val cycleId: String, val expiresAt: Long)

public suspend fun isSyncRunning(store: KeyValueStore, now: Long): Boolean =
    store.readJson<SyncLock>(SYNC_LOCK_KEY).let { it != null && it.expiresAt > now }

internal suspend fun acquireLock(store: KeyValueStore, now: Long, cycleId: String): Boolean {
    val current = store.readJson<SyncLock>(SYNC_LOCK_KEY)
    if (current != null && current.expiresAt > now && current.cycleId != cycleId) return false
    store.writeJson(SYNC_LOCK_KEY, SyncLock(cycleId, now + LOCK_TTL_S))
    return true
}

internal suspend fun renewLock(store: KeyValueStore, now: Long, cycleId: String) {
    if (store.readJson<SyncLock>(SYNC_LOCK_KEY)?.cycleId == cycleId) store.writeJson(SYNC_LOCK_KEY, SyncLock(cycleId, now + LOCK_TTL_S))
}

internal suspend fun releaseLock(store: KeyValueStore, cycleId: String) {
    if (store.readJson<SyncLock>(SYNC_LOCK_KEY)?.cycleId == cycleId) store.remove(listOf(SYNC_LOCK_KEY))
}

/**
 * Whoever asks for a sync while one runs gets that one's answer. The lock in the store does the same between
 * processes. A sync belongs to nobody who waits for it: a closed screen does not stop it halfway.
 */
internal class SingleFlight(private val store: KeyValueStore, private val clock: Clock, private val newId: () -> String, dispatcher: CoroutineDispatcher) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val door = Mutex()
    private var running: Deferred<SyncOutcome>? = null

    suspend fun run(sync: suspend () -> SyncOutcome): SyncOutcome = door.withLock {
        running?.takeIf { it.isActive } ?: scope.async { locked(sync) }.also { running = it }
    }.await()

    private suspend fun locked(sync: suspend () -> SyncOutcome): SyncOutcome {
        val cycleId = newId()
        if (!acquireLock(store, clock.nowSeconds(), cycleId)) return SyncOutcome(SyncResult.SKIPPED, reason = SkipReason.BUSY)
        val renewing = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            while (true) {
                delay(LOCK_RENEW_MS)
                renewLock(store, clock.nowSeconds(), cycleId)
            }
        }
        try {
            return sync()
        } finally {
            renewing.cancel()
            releaseLock(store, cycleId)
        }
    }
}
