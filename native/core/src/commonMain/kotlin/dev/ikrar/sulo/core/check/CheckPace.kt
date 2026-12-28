package dev.ikrar.sulo.core.check

import dev.ikrar.sulo.core.model.RequestSource
import dev.ikrar.sulo.core.model.SyncTrigger
import dev.ikrar.sulo.core.request.NativeLimits

/** The phone at this moment, as the app sees it. */
public data class PhoneState(
    /** Sulo is on the screen. */
    val isOpen: Boolean,
    val isOnline: Boolean,
    /** Wi-Fi, or anything else that does not count the data. */
    val isUnmetered: Boolean,
    val isCharging: Boolean,
    /** The phone's own battery saver is on. */
    val isSavingPower: Boolean,
    /** 0 to 100; null when the phone does not say. */
    val batteryPercent: Int?,
    val minuteOfDay: Int,
)

private const val MINUTE = 60
private const val OPEN_SEC = 2 * MINUTE
private const val OPEN_SAVING_SEC = 10 * MINUTE
private const val PLUGGED_OR_WIFI_SEC = 5 * MINUTE
private const val MOBILE_DATA_SEC = 15 * MINUTE
private const val QUIET_SEC = 60 * MINUTE
private const val LOW_BATTERY_SEC = 120 * MINUTE
private const val LOW_BATTERY_PERCENT = 15

/** From 06.00 to 22.59 on the device. */
private val DAY = 6 * 60 until 23 * 60

internal fun isDaytime(minuteOfDay: Int): Boolean = minuteOfDay in DAY

/**
 * The wait until the next check. The app does the scheduling, and a phone may wake it later than this. Null without
 * internet: then the app checks when the connection is back.
 */
public fun nextCheckSeconds(phone: PhoneState): Int? {
    val isLow = !phone.isCharging && phone.batteryPercent != null && phone.batteryPercent <= LOW_BATTERY_PERCENT
    return when {
        !phone.isOnline -> null
        phone.isOpen -> if (isLow || phone.isSavingPower) OPEN_SAVING_SEC else OPEN_SEC
        isLow -> LOW_BATTERY_SEC
        phone.isSavingPower || phone.minuteOfDay !in DAY -> QUIET_SEC
        phone.isUnmetered || phone.isCharging -> PLUGGED_OR_WIFI_SEC
        else -> MOBILE_DATA_SEC
    }
}

/** Why SIKOLA is looked at now. */
public enum class CheckCause(
    internal val source: RequestSource,
    /** The old way with the web session, for when the token does not work. */
    internal val withSession: SyncTrigger,
    /** Compares everything, and not only what SIKOLA marks as changed. */
    internal val readsAll: Boolean = false,
    /** Data younger than this is left as it is. */
    internal val gapSec: Int = NativeLimits.CHECK_GAP_SEC / 2,
) {
    OPENED(RequestSource.POPUP, SyncTrigger.POPUP, readsAll = true, gapSec = NativeLimits.CHECK_GAP_SEC),

    /** The user pulled the page down. */
    PULLED(RequestSource.MANUAL, SyncTrigger.MANUAL, readsAll = true, gapSec = NativeLimits.PULL_REFRESH_GAP_SEC),

    /** In turns while Sulo is open. */
    ON_SCREEN(RequestSource.WATCH, SyncTrigger.POPUP),

    /** Sulo is not on the screen. The only one that needs "Pantau tugas baru". */
    BACKGROUND(RequestSource.BACKGROUND, SyncTrigger.POPUP),

    /** While Sulo is open. */
    ONLINE_AGAIN(RequestSource.WATCH, SyncTrigger.POPUP),

    /** An attendance screen was closed, or something was handed in: SIKOLA just changed. */
    AFTER_ACTION(RequestSource.POPUP, SyncTrigger.POPUP, gapSec = 0),
}
