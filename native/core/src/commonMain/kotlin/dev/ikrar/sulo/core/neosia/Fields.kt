package dev.ikrar.sulo.core.neosia

import dev.ikrar.sulo.core.json.asBoolean
import dev.ikrar.sulo.core.json.asNumber
import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.text.trimSpace
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

// NEOSIA writes the same field as a number in one place and as a text in another; these read both.

internal fun JsonElement?.child(name: String): JsonObject? = (this as? JsonObject)?.get(name) as? JsonObject

/** The objects of a list; anything else in it is skipped. */
internal fun JsonElement?.rows(name: String): List<JsonObject> = ((this as? JsonObject)?.get(name) as? JsonArray).orEmpty().filterIsInstance<JsonObject>()

internal fun JsonObject?.words(name: String): String? {
    val value = this?.get(name)
    return value.asText()?.trimSpace()?.ifEmpty { null } ?: value.asNumber()?.let { numberJson(it).content }
}

private val NUMBER_TEXT = Regex("-?[0-9]+(?:[.,][0-9]+)?")

/** 3, "3" and "2,5". */
internal fun JsonObject?.amount(name: String): Double? {
    val value = this?.get(name)
    return value.asNumber() ?: value.asText()?.trimSpace()?.takeIf(NUMBER_TEXT::matches)?.replace(',', '.')?.toDouble()
}

/** true, 1, "1" and "true". */
internal fun JsonObject?.flag(name: String): Boolean? {
    val value = this?.get(name)
    return value.asBoolean() ?: when {
        value.asNumber() == 1.0 || value.asText() == "1" || value.asText() == "true" -> true
        value.asNumber() == 0.0 || value.asText() == "0" || value.asText() == "false" -> false
        else -> null
    }
}
