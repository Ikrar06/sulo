package dev.ikrar.sulo.core.remote

import dev.ikrar.sulo.core.json.asBoolean
import dev.ikrar.sulo.core.json.asInteger
import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.json.parseJson
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

private const val MESSAGE_MAX = 500

/** Section, group and name of every switch that must be readable for the file to count at all. */
private val SWITCHES = listOf(
    Triple("mobile", "backgroundKeepAlive", "enabled"),
    Triple("mobile", "materials", "enabled"),
    Triple("extension", "backgroundWatch", "enabled"),
    Triple("sources", "sipakamase", "enabled"),
    Triple("sources", "sipakamase", "keep"),
    Triple("sources", "neosia", "scheduledVisit"),
    Triple("sources", "neosia", "autoSignIn"),
    Triple("sources", "sipakamase", "autoSignIn"),
    Triple("sources", "sikola", "autoSignIn"),
)

/** Absent is fine. A switch that is there but not true or false is never permission: it spoils the whole file. */
private fun areSwitchesReadable(root: JsonObject): Boolean = SWITCHES.all { (sectionName, groupName, name) ->
    val section = root[sectionName] ?: return@all true
    val group = (section.asObject() ?: return@all false)[groupName] ?: return@all true
    val fields = group.asObject() ?: return@all false
    name !in fields || fields[name].asBoolean() != null
}

/** The file as it was published, or null when it is not valid. The sections are checked by whoever reads them. */
internal fun parseRemoteConfig(text: String, readAt: Long): RemoteConfig? {
    val root = parseJson(text).asObject() ?: return null
    val enabled = root["enabled"].asBoolean() ?: return null
    val interval = root["minIntervalMinutes"].asInteger()?.takeIf { it >= 0 } ?: return null
    val message = if ("message" in root) root["message"].asText() ?: return null else ""
    if (message.length > MESSAGE_MAX || !areSwitchesReadable(root)) return null
    return RemoteConfig(
        enabled, interval.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), message, fetchedAt = readAt, okAt = readAt,
        root["mobile"], root["sources"], root["announcement"], root["write"],
        root["broadcasts"], root["themes"], root["rollout"],
    )
}

// Fields inside a section: one that is missing, of another type or out of range takes its default.

internal fun JsonObject?.switch(name: String, default: Boolean): Boolean = this?.get(name).asBoolean() ?: default

internal fun JsonObject?.numberIn(name: String, range: IntRange, default: Int): Int =
    this?.get(name).asInteger()?.takeIf { it >= range.first && it <= range.last }?.toInt() ?: default

internal fun JsonElement?.child(name: String): JsonObject? = asObject()?.get(name).asObject()

/** A text the config carries in both languages. */
public data class BothLanguages(val id: String, val en: String)
