package dev.ikrar.sulo.core.sipakamase

import dev.ikrar.sulo.core.net.roundHalfUp
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.text.trimSpace
import kotlinx.serialization.Serializable

// How long a session of SIPAKAMASE lasts, learned from the reads that happen anyway. Times only, never a cookie.

private const val SESSION_LOG_KEY = "${SIPAKAMASE_DATA_PREFIX}sessionLog"
private const val MAX_ENDS = 30
private const val SLOWEST_MIN = 720
private const val ENDS_COUNT_SEC = 30 * 86_400L

@Serializable
public data class SessionEnd(
    /** When a read met the login page. */
    val endedAt: Long,
    /** Minutes since the last read that was signed in. */
    val sinceLastOkMin: Long,
    /** Minutes since the first one; null when the start was not seen. */
    val sinceStartMin: Long?,
)

/** What an answer said about its session cookie: never the value. */
@Serializable
public data class CookieLife(val expires: Boolean, val maxAge: Long?, val seenAt: Long)

@Serializable
public data class SipakamaseSessionLog(
    val lastOkAt: Long?,
    val sessionStartAt: Long?,
    /** The longest time between two signed-in reads of one session: it lasts at least that long. */
    val longestOkGapMin: Long,
    /** Newest last. */
    val ends: List<SessionEnd>,
    val cookie: CookieLife? = null,
)

private val EMPTY_LOG = SipakamaseSessionLog(null, null, 0, emptyList())

private fun minutes(from: Long, to: Long): Long = maxOf(0, roundHalfUp((to - from) / 60.0))

/** Older news is ignored. */
internal fun SipakamaseSessionLog.signedIn(at: Long): SipakamaseSessionLog {
    if (lastOkAt != null && at <= lastOkAt) return this
    val gap = lastOkAt?.let { minutes(it, at) } ?: 0
    return copy(lastOkAt = at, sessionStartAt = sessionStartAt ?: at, longestOkGapMin = maxOf(longestOkGapMin, gap))
}

/** One entry for each session that ended. */
internal fun SipakamaseSessionLog.loginPage(at: Long): SipakamaseSessionLog {
    val ended = if (lastOkAt == null || at <= lastOkAt) null else SessionEnd(at, minutes(lastOkAt, at), sessionStartAt?.let { minutes(it, at) })
    return copy(lastOkAt = null, sessionStartAt = null, ends = (ends + listOfNotNull(ended)).takeLast(MAX_ENDS))
}

public enum class PaceBasis { CONFIG, ENDED, SURVIVED }

public data class KeepPace(
    val intervalMin: Int,
    val basis: PaceBasis,
    /** Sessions end sooner than Sulo may read: keeping one is not possible. */
    val isTooSlow: Boolean,
)

/** Half of what a session lasted, never faster than the config allows and never slower than twelve hours. */
public fun keepPace(log: SipakamaseSessionLog, fastestMin: Int): KeepPace {
    fun paced(minutes: Long) = (minutes / 2).coerceAtLeast(fastestMin.toLong()).coerceAtMost(SLOWEST_MIN.toLong()).toInt()
    val shortest = log.ends.minOfOrNull { it.sinceLastOkMin }
    return when {
        shortest != null -> KeepPace(paced(shortest), PaceBasis.ENDED, isTooSlow = shortest / 2.0 < fastestMin)
        log.longestOkGapMin > 0 -> KeepPace(paced(log.longestOkGapMin), PaceBasis.SURVIVED, isTooSlow = false)
        else -> KeepPace(fastestMin, PaceBasis.CONFIG, isTooSlow = false)
    }
}

/**
 * How long a session may be left alone, learned from the ones that ended: a third of the shortest silence that one did
 * not survive, because a phone in a pocket wakes up later than asked. Null while none is known. A month later it is forgotten, so one bad day does not make Sulo ask more for good.
 */
internal fun safeGap(log: SipakamaseSessionLog, now: Long): Long? =
    log.ends.filter { now - it.endedAt < ENDS_COUNT_SEC }.minOfOrNull { it.sinceLastOkMin }?.let { it * 60 / 3 }

public suspend fun readSipakamaseSessionLog(store: KeyValueStore): SipakamaseSessionLog = store.readJson<SipakamaseSessionLog>(SESSION_LOG_KEY) ?: EMPTY_LOG

internal suspend fun changeSessionLog(store: KeyValueStore, change: (SipakamaseSessionLog) -> SipakamaseSessionLog) {
    store.writeJson(SESSION_LOG_KEY, change(readSipakamaseSessionLog(store)))
}

/** From an answer's Set-Cookie lines; null when none sets the session. Reads names and the Max-Age, nothing else. */
public fun cookieLife(setCookies: List<String>, now: Long): CookieLife? {
    val line = setCookies.firstOrNull { it.trimSpace().startsWith("session=") } ?: return null
    val attributes = line.split(';').drop(1).map { it.trimSpace().lowercase() }
    val maxAge = attributes.firstOrNull { it.startsWith("max-age=") }?.substringAfter('=')?.trimSpace()?.toLongOrNull()
    return CookieLife(attributes.any { it.startsWith("expires=") }, maxAge, now)
}
