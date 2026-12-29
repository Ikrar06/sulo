package dev.ikrar.sulo.core.device

import dev.ikrar.sulo.core.platform.KeyValueStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

private const val NAME = "data"

/**
 * Data that may only lie on the phone encrypted: all of it in one sealed file, so what belongs together is never half
 * written. When the key is gone for good so is the data, and it is read again from its site.
 */
public class SealedStore(private val files: SealedTexts) : KeyValueStore {
    private val turn = Mutex()
    private var known: Map<String, String>? = null

    override suspend fun get(key: String): String? = locked { all()[key] }
    override suspend fun keys(prefix: String): List<String> = locked { all().keys.filter { it.startsWith(prefix) } }
    override suspend fun set(key: String, value: String): Unit = locked { keep(all() + (key to value)) }
    override suspend fun remove(keys: List<String>): Unit = locked { keep(all() - keys.toSet()) }

    /** Without opening it first: deleting must also work when the phone's Keystore does not. */
    override suspend fun clear(kept: Set<String>): Unit = locked {
        files.write(NAME, null)
        known = emptyMap()
    }

    private fun all(): Map<String, String> = known ?: files.read(NAME)?.let { Json.decodeFromString<Map<String, String>>(it) }.orEmpty().also { known = it }

    private fun keep(next: Map<String, String>) {
        if (next == known) return
        files.write(NAME, if (next.isEmpty()) null else Json.encodeToString(next))
        known = next
    }

    private suspend fun <T> locked(task: () -> T): T = withContext(Dispatchers.Default) { turn.withLock { task() } }
}

/** One store to the core; what starts with [prefix] goes to [sealed] and nowhere else. */
public class SplitStore(private val plain: KeyValueStore, private val sealed: KeyValueStore, private val prefix: String) : KeyValueStore {
    private fun storeOf(key: String) = if (key.startsWith(prefix)) sealed else plain

    override suspend fun get(key: String): String? = storeOf(key).get(key)
    override suspend fun set(key: String, value: String): Unit = storeOf(key).set(key, value)
    override suspend fun keys(prefix: String): List<String> = plain.keys(prefix) + sealed.keys(prefix)

    override suspend fun remove(keys: List<String>) {
        for ((store, own) in keys.groupBy(::storeOf)) store.remove(own)
    }

    /** Tries both before it says that one could not be deleted. */
    override suspend fun clear(kept: Set<String>) {
        try {
            sealed.clear(kept)
        } finally {
            plain.clear(kept)
        }
    }
}
