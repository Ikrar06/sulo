package dev.ikrar.sulo.core.net

import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import kotlinx.serialization.Serializable

public const val TECH_LOG_KEY: String = "global:techLog"
public const val TECH_LOG_MAX: Int = 300
public const val REQUEST_LOG_MAX: Int = 100

/** One request to SIKOLA: when, which Moodle functions, how it ended. Never an address, an argument or an answer. */
@Serializable
public data class TechLogEntry(val at: Long, val fn: String, val status: String)

/** Newest first. */
internal fun <T> prepend(log: List<T>, entry: T, max: Int): List<T> = (listOf(entry) + log).take(max)

public suspend fun readTechLog(store: KeyValueStore): List<TechLogEntry> =
    store.readJson<List<TechLogEntry>>(TECH_LOG_KEY).orEmpty()

internal suspend fun recordTech(store: KeyValueStore, entry: TechLogEntry) {
    store.writeJson(TECH_LOG_KEY, prepend(readTechLog(store), entry, TECH_LOG_MAX))
}
