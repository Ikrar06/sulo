package dev.ikrar.sulo.core.remote

import dev.ikrar.sulo.core.json.parseJson
import dev.ikrar.sulo.core.net.Domain
import dev.ikrar.sulo.core.net.Outgoing
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.time.Clock
import dev.ikrar.sulo.core.time.localHour
import kotlinx.serialization.Serializable

private const val HOUR = 3600L
internal const val DAILY_GAP_H: Int = 24
private const val ANY_HOUR_AFTER_H = 48
private const val NOT_MODIFIED = 304

internal const val FETCH_SLOT_KEY: String = "global:fetchSlot"

/** Never in the quiet hours. */
private val SLOT_HOURS = 6..21

@Serializable
internal data class PublicFileState(val fetchedAt: Long, val lastModified: String?, val hash: String?)

internal enum class PublicRead { CHANGED, UNCHANGED, NOT_DUE, FAILED }

/** [text] is set only for CHANGED: valid JSON, everything else about it is for the caller to check. */
internal data class PublicOutcome(val kind: PublicRead, val text: String? = null)

/** The hour this installation reads public files at, drawn once, so all of them do not come at the same time. */
internal suspend fun fetchSlotHour(store: KeyValueStore, random: () -> Double): Int {
    store.get(FETCH_SLOT_KEY)?.toIntOrNull()?.takeIf { it in SLOT_HOURS }?.let { return it }
    val hours = SLOT_HOURS.toList()
    val hour = hours[minOf(hours.size - 1, (random() * hours.size).toInt())]
    store.set(FETCH_SLOT_KEY, hour.toString())
    return hour
}

/** Once a day from the slot hour on, or at any hour after two days. A gap under a day (the app was opened) ignores the hour. */
internal fun isPublicReadDue(lastAttemptAt: Long?, now: Long, localHour: Int, slotHour: Int, minGapHours: Int): Boolean {
    if (lastAttemptAt == null || lastAttemptAt <= 0) return true
    val age = now - lastAttemptAt
    return when {
        // Written while the clock was ahead.
        age < 0 -> true
        age < minGapHours * HOUR -> false
        minGapHours < DAILY_GAP_H || age >= ANY_HOUR_AFTER_H * HOUR -> true
        else -> localHour >= slotHour
    }
}

/** Reads the files of Sulo's public repository. The request carries nothing of the user's and nothing of Sulo's. */
internal class PublicFiles(
    private val scheduler: Scheduler,
    private val store: KeyValueStore,
    private val clock: Clock,
    private val random: () -> Double,
) {
    /** One file, when it is due. The attempt is noted also when it fails, so a failure is not tried again sooner. */
    suspend fun read(url: String, stateKey: String, trigger: String, minGapHours: Int): PublicOutcome {
        val previous = store.readJson<PublicFileState>(stateKey)
        val now = clock.nowSeconds()
        if (!isPublicReadDue(previous?.fetchedAt, now, clock.localHour(), fetchSlotHour(store, random), minGapHours)) {
            return PublicOutcome(PublicRead.NOT_DUE)
        }
        val reply = scheduler.request(Domain.SULO_DATA, Outgoing(url, "GET", trigger = trigger)).reply
        if (reply == null || !reply.isSuccess) {
            store.writeJson(stateKey, PublicFileState(now, previous?.lastModified, previous?.hash))
            return PublicOutcome(if (reply?.status == NOT_MODIFIED) PublicRead.UNCHANGED else PublicRead.FAILED)
        }
        val hash = sha256Hex(reply.body)
        store.writeJson(stateKey, PublicFileState(now, reply.header("last-modified"), hash))
        return when {
            previous?.hash == hash -> PublicOutcome(PublicRead.UNCHANGED)
            parseJson(reply.body) == null -> PublicOutcome(PublicRead.FAILED)
            else -> PublicOutcome(PublicRead.CHANGED, reply.body)
        }
    }
}
