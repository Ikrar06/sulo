package dev.ikrar.sulo.core.device

import dev.ikrar.sulo.core.platform.KeyValueStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val ENDING = ".json"

/**
 * One file for each key, in a folder of its own that no backup includes. One per app. A file that is there but cannot
 * be read throws: answering "nothing" would let the next write replace what the student has.
 */
public class FileStore(private val folder: String) : KeyValueStore {
    private val turn = Mutex()
    private var known: Map<String, String>? = null

    override suspend fun get(key: String): String? = locked { all()[key] }

    override suspend fun set(key: String, value: String): Unit = locked {
        val before = all()
        if (before[key] == value) return@locked
        openFolder(folder)
        writeFile(pathOf(key), value.encodeToByteArray())
        known = before + (key to value)
    }

    override suspend fun remove(keys: List<String>): Unit = locked {
        for (key in keys.filter(all()::containsKey)) {
            deleteFile(pathOf(key))
            known = known.orEmpty() - key
        }
    }

    override suspend fun keys(prefix: String): List<String> = locked { all().keys.filter { it.startsWith(prefix) } }

    /** Read once: only this class writes here. */
    private fun all(): Map<String, String> = known ?: read().also { known = it }

    private fun read(): Map<String, String> = namesIn(folder).filter { it.endsWith(ENDING) }.associate { name ->
        keyOf(name.removeSuffix(ENDING)) to (readFile("$folder/$name") ?: throw PhoneTrouble("gone")).decodeToString()
    }

    private fun pathOf(key: String) = "$folder/${fileNameOf(key)}$ENDING"

    private suspend fun <T> locked(task: () -> T): T = withContext(Dispatchers.IO) { turn.withLock { task() } }
}

/** Letters, digits, "-" and "_" stay; everything else becomes %XX, so a key can never point to another folder. */
internal fun fileNameOf(key: String): String = key.encodeToByteArray().joinToString("") { byte ->
    val sign = (byte.toInt() and 0xFF).toChar()
    if (sign in 'a'..'z' || sign in 'A'..'Z' || sign in '0'..'9' || sign == '-' || sign == '_') "$sign"
    else "%" + (byte.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0')
}

internal fun keyOf(fileName: String): String {
    val bytes = ArrayList<Byte>(fileName.length)
    var at = 0
    while (at < fileName.length) {
        val code = if (fileName[at] == '%') fileName.substring(at + 1, at + 3).toInt(16).also { at += 2 } else fileName[at].code
        bytes += code.toByte()
        at += 1
    }
    return bytes.toByteArray().decodeToString()
}
