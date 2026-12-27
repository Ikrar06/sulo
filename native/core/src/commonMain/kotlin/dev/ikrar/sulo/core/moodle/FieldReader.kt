package dev.ikrar.sulo.core.moodle

import dev.ikrar.sulo.core.json.asArray
import dev.ikrar.sulo.core.json.asBoolean
import dev.ikrar.sulo.core.json.asInteger
import dev.ikrar.sulo.core.json.asNumber
import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.net.isPlainNumber
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/**
 * Reads the fields of an answer and notes every one that has another shape, by path and never by value. A field that
 * is wrong gives a stand-in, which is thrown away with the whole answer as soon as anything was noted.
 */
internal class FieldReader(private val fields: JsonObject, private val path: String, private val problems: MutableList<String>) {
    private val problemsBefore = problems.size

    /** Nothing in these fields was wrong so far. */
    val isFine: Boolean get() = problems.size == problemsBefore

    private fun at(name: String): String = if (path.isEmpty()) name else "$path.$name"

    fun problem(name: String, code: String = WRONG_TYPE) { problems += "${at(name)}: $code" }

    private fun <T : Any> read(name: String, standIn: T, value: T?): T {
        if (value == null) problem(name)
        return value ?: standIn
    }

    fun has(name: String): Boolean = name in fields

    fun text(name: String): String = read(name, "", fields[name].asText())
    fun boolean(name: String): Boolean = read(name, false, fields[name].asBoolean())
    fun number(name: String): Double = read(name, 0.0, fields[name].asNumber())
    fun integer(name: String): Long = read(name, 0L, fields[name].asInteger())

    /** An integer of [least] or more: a time, or an id that must be positive. */
    fun integerFrom(least: Long, name: String): Long {
        val value = integer(name)
        if (fields[name].asInteger() != null && value < least) problem(name, TOO_SMALL)
        return value
    }

    fun id(name: String): Long = idOf(fields[name]) ?: 0L.also { problem(name, "invalid_union") }

    fun texts(name: String): List<String> = array(name) { index, value ->
        value.asText() ?: "".also { problem("$name.$index") }
    }

    fun ids(name: String): List<Long> = array(name) { index, value ->
        idOf(value) ?: 0L.also { problem("$name.$index", "invalid_union") }
    }

    /** Absent is fine, null is not. */
    fun textIfPresent(name: String): String? = if (has(name)) text(name) else null

    /** Null is fine, absent is not. */
    fun textOrNull(name: String): String? = if (fields[name] is JsonNull) null else text(name)

    /** Whatever is there, without a complaint when it is something else. */
    fun plainTextOf(name: String): String? = fields[name].asText()

    fun integerOrNull(name: String): Long? = if (fields[name] is JsonNull) null else integer(name)

    /** Absent and null are both fine. */
    fun textIfAny(name: String): String? = if (has(name)) textOrNull(name) else null

    fun numberIfAny(name: String): Double? = if (has(name) && fields[name] !is JsonNull) number(name) else null

    fun integerIfAny(name: String): Long? = if (has(name)) integerOrNull(name) else null

    /** False when it is absent or null: Moodle leaves out what does not apply. */
    fun flagIfAny(name: String): Boolean = has(name) && fields[name] !is JsonNull && boolean(name)

    /** When it is missing, that is the one problem to note, not everything that should have been in it. */
    fun child(name: String): FieldReader = fields[name].asObject()?.let { FieldReader(it, at(name), problems) }
        ?: FieldReader(NOTHING, at(name), mutableListOf()).also { problem(name) }

    fun childOrNull(name: String): FieldReader? = if (fields[name] is JsonNull) null else child(name)

    fun <T : Any> list(name: String, readItem: FieldReader.() -> T): List<T> = array(name) { index, value ->
        value.asObject()?.let { FieldReader(it, at("$name.$index"), problems).readItem() } ?: null.also { problem("$name.$index") }
    }.filterNotNull()

    private fun <T> array(name: String, readItem: (Int, JsonElement) -> T): List<T> =
        fields[name].asArray()?.mapIndexed(readItem) ?: emptyList<T>().also { problem(name) }

    internal companion object {
        const val WRONG_TYPE = "invalid_type"
        const val TOO_SMALL = "too_small"
        private val NOTHING = JsonObject(emptyMap())
    }
}

private const val MAX_ID_DIGITS = 15

/** Moodle writes some ids as text, straight from its database. */
internal fun idOf(value: JsonElement?): Long? =
    value.asInteger() ?: value.asText()?.takeIf { isPlainNumber(it, MAX_ID_DIGITS) }?.toLong()
