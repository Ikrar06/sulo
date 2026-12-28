package dev.ikrar.sulo.core.platform

import kotlin.concurrent.Volatile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Where a file the core asked for is kept, in the app's own private space and never in a backup. */
public enum class FileFolder {
    /** Pictures of another sky. The same for every account. */
    SKY,

    /** What the student saved from SIKOLA. Deleted with the account. */
    MATERIALS,
}

/** Files by name, one folder each. The names are written by the core: letters, digits, "-" and one ".". */
public interface FileShelf {
    public suspend fun names(folder: FileFolder): List<String>

    /** Null when it is not there. Only asked for small files. */
    public suspend fun read(folder: FileFolder, name: String): ByteArray?

    public suspend fun remove(folder: FileFolder, names: List<String>)
}

internal suspend fun FileShelf.clear(folder: FileFolder): Unit = remove(folder, names(folder))

/** One download as the screen sees it: how far it is, and the way to stop it. */
public class DownloadProgress {
    private val bytes = MutableStateFlow(0L)
    public val received: StateFlow<Long> get() = bytes

    /** The platform looks at this between two pieces, and then answers STOPPED. */
    @Volatile
    public var isStopped: Boolean = false
        private set

    public fun stop() { isStopped = true }

    /** Called by the platform. */
    public fun report(received: Long) { bytes.value = received }
}

/**
 * The answer's bytes go to [name] in [folder], and [HttpReply.body] stays empty. The platform writes to a name of its
 * own first and gives it the right one when all of it is there, so half a file is never found. An answer other than 2xx,
 * or JSON without a Content-Disposition (Moodle's way to say no), is no file: then it is the body, as always.
 */
public class FileSave(public val folder: FileFolder, public val name: String, public val progress: DownloadProgress = DownloadProgress())
