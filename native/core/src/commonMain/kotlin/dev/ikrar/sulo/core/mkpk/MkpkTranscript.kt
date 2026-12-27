package dev.ikrar.sulo.core.mkpk

import dev.ikrar.sulo.core.json.asBoolean
import dev.ikrar.sulo.core.json.asNumber
import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.neosia.NEOSIA_DATA_PREFIX
import dev.ikrar.sulo.core.neosia.NeosiaEndpoint
import dev.ikrar.sulo.core.neosia.NeosiaSnapshot
import dev.ikrar.sulo.core.neosia.amount
import dev.ikrar.sulo.core.neosia.rows
import dev.ikrar.sulo.core.neosia.snapshotKey
import dev.ikrar.sulo.core.neosia.words
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.prefs.MkpkLoad
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

private const val TRANSCRIPT_KEY = "${NEOSIA_DATA_PREFIX}mkpk:transcript"
private const val VERSION = 1

/**
 * What the MKPK card needs of the transcript, kept beside it and without any grade, so the card never has to open the
 * transcript itself.
 */
@Serializable
public data class MkpkTranscript(
    val v: Int,
    /** When the transcript came in. */
    val at: Long,
    val passed: List<MkpkCourse>,
    /** How often each faculty's letter stands in the course codes, without "U". */
    val letters: Map<String, Int>,
    /** The curriculum has MKPK. */
    val k23: Boolean,
)

/** Failed, pending (Peraturan Rektor 29/UN4.1/2023, article 41) and withdrawn. Every other letter passes. */
private val NOT_PASSED = setOf("E", "T", "K")

/** An older attempt that NEOSIA no longer counts. */
private fun isUnused(row: JsonObject): Boolean {
    val value = row["is_used"]
    return value.asBoolean() == false || value.asNumber() == 0.0 || value.asText() == "0"
}

private fun passedCourse(row: JsonObject): MkpkCourse? {
    val course = mkpkCourse(row.words("kode_mata_kuliah"), row.words("nama_mata_kuliah")) ?: return null
    val grade = row.words("nilai_huruf")?.uppercase()
    if (isUnused(row) || grade == null || grade in NOT_PASSED) return null
    return course.copy(credits = row.amount("sks")?.takeIf { it >= 0 } ?: course.credits)
}

/** Null when the answer holds no transcript. */
internal fun mkpkTranscript(data: JsonElement?, at: Long): MkpkTranscript? {
    if ((data as? JsonObject)?.get("transkrip") !is JsonArray) return null
    val rows = data.rows("transkrip")
    val codes = rows.map { it.words("kode_mata_kuliah") }
    return MkpkTranscript(
        VERSION, at,
        passed = rows.mapNotNull(::passedCourse).associateBy { it.code }.values.sortedBy { it.code },
        letters = codes.mapNotNull(::facultyLetter).filter { it != "U" }.groupingBy { it }.eachCount(),
        k23 = codes.any(::hasMkpkCurriculum),
    )
}

internal suspend fun writeMkpkTranscript(store: KeyValueStore, data: JsonElement?, at: Long): MkpkTranscript? =
    mkpkTranscript(data, at)?.also { store.writeJson(TRANSCRIPT_KEY, it) }

/** Made once from the transcript when that came in before this summary existed. */
public suspend fun readMkpkTranscript(store: KeyValueStore): MkpkTranscript? {
    store.readJson<MkpkTranscript>(TRANSCRIPT_KEY)?.takeIf { it.v == VERSION }?.let { return it }
    val snapshot = store.readJson<NeosiaSnapshot>(snapshotKey(NeosiaEndpoint.TRANSCRIPT))?.takeIf { it.hasData } ?: return null
    return writeMkpkTranscript(store, snapshot.data, snapshot.seenAt)
}

private const val MIN_CODES = 3

/** Medicine, dentistry, public health, pharmacy and nursing. */
private val HEALTH = setOf("C", "J", "K", "N", "R")
private val OTHERS = setOf("A", "B", "D", "E", "F", "G", "H", "I", "L", "M")

/**
 * A guess from the course codes, because Unhas lists no study programs per cluster. Only to suggest: it counts once the
 * student confirms it. Null when the codes are few, divided, or of a faculty that is not known (O and Q).
 */
public fun estimatedLoad(letters: Map<String, Int>): MkpkLoad? {
    val counted = letters.filter { (letter, count) -> letter != "U" && count > 0 }
    if (counted.values.sum() < MIN_CODES) return null
    val letter = counted.entries.filter { it.value == counted.values.max() }.singleOrNull()?.key
    return if (letter in HEALTH) MkpkLoad.TEN else if (letter in OTHERS) MkpkLoad.TWENTY else null
}
