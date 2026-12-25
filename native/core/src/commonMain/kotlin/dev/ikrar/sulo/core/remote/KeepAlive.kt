package dev.ikrar.sulo.core.remote

import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.text.trimSpace
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

private const val MESSAGE_MAX = 200
private val DAY_RANGE = 15..110
private val NIGHT_RANGE = 30..110
private val RADAR_RANGE = 1..6

/** "Pantau tugas baru" as the maintainer allows it: off everywhere, or slower. */
@Serializable
public data class KeepAlive(
    val enabled: Boolean,
    /** From 06.00 to 22.59 on the device. */
    val dayIntervalMinutes: Int,
    val nightIntervalMinutes: Int,
    /** Course structures ride along on every n-th check of the day. */
    val radarEvery: Int,
)

internal val DEFAULT_KEEP_ALIVE = KeepAlive(enabled = true, dayIntervalMinutes = 20, nightIntervalMinutes = 110, radarEvery = 3)

internal fun parseKeepAlive(mobile: JsonElement?): KeepAlive {
    val fields = mobile.child("backgroundKeepAlive")
    val usual = DEFAULT_KEEP_ALIVE
    return KeepAlive(
        fields.switch("enabled", usual.enabled),
        fields.numberIn("dayIntervalMinutes", DAY_RANGE, usual.dayIntervalMinutes),
        fields.numberIn("nightIntervalMinutes", NIGHT_RANGE, usual.nightIntervalMinutes),
        fields.numberIn("radarEvery", RADAR_RANGE, usual.radarEvery),
    )
}

public fun keepAliveOf(config: RemoteConfig): KeepAlive = parseKeepAlive(config.mobile)

/** Shown under the switch while the maintainer has watching off. */
public fun keepAliveMessage(config: RemoteConfig): BothLanguages? {
    val message = config.mobile.child("backgroundKeepAlive").child("message") ?: return null
    val id = message["id"].asText() ?: return null
    val en = message["en"].asText() ?: return null
    if (id.trimSpace().isEmpty() || en.trimSpace().isEmpty()) return null
    return BothLanguages(id.take(MESSAGE_MAX), en.take(MESSAGE_MAX))
}
