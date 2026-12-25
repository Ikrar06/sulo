package dev.ikrar.sulo.core.json

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Integers beyond this lose digits in JavaScript, and Zod's int() refuses them. */
private const val MAX_SAFE_INTEGER = 9_007_199_254_740_991.0

/**
 * JSON exactly as JSON.parse reads it, or null. The library alone accepts a few things JavaScript refuses (a bare
 * word, "01", a raw line break inside a string), and an answer it reads differently would be a silent wrong answer.
 */
internal fun parseJson(text: String): JsonElement? {
    if (hasRawControlCharacter(text)) return null
    val element = try {
        Json.parseToJsonElement(text)
    } catch (_: SerializationException) {
        return null
    }
    return element.takeIf(::isStrict)
}

private fun hasRawControlCharacter(text: String): Boolean {
    var inString = false
    var escaped = false
    for (char in text) {
        when {
            escaped -> escaped = false
            inString && char == '\\' -> escaped = true
            char == '"' -> inString = !inString
        }
        if (char < ' ' && (inString || char != '\n' && char != '\r' && char != '\t')) return true
    }
    return false
}

private fun isStrict(element: JsonElement): Boolean = when (element) {
    is JsonObject -> element.values.all(::isStrict)
    is JsonArray -> element.all(::isStrict)
    is JsonNull -> true
    is JsonPrimitive -> element.isString || element.content == "true" || element.content == "false" || isJsonNumber(element.content)
}

private fun isJsonNumber(text: String): Boolean {
    var i = if (text.startsWith('-')) 1 else 0
    fun digits(): Int {
        val start = i
        while (i < text.length && text[i] in '0'..'9') i += 1
        return i - start
    }
    val leadingZero = i < text.length && text[i] == '0'
    val whole = digits()
    if (whole == 0 || leadingZero && whole > 1) return false
    if (i < text.length && text[i] == '.') {
        i += 1
        if (digits() == 0) return false
    }
    if (i < text.length && (text[i] == 'e' || text[i] == 'E')) {
        i += 1
        if (i < text.length && (text[i] == '+' || text[i] == '-')) i += 1
        if (digits() == 0) return false
    }
    return i == text.length
}

// Readers with Zod's rules: the text "12" is not a number, 1 is not true, and null is not absent.

internal fun JsonElement?.asObject(): JsonObject? = this as? JsonObject

internal fun JsonElement?.asArray(): JsonArray? = this as? JsonArray

internal fun JsonElement?.asText(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

internal fun JsonElement?.asBoolean(): Boolean? =
    (this as? JsonPrimitive)?.takeIf { !it.isString && it !is JsonNull }?.content?.toBooleanStrictOrNull()

/** z.number(): any finite number. */
internal fun JsonElement?.asNumber(): Double? {
    val primitive = (this as? JsonPrimitive)?.takeIf { !it.isString && it !is JsonNull } ?: return null
    return primitive.content.toDoubleOrNull()?.takeIf { it.isFinite() }
}

/** z.number().int(): a whole number JavaScript can hold, also when it is written "1.0" or "1e3". */
internal fun JsonElement?.asInteger(): Long? {
    val number = asNumber() ?: return null
    return if (number % 1.0 == 0.0 && number >= -MAX_SAFE_INTEGER && number <= MAX_SAFE_INTEGER) number.toLong() else null
}
