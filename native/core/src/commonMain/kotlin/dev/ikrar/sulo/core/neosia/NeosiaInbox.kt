package dev.ikrar.sulo.core.neosia

import dev.ikrar.sulo.core.mkpk.writeMkpkTranscript
import dev.ikrar.sulo.core.net.TechLogEntry
import dev.ikrar.sulo.core.net.recordTech
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.remote.readRemoteConfig
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.time.Clock
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.json.JsonNull

/** One answer that was stored. */
public class StoredCapture internal constructor(
    public val endpoint: NeosiaEndpoint,
    internal val previous: NeosiaSnapshot?,
    internal val next: NeosiaSnapshot,
    /** The kept part differs from before. */
    public val isChanged: Boolean,
    /** There was nothing to compare with, so nothing about it is news. */
    public val isFirst: Boolean,
)

/** Stores what the script on NEOSIA's pages captured. Sends nothing to NEOSIA. */
public class NeosiaInbox(private val store: KeyValueStore, private val clock: Clock, private val turn: StoreTurn) {
    private val gate = CaptureGate()

    /**
     * The messages of a page, in order, after it closed. Refused and repeated ones are dropped without a trace. One
     * that cannot be stored is noted by its endpoint's name alone, and the others go on.
     */
    public suspend fun take(messages: List<String>): List<StoredCapture> = messages.mapNotNull { message ->
        val now = clock.nowSeconds()
        val capture = gate.admit(message, now) ?: return@mapNotNull null
        try {
            turn.run { if (isAllowed()) keep(capture, now) else null }
        } catch (stopped: CancellationException) {
            throw stopped
        } catch (_: Exception) {
            recordTech(store, TechLogEntry(now, "neosia:${capture.endpoint.id}", "store_failed"))
            null
        }
    }

    private suspend fun isAllowed(): Boolean = isNeosiaOn(store) && readRemoteConfig(store).enabled

    private suspend fun keep(capture: Capture, now: Long): StoredCapture {
        val key = snapshotKey(capture.endpoint)
        val previous = store.readJson<NeosiaSnapshot>(key)
        val isFirst = previous == null || previous.v != CAPTURE_VERSION || !previous.hasData
        if (capture.data == null) {
            val next = previous?.copy(seenAt = now, unknownShapeAt = now) ?: NeosiaSnapshot(capture.endpoint.id, CAPTURE_VERSION, null, now, now, now)
            store.writeJson(key, next)
            return StoredCapture(capture.endpoint, previous, next, isChanged = false, isFirst = isFirst)
        }
        if (capture.endpoint == NeosiaEndpoint.TRANSCRIPT) writeMkpkTranscript(store, capture.data, now)
        val isChanged = isFirst || stableText(previous.data ?: JsonNull) != stableText(capture.data)
        val changedAt = if (isChanged) now else previous.changedAt
        val next = NeosiaSnapshot(capture.endpoint.id, CAPTURE_VERSION, capture.data, changedAt, now, null)
        store.writeJson(key, next)
        return StoredCapture(capture.endpoint, previous, next, isChanged, isFirst)
    }
}
