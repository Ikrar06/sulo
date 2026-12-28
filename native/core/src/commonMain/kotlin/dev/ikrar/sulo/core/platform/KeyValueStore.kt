package dev.ikrar.sulo.core.platform

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Where the core keeps its data. The app decides what is behind it; the core only asks for these four. Values are
 * JSON text in the same shape 1.2.0 stores, so old data stays readable.
 */
public interface KeyValueStore {
    public suspend fun get(key: String): String?
    public suspend fun set(key: String, value: String)
    public suspend fun remove(keys: List<String>)
    public suspend fun keys(prefix: String): List<String>

    /** Everything but [kept] goes, also what cannot be read any more. */
    public suspend fun clear(kept: Set<String>): Unit = remove(keys("") - kept)
}

/** Unknown keys are dropped, as Zod does. Optional fields that are absent stay absent when written. */
internal val coreJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = false
}

/** Null when nothing is stored, or when what is stored has another shape. */
internal suspend inline fun <reified T> KeyValueStore.readJson(key: String): T? {
    val text = get(key) ?: return null
    return try {
        coreJson.decodeFromString<T>(text)
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}

internal suspend inline fun <reified T> KeyValueStore.writeJson(key: String, value: T): Unit =
    set(key, coreJson.encodeToString(value))
