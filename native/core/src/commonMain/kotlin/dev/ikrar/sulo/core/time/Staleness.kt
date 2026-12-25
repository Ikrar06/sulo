package dev.ikrar.sulo.core.time

import dev.ikrar.sulo.core.request.Limits

/** Whole hours since the last successful sync, or null if there never was one. */
public fun hoursSince(lastSyncAt: Long?, now: Long): Int? {
    if (lastSyncAt == null || lastSyncAt <= 0) return null
    return maxOf(0, (now - lastSyncAt).floorDiv(3600L)).toInt()
}

/** The screen must say data is stale instead of letting an empty list look like "no tasks". */
public fun isStale(lastSyncAt: Long?, now: Long, thresholdHours: Int = Limits.STALE_WARNING_H): Boolean {
    if (lastSyncAt == null || lastSyncAt <= 0) return true
    return now - lastSyncAt > thresholdHours * 3600L
}
