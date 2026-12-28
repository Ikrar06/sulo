package dev.ikrar.sulo.core.sipakamase

import dev.ikrar.sulo.core.check.CheckCause
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.request.NativeLimits
import kotlinx.serialization.Serializable

// When Sulo 2.0.0 reads which page. The one-page-in-turn schedule of 1.2.0 is in Keeper.kt.

private const val CHECKS_KEY = "${SIPAKAMASE_DATA_PREFIX}checks"
private const val HOUR = 3_600L
private const val DAY = 24 * HOUR
private const val OPENED_GAP = 15 * 60L

/** After no answer. The scheduler waits by itself too, but not after every kind of failure. */
internal const val FAILED_GAP = 15 * 60L

/** A phone wakes a little early at times. */
private const val SLACK = 300L

/** How long a daily page that Sulo cannot read is left alone. */
private const val ODD_GAP = 6 * HOUR

/** The config's slowest-to-fastest setting when nobody touched it: then the times here hold as they are. */
private const val NORMAL_PACE_MIN = 180

@Serializable
internal data class ChecksState(
    /** The local day of [count]. */
    val day: String = "",
    val count: Int = 0,
    val pulledAt: Long? = null,
    /** The last answer to someone signed in, also one that could not be read. */
    val answeredAt: Map<Fragment, Long> = emptyMap(),
    /** The last read that got no answer; null once one came. */
    val failedAt: Long? = null,
) {
    fun countOn(today: String): Int = if (day == today) count else 0
}

internal suspend fun readChecks(store: KeyValueStore): ChecksState = store.readJson<ChecksState>(CHECKS_KEY) ?: ChecksState()

internal suspend fun writeChecks(store: KeyValueStore, state: ChecksState): Unit = store.writeJson(CHECKS_KEY, state)

public enum class SipakamaseCheckKind {
    /** Not connected, stopped by the config, or paused. */
    OFF,

    /** Everything is new enough, or the day is used up. */
    FRESH,
    READ,
    NEEDS_LOGIN,
    NOT_REACHED,
}

public class SipakamaseCheck internal constructor(public val kind: SipakamaseCheckKind, /** What was read, also when it stopped early. */ public val read: List<Fragment>)

internal fun limitFor(cause: CheckCause): Int = if (cause == CheckCause.PULLED) NativeLimits.CAMPUS_DAILY_READS else NativeLimits.CAMPUS_AUTO_READS

internal class Pace(
    val cause: CheckCause,
    val isDay: Boolean,
    /** The config's interval: twice the usual one makes every wait twice as long. */
    val configMin: Int,
    /** From [safeGap]. */
    val safeSec: Long?,
)

/** The pages to read now, in their order. */
internal fun duePages(data: SipakamaseData, state: ChecksState, pace: Pace, now: Long): List<Fragment> {
    fun slowed(seconds: Long) = seconds * pace.configMin / NORMAL_PACE_MIN
    // A clock that was set back must not keep anything waiting.
    fun isOlder(at: Long?, gap: Long) = at == null || now - at !in 0 until gap
    val runningGap = when {
        pace.cause == CheckCause.PULLED -> 0
        pace.cause == CheckCause.OPENED -> slowed(OPENED_GAP)
        data.isWaiting && pace.isDay -> slowed(HOUR) - SLACK
        // A session that ended sooner than this is asked for sooner, but never past the pace of the day.
        else -> minOf(slowed(3 * HOUR), maxOf(slowed(HOUR), pace.safeSec ?: Long.MAX_VALUE)) - SLACK
    }
    val changedAt = data.changedAt[Fragment.RUNNING]
    return Fragment.entries.filter { page ->
        val answered = state.answeredAt[page]
        if (page == Fragment.RUNNING) return@filter isOlder(answered, runningGap)
        val isBehind = changedAt != null && (answered == null || answered < changedAt)
        isBehind || isOlder(data.readAt[page], slowed(DAY) - SLACK) && isOlder(answered, slowed(ODD_GAP))
    }
}
