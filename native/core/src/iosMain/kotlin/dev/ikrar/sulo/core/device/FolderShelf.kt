package dev.ikrar.sulo.core.device

import dev.ikrar.sulo.core.platform.FileFolder
import dev.ikrar.sulo.core.platform.FileShelf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

private val NAME = Regex("[A-Za-z0-9-]+(\\.[A-Za-z0-9]+)?")
internal const val HALF_WRITTEN: String = ".tmp"

/** One folder in [root] for each kind of file, in the app's private space and outside every backup. */
public class FolderShelf(private val root: String) : FileShelf {
    override suspend fun names(folder: FileFolder): List<String> = withContext(Dispatchers.IO) {
        namesIn(folderOf(folder)).filter(NAME::matches).sorted()
    }

    override suspend fun read(folder: FileFolder, name: String): ByteArray? = withContext(Dispatchers.IO) { readFile(pathOf(folder, name)) }

    override suspend fun remove(folder: FileFolder, names: List<String>): Unit = withContext(Dispatchers.IO) {
        // Also the halves a killed app left behind.
        val halves = namesIn(folderOf(folder)).filter { it.endsWith(HALF_WRITTEN) }.map { "${folderOf(folder)}/$it" }
        (names.map { pathOf(folder, it) } + halves).forEach(::deleteFile)
    }

    /** For the app, to show it or hand it to another app. */
    public fun pathOf(folder: FileFolder, name: String): String {
        require(NAME.matches(name)) { "not a name of the core's" }
        return "${folderOf(folder)}/$name"
    }

    /** Where a file may grow until [keep]. */
    internal fun halfOf(folder: FileFolder, name: String): String {
        openFolder(folderOf(folder))
        return pathOf(folder, name) + HALF_WRITTEN
    }

    internal fun keep(folder: FileFolder, name: String): Unit = moveFile(pathOf(folder, name) + HALF_WRITTEN, pathOf(folder, name))

    private fun folderOf(folder: FileFolder) = "$root/${folder.name.lowercase()}"
}
