package dev.ikrar.sulo.core.neosia

import dev.ikrar.sulo.core.json.asNumber
import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.net.Address
import dev.ikrar.sulo.core.net.asciiLowercase
import dev.ikrar.sulo.core.net.isPlainNumber
import dev.ikrar.sulo.core.net.roundHalfUp
import dev.ikrar.sulo.core.text.isSpace
import dev.ikrar.sulo.core.text.isWordChar
import dev.ikrar.sulo.core.text.trimSpace
import kotlin.math.abs
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val MAX_TAIL = 2

private fun segmentsOf(path: String): List<String> = path.split('/').filter { it.isNotEmpty() }

/** An id after the path: "123", "20251" or a uuid. */
private fun isIdSegment(text: String): Boolean =
    isPlainNumber(text, 12) || text.length in 8..40 && text.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' || it == '-' }

/**
 * Which answer this address gives, or null when Sulo must not read it. The path is compared from its start, so
 * "belanja_krs/max_sks" is never taken for "belanja_krs". The query is not looked at.
 */
public fun neosiaEndpointOf(url: String): NeosiaEndpoint? {
    val address = Address.parse(url) ?: return null
    if (address.origin.substringBefore(':') != "https" || address.origin.substringAfter("://").substringBefore(':') != NEOSIA_API_HOST) return null
    val segments = segmentsOf(address.path)
    if (NEVER_READ_PATHS.any { never -> segments.windowed(segmentsOf(never).size).any { it == segmentsOf(never) } }) return null
    return NeosiaEndpoint.entries.sortedByDescending { it.path.size }.firstOrNull { endpoint ->
        val tail = segments.drop(endpoint.path.size)
        segments.take(endpoint.path.size) == endpoint.path && tail.size <= MAX_TAIL && tail.all(::isIdSegment)
    }
}

/** Numbers this large are identifiers, never a grade or a count. */
private const val MAX_VALUE = 1e12
private val EMAIL = Regex("[^ @]+@[^ @]+\\.[^ @]+")

/** Where [length] characters in a row are digits, starting at [from]. */
private fun String.hasDigits(from: Int, length: Int): Boolean =
    from + length <= this.length && (from until from + length).all { this[it] in '0'..'9' }

/** A student number, a national or employee number, a phone number or an amount of money starts at [at]. */
private fun String.isPrivateAt(at: Int): Boolean {
    val startsWord = at == 0 || !isWordChar(this[at - 1])
    fun studentNumber() = startsWord && (this[at] in 'a'..'z' || this[at] in 'A'..'Z') && hasDigits(at + 1, 9) && (at + 10 == length || !isWordChar(this[at + 10]))
    fun phone() = startsWith("+62", at) && hasDigits(at + 3, 7) || startsWord && startsWith("08", at) && hasDigits(at + 2, 7)
    fun money(): Boolean {
        if (!startsWord || !regionMatches(at, "rp", 0, 2, ignoreCase = true)) return false
        val dot = if (getOrNull(at + 2) == '.') at + 3 else at + 2
        val amount = if (getOrNull(dot)?.let(::isSpace) == true) dot + 1 else dot
        return hasDigits(amount, 1)
    }
    return hasDigits(at, 15) || studentNumber() || phone() || money()
}

/** Never kept, whatever field it sits in: a field may move or change its meaning. */
private fun isPrivate(text: String): Boolean =
    text.indices.any(text::isPrivateAt) || EMAIL.containsMatchIn(text.map { if (isSpace(it)) ' ' else it }.joinToString(""))

/** A number the way JavaScript writes it: 3 and never 3.0. */
internal fun numberJson(value: Double): JsonPrimitive =
    if (value % 1.0 == 0.0 && abs(value) < MAX_VALUE) JsonPrimitive(value.toLong()) else JsonPrimitive(value)

private fun plainOf(value: JsonElement): JsonElement? {
    if (value !is JsonPrimitive) return null
    if (value is JsonNull) return value
    if (value.isString) return value.takeIf { it.content.length <= MAX_STRING && !isPrivate(it.content) }
    if (value.content == "true" || value.content == "false") return value
    return value.asNumber()?.takeIf { abs(it) < MAX_VALUE }?.let(::numberJson)
}

