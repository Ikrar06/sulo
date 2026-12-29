package dev.ikrar.sulo.core.request

import dev.ikrar.sulo.core.model.BackoffState
import dev.ikrar.sulo.core.model.RequestSource
import dev.ikrar.sulo.core.net.roundHalfUp
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.time.Clock
import kotlinx.datetime.LocalDate

public const val BACKOFF_KEY: String = "global:backoff"
private const val HOUR = 3600L
private val calm = BackoffState(failures = 0, nextAllowedAt = 0)

/** The waits of 1.2.0 and the extension, which the shared vectors hold; the phone's own are in [NativeLimits]. */
internal val STEPS_OF_1_2_0: List<Int> = (Limits.BACKOFF_STEPS_H + Limits.BACKOFF_MAX_H).map { it * 60 }

/** The full wait after this many failures in a row. */
internal fun backoffDelaySeconds(failures: Int, stepsMin: List<Int> = STEPS_OF_1_2_0): Long = when {
    failures <= 0 -> 0
    else -> (stepsMin.getOrNull(failures - 1) ?: stepsMin.last()) * 60L
}

/**
 * Somewhere between half and the whole wait. Not from zero: trying again minutes after SIKOLA struggled would be the
 * very thing the wait is there to prevent.
 */
private fun jittered(seconds: Long, random: () -> Double): Long =
    roundHalfUp(seconds * (0.5 + 0.5 * random().coerceIn(0.0, 1.0)))

/** Retry-After can only make the wait longer, up to a day. */
internal fun afterFailure(previous: BackoffState, now: Long, retryAfterSeconds: Long?, stepsMin: List<Int> = STEPS_OF_1_2_0, random: () -> Double): BackoffState {
    val failures = previous.failures + 1
    val wait = maxOf(jittered(backoffDelaySeconds(failures, stepsMin), random), retryAfterSeconds ?: 0)
    return BackoffState(failures, now + minOf(wait, Limits.BACKOFF_MAX_H * HOUR))
}

/** No answer at all: minutes for the first two in a row, unless SIKOLA itself had already failed. */
internal fun afterNetworkFailure(previous: BackoffState, now: Long, stepsMin: List<Int> = STEPS_OF_1_2_0, random: () -> Double): BackoffState {
    val streak = previous.network ?: 0
    val minutes = if (previous.failures == 0) Limits.NETWORK_BACKOFF_STEPS_MIN.getOrNull(streak) else null
    if (minutes == null) {
        // Never shorter than the wait before it: a line that stays dead is not asked more often.
        val steps = stepsMin.map { maxOf(it, Limits.NETWORK_BACKOFF_STEPS_MIN.last()) }
        return afterFailure(previous, now, null, steps, random).copy(network = streak + 1)
    }
    return BackoffState(failures = 0, nextAllowedAt = now + jittered(minutes * 60L, random), network = streak + 1)
}

/** No wait is longer than a day. One that seems to be was written while the phone's clock was wrong. */
public fun isBackingOff(state: BackoffState, now: Long): Boolean =
    (state.failures > 0 || (state.network ?: 0) > 0) && state.nextAllowedAt - now in 1..Limits.BACKOFF_MAX_H * HOUR

/**
 * Whether the wait holds a hand-in (owner's decision, 26 Dec 2026). A dropped connection is the student's own line, not
 * SIKOLA in trouble, so a wait made of nothing but network errors does not. The first two network errors do not count
 * as failures ([afterNetworkFailure]); one failure more than that came from SIKOLA itself, and holds.
 */
public fun holdsHandIn(state: BackoffState, now: Long): Boolean {
    val network = state.network ?: 0
    val isOnlyTheLine = network > 0 && state.failures == maxOf(0, network - Limits.NETWORK_BACKOFF_STEPS_MIN.size)
    return isBackingOff(state, now) && !isOnlyTheLine
}

/** Taps by the student that a wait made only of lost connections does not hold. */
internal val TAPS_PAST_A_LOST_LINE: Set<String> = setOf(RequestSource.SUBMIT.key, RequestSource.SIGN_IN.key, RequestSource.MATERIAL.key)

/**
 * On the phone also what is read because of a tap: pulling a page down, a course's tab, "Coba lagi", and scanning
 * (owner's decision, 29 Dec 2026). For SIKOLA only. What Sulo reads by itself still waits.
 */
internal val PHONE_TAPS_PAST_A_LOST_LINE: Set<String> = TAPS_PAST_A_LOST_LINE + RequestSource.MANUAL.key + RequestSource.ATTENDANCE.key

internal fun isHeld(state: BackoffState, now: Long, source: String, taps: Set<String> = TAPS_PAST_A_LOST_LINE): Boolean =
    if (source in taps) holdsHandIn(state, now) else isBackingOff(state, now)

public suspend fun readBackoff(store: KeyValueStore, key: String = BACKOFF_KEY): BackoffState =
    store.readJson<BackoffState>(key) ?: calm

internal suspend fun recordFailure(store: KeyValueStore, clock: Clock, retryAfterSeconds: Long?, random: () -> Double, key: String, stepsMin: List<Int>) {
    store.writeJson(key, afterFailure(readBackoff(store, key), clock.nowSeconds(), retryAfterSeconds, stepsMin, random))
}

internal suspend fun recordNetworkFailure(store: KeyValueStore, clock: Clock, random: () -> Double, key: String, stepsMin: List<Int>) {
    store.writeJson(key, afterNetworkFailure(readBackoff(store, key), clock.nowSeconds(), stepsMin, random))
}

internal suspend fun recordSuccess(store: KeyValueStore, key: String) {
    val current = readBackoff(store, key)
    if (current.failures != 0 || current.nextAllowedAt != 0L || (current.network ?: 0) != 0) store.writeJson(key, calm)
}

/** Seconds, or the one date form HTTP servers send ("Fri, 13 Nov 2026 02:10:00 GMT"). Anything else is null. */
internal fun parseRetryAfter(header: String?, now: Long): Long? {
    val text = header?.trim().orEmpty()
    if (text.isEmpty()) return null
    if (text.all { it in '0'..'9' }) return text.toLongOrNull() ?: Long.MAX_VALUE
    return httpDate(text)?.let { maxOf(0, it - now) }
}

private val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

private fun httpDate(text: String): Long? {
    val parts = text.split(' ')
    if (parts.size != 6 || parts[5] != "GMT") return null
    val month = months.indexOf(parts[2]) + 1
    val day = parts[1].toIntOrNull()
    val year = parts[3].toIntOrNull()
    val clock = parts[4].split(':').map { it.toIntOrNull() ?: return null }
    if (month == 0 || day == null || year == null || clock.size != 3) return null
    if (clock[0] !in 0..23 || clock[1] !in 0..59 || clock[2] !in 0..59) return null
    val date = LocalDate.orNull(year, month, day) ?: return null
    return date.toEpochDays() * 86_400L + clock[0] * HOUR + clock[1] * 60 + clock[2]
}
