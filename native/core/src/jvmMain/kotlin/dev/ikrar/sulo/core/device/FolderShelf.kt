package dev.ikrar.sulo.core.device

import dev.ikrar.sulo.core.platform.FileFolder
import dev.ikrar.sulo.core.platform.FileShelf
import java.io.File
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val NAME = Regex("[A-Za-z0-9-]+(\\.[A-Za-z0-9]+)?")

/** One folder in [root] for each kind of file, in the app's private space and outside every backup. */
public class FolderShelf(private val root: File) : FileShelf {
    override suspend fun names(folder: FileFolder): List<String> = withContext(Dispatchers.IO) {
        folderOf(folder).list().orEmpty().filter(NAME::matches).sorted()
    }

    override suspend fun read(folder: FileFolder, name: String): ByteArray? = withContext(Dispatchers.IO) {
        fileOf(folder, name).takeIf { it.isFile }?.readBytes()
    }

    override suspend fun remove(folder: FileFolder, names: List<String>): Unit = withContext(Dispatchers.IO) {
        // Also the halves a killed app left behind.
        val halves = folderOf(folder).listFiles().orEmpty().filter { it.name.endsWith(HALF_WRITTEN) }
        (names.map { fileOf(folder, it) } + halves).forEach { check(it.delete() || !it.exists()) { "cannot delete" } }
    }

    /** For the app, to show it or hand it to another app. */
    public fun fileOf(folder: FileFolder, name: String): File {
        require(NAME.matches(name)) { "not a name of the core's" }
        return File(folderOf(folder), name)
    }

    internal fun <T> keep(folder: FileFolder, name: String, write: (OutputStream) -> T): T = writeWhole(fileOf(folder, name), write)

    private fun folderOf(folder: FileFolder) = File(root, folder.name.lowercase())
}
