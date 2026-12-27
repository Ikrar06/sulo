package dev.ikrar.sulo.core.net

import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import kotlin.math.floor
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

public const val SESSION_AGE_KEY: String = "global:sessionAge"
public const val SESSION_AGE_MAX: Int = 30

/** Nothing seen yet. */
internal val noSessionAge = SessionAgeState(newSession = true, expiryLogged = false, entries = emptyList())

/** The Indonesian names are the ones 1.2.0 stores. */
@Serializable
public data class SessionAgeEntry(
    val expiredDetectedAt: Long,
    val sejakSuksesTerakhirMenit: Long,
    /** Null when the start of the session was not seen. */
    val sejakMulaiSesiMenit: Long?,
)

/** How long a SIKOLA session lasts, learned only from requests that were going to happen anyway. */
@Serializable
public data class SessionAgeState(
    val lastSuccessAt: Long? = null,
    val sessionStartAt: Long? = null,
    /** The next success starts a new session. */
    val newSession: Boolean,
    /** This expiry is already written down. */
    val expiryLogged: Boolean,
    val entries: List<SessionAgeEntry>,
) {
    internal fun onSuccess(now: Long): SessionAgeState = copy(
        lastSuccessAt = now,
        sessionStartAt = if (newSession) now else sessionStartAt ?: now,
        newSession = false,
        expiryLogged = false,
    )

    internal fun onNewSession(): SessionAgeState = if (newSession) this else copy(newSession = true, sessionStartAt = null)

    internal fun onExpired(now: Long): SessionAgeState {
        val ended = copy(newSession = true, sessionStartAt = null, expiryLogged = true)
        if (expiryLogged || lastSuccessAt == null) return ended
        val entry = SessionAgeEntry(now, minutes(lastSuccessAt, now), sessionStartAt?.let { minutes(it, now) })
        return ended.copy(entries = prepend(entries, entry, SESSION_AGE_MAX))
    }
}

/** Halves round up, as in JavaScript. */
internal fun roundHalfUp(value: Double): Long = floor(value + 0.5).toLong()

private fun minutes(from: Long, to: Long): Long = maxOf(0, roundHalfUp((to - from) / 60.0))

private fun median(sorted: List<Long>): Double {
    val middle = sorted.size / 2
    return if (sorted.size % 2 == 1) sorted[middle].toDouble() else (sorted[middle - 1] + sorted[middle]) / 2.0
}

public data class SessionAgeStats(val count: Int, val medianMinutes: Double?, val shortestMinutes: Long?)

/** Minutes between the last good request and the expiry. */
public fun sessionAgeStats(entries: List<SessionAgeEntry>): SessionAgeStats {
    val sorted = entries.map { it.sejakSuksesTerakhirMenit }.sorted()
    return if (sorted.isEmpty()) SessionAgeStats(0, null, null) else SessionAgeStats(sorted.size, median(sorted), sorted.first())
}

/** The usual life of a session in hours, one decimal; entries whose start was not seen do not count. */
public fun medianSessionHours(entries: List<SessionAgeEntry>): Double? {
    val sorted = entries.mapNotNull { it.sejakMulaiSesiMenit }.sorted()
    return if (sorted.isEmpty()) null else roundHalfUp(median(sorted) / 60 * 10) / 10.0
}

/** Writes the log down. Stays on the phone; it only watches and never changes what is sent. */
public class SessionAgeLogger(private val store: KeyValueStore) {
    private val turn = Mutex()

    public suspend fun success(now: Long): Unit = update { it.onSuccess(now) }
    public suspend fun expired(now: Long): Unit = update { it.onExpired(now) }

    /** Another sesskey or account was seen. */
    public suspend fun newSession(): Unit = update { it.onNewSession() }

    public suspend fun read(): SessionAgeState = store.readJson<SessionAgeState>(SESSION_AGE_KEY) ?: noSessionAge

    private suspend fun update(change: (SessionAgeState) -> SessionAgeState): Unit = turn.withLock {
        store.writeJson(SESSION_AGE_KEY, change(read()))
    }
}
