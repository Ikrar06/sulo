package dev.ikrar.sulo.core.support

import dev.ikrar.sulo.core.platform.FileFolder
import dev.ikrar.sulo.core.platform.FileShelf
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.secret.SecretSlot
import dev.ikrar.sulo.core.secret.SecretVault
import java.io.File
import java.text.Collator
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private val repository = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "pnpm-workspace.yaml").exists() }

/** A golden file, written by apps/extension/tests/core-vectors-*.test.ts or already shared with 1.2.0. */
fun vectors(path: String): JsonObject = Json.parseToJsonElement(File(repository, path).readText()).jsonObject

fun coreVectors(module: String): JsonObject = vectors("native/core/vektor/$module.json")

/** Runs every case of a group and reports all that disagree, not only the first. */
fun JsonObject.checkEach(group: String, check: (input: JsonElement, expected: JsonElement) -> Unit) {
    val cases = getValue(group).jsonArray
    assertTrue(cases.isNotEmpty(), "$group is empty")
    val wrong = cases.mapNotNull { case ->
        val input = case.jsonObject.getValue("in")
        runCatching { check(input, case.jsonObject.getValue("out")) }.exceptionOrNull()?.let { "$input: $it" }
    }
    assertTrue(wrong.isEmpty(), "$group: ${wrong.size} of ${cases.size} disagree\n${wrong.take(8).joinToString("\n")}")
}

operator fun JsonElement.get(name: String): JsonElement = jsonObject[name] ?: JsonNull
operator fun JsonElement.get(index: Int): JsonElement = jsonArray[index]
val JsonElement.text: String get() = jsonPrimitive.content
val JsonElement.textOrNull: String? get() = if (this is JsonNull) null else jsonPrimitive.contentOrNull
val JsonElement.long: Long get() = jsonPrimitive.content.toLong()
val JsonElement.longOrNull: Long? get() = if (this is JsonNull) null else long
val JsonElement.int: Int get() = jsonPrimitive.content.toInt()
val JsonElement.intOrNull: Int? get() = if (this is JsonNull) null else int
val JsonElement.double: Double get() = jsonPrimitive.content.toDouble()
val JsonElement.bool: Boolean get() = jsonPrimitive.content.toBooleanStrict()

/** Without the keys that hold null: TypeScript writes some of them, Kotlin leaves an absent field out. */
fun JsonElement.withoutNulls(): JsonElement = when (this) {
    is JsonObject -> JsonObject(filterValues { it !is JsonNull }.mapValues { it.value.withoutNulls() })
    is JsonArray -> JsonArray(map { it.withoutNulls() })
    else -> this
}

/** Numbers as numbers, because Kotlin writes 85.0 where TypeScript writes 85, and without the keys that hold null. */
fun JsonElement.plain(): JsonElement = when {
    this is JsonObject -> JsonObject(filterValues { it !is JsonNull }.mapValues { it.value.plain() })
    this is JsonArray -> JsonArray(map { it.plain() })
    this is JsonPrimitive && !isString -> contentOrNull?.toDoubleOrNull()?.let(::JsonPrimitive) ?: this
    else -> this
}

inline fun <reified T> JsonElement.read(): T = Json.decodeFromJsonElement(this)

inline fun <reified T> assertSame(expected: JsonElement, actual: T, what: String = "") =
    assertEquals(expected.plain(), Json.encodeToJsonElement(actual).plain(), what)

/** The platform's own order of names, which the core is given. */
val NAMES: Comparator<String> = Collator.getInstance(Locale.forLanguageTag("id")).let { order -> Comparator { a, b -> order.compare(a, b) } }

class MemoryVault : SecretVault {
    var data: Map<SecretSlot, Secret> = emptyMap()
        private set

    override suspend fun read(slot: SecretSlot): Secret? = data[slot]
    override suspend fun write(slot: SecretSlot, secret: Secret) {
        data = data + (slot to secret)
    }
    override suspend fun remove(slots: List<SecretSlot>) {
        data = data - slots.toSet()
    }
}

class MemoryStore(initial: Map<String, String> = emptyMap()) : KeyValueStore {
    var data: Map<String, String> = initial
        private set

    override suspend fun get(key: String): String? = data[key]
    override suspend fun set(key: String, value: String) {
        data = data + (key to value)
    }
    override suspend fun remove(keys: List<String>) {
        data = data - keys.toSet()
    }
    override suspend fun keys(prefix: String): List<String> = data.keys.filter { it.startsWith(prefix) }

    fun json(key: String): JsonElement = data[key]?.let(Json::parseToJsonElement) ?: JsonNull
}

class MemoryShelf : FileShelf {
    val files = mutableMapOf<Pair<FileFolder, String>, ByteArray>()

    override suspend fun names(folder: FileFolder): List<String> = files.keys.filter { it.first == folder }.map { it.second }
    override suspend fun read(folder: FileFolder, name: String): ByteArray? = files[folder to name]
    override suspend fun remove(folder: FileFolder, names: List<String>) = names.forEach { files.remove(folder to it) }

    /** What the platform does with an answer that is a file. */
    fun keep(request: HttpRequest, bytes: ByteArray, headers: Map<String, String> = emptyMap()): HttpReply {
        val save = checkNotNull(request.save)
        check(save.name.all { it.isLetterOrDigit() || it == '.' || it == '-' })
        files[save.folder to save.name] = bytes
        save.progress.report(bytes.size.toLong())
        return HttpReply(HttpReplyKind.ANSWER, 200, headers, savedBytes = bytes.size.toLong())
    }
}
