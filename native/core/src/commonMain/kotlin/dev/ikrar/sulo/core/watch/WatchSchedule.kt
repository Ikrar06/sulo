package dev.ikrar.sulo.core.watch

import dev.ikrar.sulo.core.remote.KeepAlive
import dev.ikrar.sulo.core.request.Limits

/** From 06.00 to 22.59 on the device. */
private val DAY = 6 * 60 until 23 * 60

/** Past the day's soft limit the checks by day slow down to this. */
private const val SOFT_DAY_INTERVAL_MIN = 40

/** The device and the shared budget at the moment of a check. */
public data class CheckContext(
    val minuteOfDay: Int,
    /** The phone's own battery saver is on. */
    val isSavingPower: Boolean,
    val postsToday: Int,
    val callsToday: Int,
) {
    internal val isDay: Boolean get() = minuteOfDay in DAY
    internal val isPastSoftLimit: Boolean get() = postsToday >= Limits.SOFT_DAILY_POSTS
}

/** Done for today: what is left of the budget is for what the user does. */
public fun isWatchDone(postsToday: Int, callsToday: Int): Boolean =
    postsToday >= Limits.WATCH_STOP_POSTS || callsToday >= Limits.WATCH_STOP_CALLS

public val KeepAlive.softDayIntervalMinutes: Int get() = maxOf(SOFT_DAY_INTERVAL_MIN, dayIntervalMinutes)

/** Null: no check until the budget starts again tomorrow. */
public fun nextDelayMinutes(pace: KeepAlive, context: CheckContext): Int? = when {
    isWatchDone(context.postsToday, context.callsToday) -> null
    context.isSavingPower || !context.isDay -> pace.nightIntervalMinutes
    context.isPastSoftLimit -> pace.softDayIntervalMinutes
    else -> pace.dayIntervalMinutes
}

/** Whether the [dayCheck]th check of the day, counted from 0, also looks at course structures. */
public fun isRadarDue(pace: KeepAlive, context: CheckContext, dayCheck: Int): Boolean =
    !context.isSavingPower && context.isDay && !context.isPastSoftLimit && dayCheck % pace.radarEvery == pace.radarEvery - 1

/** The structures ride along only when the whole batch still fits. */
public fun radarFits(callsToday: Int, baseCalls: Int, radarCalls: Int): Boolean =
    callsToday + baseCalls + radarCalls <= Limits.WATCH_STOP_CALLS

public data class RadarTurn(val courseIds: List<Long>, /** Where the next turn begins. */ val cursor: Int)

public fun pickRadar(courseIds: List<Long>, cursor: Int, most: Int = Limits.RADAR_AUTO_MAX): RadarTurn {
    if (courseIds.isEmpty() || most <= 0) return RadarTurn(emptyList(), 0)
    val start = cursor.mod(courseIds.size)
    val count = minOf(most, courseIds.size)
    return RadarTurn(List(count) { courseIds[(start + it) % courseIds.size] }, (start + count) % courseIds.size)
}

private const val HELD_BACK_SEC = 2 * 3600

public data class CheckTiming(val ranAt: Long, val plannedAt: Long)

/** The phone held the last two checks back for more than two hours each: time to offer help with its battery settings. */
public fun isSleepHelpDue(checks: List<CheckTiming>): Boolean =
    checks.size >= 2 && checks.takeLast(2).all { it.ranAt - it.plannedAt > HELD_BACK_SEC }