private val CREDIT_TEXT = Regex("[0-9]{1,3}(?:[.,][0-9]+)?")

private fun creditsOf(value: JsonElement?): Double? =
    value.asNumber() ?: value.asText()?.trimSpace()?.takeIf(CREDIT_TEXT::matches)?.replace(',', '.')?.toDouble()

private fun JsonElement.opened(): List<JsonElement> = if (this is JsonArray) take(MAX_ITEMS) else listOf(this)

/** The sum of the numbers at a path, lists walked; null when there are none. */
private fun sumAt(from: JsonObject, path: List<String>): Double? {
    if (path.any { it in DROPPED_FIELDS }) return null
    val found = path.fold(listOf<JsonElement>(from)) { level, name -> level.mapNotNull { (it as? JsonObject)?.get(name) }.flatMap { it.opened() } }
    val numbers = found.mapNotNull(::creditsOf).filter { abs(it) < MAX_VALUE }
    return if (numbers.isEmpty()) null else roundHalfUp(numbers.sum() * 100) / 100.0
}

private fun isMapKey(text: String): Boolean = text.length in 1..16 && text.all { isWordChar(it) || it == '-' }

/** The kept part of [value]; null means it is dropped. */
internal fun project(kept: Kept, value: JsonElement, depth: Int = 0): JsonElement? {
    if (depth > MAX_DEPTH) return null
    return when (kept) {
        Kept.Plain -> plainOf(value)
        is Kept.Sum -> creditsOf(value)?.let(::numberJson)
        is Kept.Each -> (value as? JsonArray)?.let { list -> JsonArray(list.take(MAX_ITEMS).mapNotNull { project(kept.item, it, depth + 1) }) }
        is Kept.Fields -> (value as? JsonObject)?.let { projectFields(kept, it, depth) }
    }
}

private fun projectFields(kept: Kept.Fields, value: JsonObject, depth: Int): JsonObject {
    val out = mutableMapOf<String, JsonElement>()
    for ((name, spec) in kept.named) {
        if (name.asciiLowercase() in DROPPED_FIELDS) continue
        // A sum that was already made stays as it is.
        val part = if (spec is Kept.Sum) (sumAt(value, spec.path) ?: creditsOf(value[name]))?.let(::numberJson) else value[name]?.let { project(spec, it, depth + 1) }
        part?.let { out[name] = it }
    }
    if (kept.others != null) {
        for ((name, child) in value.entries.take(MAX_ITEMS)) {
            if (!isMapKey(name) || name.asciiLowercase() in DROPPED_FIELDS || name in out) continue
            project(kept.others, child, depth + 1)?.let { out[name] = it }
        }
    }
    return JsonObject(out)
}

private val WRAPPERS = listOf("data", "result", "results")

/**
 * Whether a list that was there [before] is gone from its place: NEOSIA then changed, although other fields are still
 * known. A whole part that is gone is no such change, for a new semester starts without a KRS.
 */
internal fun hasLostList(before: JsonObject, now: JsonObject): Boolean = before.any { (name, old) ->
    val new = now[name]
    old is JsonArray && new !is JsonArray || old is JsonObject && new is JsonObject && hasLostList(old, new)
}

/**
 * The kept part of a whole answer, which may sit under "data" or "result", two levels down at most. Null when none of
 * the known fields is there: then NEOSIA changed, and nothing of the answer is kept.
 */
public fun projectNeosia(endpoint: NeosiaEndpoint, answer: JsonElement): JsonObject? {
    var candidate = answer as? JsonObject ?: return null
    repeat(3) {
        if (endpoint.kept.named.keys.any { it in candidate }) return projectFields(endpoint.kept, candidate, 0)
        candidate = WRAPPERS.firstOrNull { it in candidate }?.let { candidate[it] as? JsonObject } ?: return null
    }
    return null
}
