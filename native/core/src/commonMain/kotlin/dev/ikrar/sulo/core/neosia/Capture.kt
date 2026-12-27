package dev.ikrar.sulo.core.neosia

import dev.ikrar.sulo.core.json.asInteger
import dev.ikrar.sulo.core.json.asNumber
import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.json.parseJson
import dev.ikrar.sulo.core.remote.sha256Hex
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The messages the script on NEOSIA's pages sends. */
public const val CAPTURE_TYPE: String = "sulo:capture:v1"
public const val MAX_CAPTURE_CHARS: Int = 262_144

private const val REPEAT_SECONDS = 5

/** What one of NEOSIA's answers gave; [data] is null when the answer had an unknown shape. */
internal class Capture(val endpoint: NeosiaEndpoint, val data: JsonObject?)

/** The same data always gives the same text, whatever the order of its fields. */
internal fun stableText(value: JsonElement): String = when (value) {
    is JsonArray -> value.joinToString(",", "[", "]", transform = ::stableText)
    is JsonObject -> value.entries.sortedBy { it.key }.joinToString(",", "{", "}") { "${JsonPrimitive(it.key)}:${stableText(it.value)}" }
    JsonNull -> "null"
    is JsonPrimitive -> value.asNumber()?.let(::numberJson)?.content ?: value.toString()
}

/**
 * A message from the page, or null. The page is not trusted: anything that is not exactly what the projection would
 * have left (another field, a private value, a list that is too long) refuses the whole message.
 */
internal fun parseCapture(text: String): Capture? {
    if (text.length > MAX_CAPTURE_CHARS) return null
    val message = parseJson(text).asObject() ?: return null
    val endpoint = NeosiaEndpoint.entries.firstOrNull { it.id == message["endpoint"].asText() } ?: return null
    val isOurs = message["type"].asText() == CAPTURE_TYPE && message["v"].asInteger() == CAPTURE_VERSION && (message["at"].asInteger() ?: 0) > 0
    if (!isOurs) return null
    val known = setOf("type", "v", "endpoint", "at", "status")
    return when (message["status"].asText()) {
        "unknown_shape" -> if (message.keys == known) Capture(endpoint, null) else null
        "ok" -> {
            val data = message["data"].asObject()
            val isExact = data != null && message.keys == known + "data" && stableText(project(endpoint.kept, data) ?: JsonNull) == stableText(data)
            if (isExact) Capture(endpoint, data) else null
        }
        else -> null
    }
}

/** Lets each answer in once: NEOSIA's pages give every answer twice. Remembers a digest, never the data. */
internal class CaptureGate {
    private var recent: Map<String, Long> = emptyMap()

    fun admit(text: String, now: Long): Capture? {
        recent = recent.filterValues { now - it < REPEAT_SECONDS }
        val capture = parseCapture(text) ?: return null
        val key = "${capture.endpoint.id}:${sha256Hex(stableText(capture.data ?: JsonNull))}"
        if (key in recent) return null
        recent = recent + (key to now)
        return capture
    }
}
