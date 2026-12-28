package dev.ikrar.sulo.core.device

import dev.ikrar.sulo.core.platform.KeyValueStore
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * One file for each key, in a folder of its own that no backup may include. One per app. A file that is there but
 * cannot be read throws: answering "nothing" would let the next write replace what the student has.
 */
public class FileStore(private val folder: File) : KeyValueStore {
    private val turn = Mutex()
    private var known: Map<String, String>? = null

    override suspend fun get(key: String): String? = locked { all()[key] }

    override suspend fun set(key: String, value: String): Unit = locked {
        val before = all()
        if (before[key] == value) return@locked
        writeWhole(fileOf(key)) { it.write(value.toByteArray()) }
        known = before + (key to value)
    }

    override suspend fun remove(keys: List<String>): Unit = locked {
        val before = all()
        for (key in keys.filter(before::containsKey)) {
            val file = fileOf(key)
            check(file.delete() || !file.exists()) { "cannot delete" }
            known = known.orEmpty() - key
        }
    }

    override suspend fun keys(prefix: String): List<String> = locked { all().keys.filter { it.startsWith(prefix) } }

    /** Read once: only this class writes here. */
    private fun all(): Map<String, String> = known ?: read().also { known = it }

    private fun read(): Map<String, String> {
        folder.mkdirs()
        val files = checkNotNull(folder.listFiles()) { "cannot open the folder" }
        return files.filter { it.name.endsWith(ENDING) }.associate { URLDecoder.decode(it.name.removeSuffix(ENDING), "UTF-8") to it.readText() }
    }

    private fun fileOf(key: String) = File(folder, URLEncoder.encode(key, "UTF-8") + ENDING)

    private suspend fun <T> locked(task: () -> T): T = withContext(Dispatchers.IO) { turn.withLock { task() } }

    private companion object {
        const val ENDING = ".json"
    }
}
