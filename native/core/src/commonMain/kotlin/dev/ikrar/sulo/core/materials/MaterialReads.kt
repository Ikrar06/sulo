package dev.ikrar.sulo.core.materials

import dev.ikrar.sulo.core.model.ClientRefusal
import dev.ikrar.sulo.core.model.RequestSource
import dev.ikrar.sulo.core.platform.DownloadProgress
import dev.ikrar.sulo.core.platform.FileFolder
import dev.ikrar.sulo.core.platform.FileSave
import dev.ikrar.sulo.core.platform.FileShelf
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.remote.child
import dev.ikrar.sulo.core.remote.readRemoteConfig
import dev.ikrar.sulo.core.remote.sha256Hex
import dev.ikrar.sulo.core.remote.switch
import dev.ikrar.sulo.core.request.GateOutcome
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.request.MoodleCalls
import dev.ikrar.sulo.core.request.OutcomeKind
import dev.ikrar.sulo.core.request.RequestOptions
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.storage.writeUserIfCurrent
import dev.ikrar.sulo.core.time.Clock
import dev.ikrar.sulo.core.token.CUT_SHORT
import dev.ikrar.sulo.core.token.SikolaToken
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.Serializable

/** A file kept on this device. */
@Serializable
public data class SavedFile(val path: String, val name: String, /** On this device. */ val size: Long?, val changedAt: Long?, val savedAt: Long)

public enum class MaterialResult {
    OK,

    /** No usable token: it opens on SIKOLA. */
    ELSEWHERE,

    /** Another download is running: one at a time. */
    BUSY,
    STOPPED,

    /** The line was lost. Trying again is safe. */
    NO_CONNECTION,

    /** The device has no room for it. */
    NOT_KEPT,

    /** SIKOLA does not give this file (any more). */
    GONE,
    FAILED,
}

/** [name] is set for OK: the file in the MATERIALS folder. */
public data class DownloadOutcome(val result: MaterialResult, val name: String? = null)

private const val FRESH_SEC = Limits.HTML_ON_DEMAND_TTL_H * 3600L
private const val NAME_LENGTH = 32
private const val EXTENSION_MAX = 8

/**
 * The files of the student's own courses: the list when a course's materials are opened, a file when it is tapped, one
 * at a time. Never by itself, and never all of them.
 */
public class MaterialReads(
    private val tokens: SikolaToken,
    private val store: KeyValueStore,
    private val clock: Clock,
    private val turn: StoreTurn,
    private val files: FileShelf,
) {
    private val oneAtATime = Mutex()

    /** Reads which files a followed course has, unless that is known already. [isAgain]: the student pulled. */
    public suspend fun open(courseId: Long, isAgain: Boolean = false): MaterialResult {
        val user = currentUser(store) ?: return MaterialResult.FAILED
        if (readUser(store, user, UserKeys.courses).none { it.id == courseId }) return MaterialResult.FAILED
        val now = clock.nowSeconds()
        val kept = readUser(store, user, UserKeys.materials)[courseId.toString()]
        if (!isAgain && kept != null && now - kept.at in 0 until FRESH_SEC) return MaterialResult.OK
        if (!isAllowed()) return MaterialResult.ELSEWHERE
        val outcome = tokens.callBatch(listOf(MoodleCalls.courseFiles(courseId)), RequestOptions(RequestSource.MANUAL))
        if (outcome.kind != OutcomeKind.OK) return resultOf(outcome)
        val items = parseMaterials(outcome.results.single()) ?: return MaterialResult.FAILED
        turn.run {
            val courses = readUser(store, user, UserKeys.courses).map { it.id.toString() }.toSet()
            val all = readUser(store, user, UserKeys.materials) + (courseId.toString() to CourseMaterials(now, items))
            writeUserIfCurrent(store, user, UserKeys.materials, all.filterKeys { it in courses })
        }
        return MaterialResult.OK
    }

    /** Fetches a file, or finds it here when it was kept and the lecturer did not replace it since. */
    public suspend fun download(file: SikolaFile, progress: DownloadProgress = DownloadProgress()): DownloadOutcome {
        val user = currentUser(store) ?: return DownloadOutcome(MaterialResult.FAILED)
        if (!oneAtATime.tryLock()) return DownloadOutcome(MaterialResult.BUSY)
        try {
            val name = shelfName(file)
            if (savedState(file, saved()) == SavedState.SAVED) return DownloadOutcome(MaterialResult.OK, name)
            if (!isAllowed()) return DownloadOutcome(MaterialResult.ELSEWHERE)
            val outcome = tokens.download(file.path, FileSave(FileFolder.MATERIALS, name, progress))
            if (outcome.kind != OutcomeKind.OK) {
                // It took the place of an older copy.
                if (outcome.detail == CUT_SHORT) forget(user, listOf(name))
                return DownloadOutcome(resultOf(outcome))
            }
            val isKept = turn.run {
                // The account can have changed, or been deleted, while the file was coming.
                (currentUser(store) == user).also { isOurs ->
                    if (isOurs) {
                        val note = SavedFile(file.path, file.name, progress.received.value.takeIf { it > 0 } ?: file.size, file.changedAt, clock.nowSeconds())
                        writeUserIfCurrent(store, user, UserKeys.savedFiles, readUser(store, user, UserKeys.savedFiles) + (name to note))
                    }
                }
            }
            if (!isKept) files.remove(FileFolder.MATERIALS, listOf(name))
            return if (isKept) DownloadOutcome(MaterialResult.OK, name) else DownloadOutcome(MaterialResult.FAILED)
        } finally {
            oneAtATime.unlock()
        }
    }

    /** Those really here, by name in the folder. */
    public suspend fun saved(): Map<String, SavedFile> {
        val user = currentUser(store) ?: return emptyMap()
        val names = files.names(FileFolder.MATERIALS).toSet()
        return readUser(store, user, UserKeys.savedFiles).filterKeys { it in names }
    }

    /** "Hapus" on one file, or on all of them in Pengaturan. */
    public suspend fun remove(names: List<String>) {
        forget(currentUser(store) ?: return, names)
    }

    private suspend fun forget(user: Long, names: List<String>) {
        files.remove(FileFolder.MATERIALS, names)
        turn.run { writeUserIfCurrent(store, user, UserKeys.savedFiles, readUser(store, user, UserKeys.savedFiles) - names.toSet()) }
    }

    /** The maintainer can send everyone to SIKOLA's own pages instead. */
    private suspend fun isAllowed(): Boolean = readRemoteConfig(store).mobile.child("materials").switch("enabled", default = true)
}

public enum class SavedState { NOT_SAVED, SAVED, /** The lecturer put another one in its place. */ REPLACED }

public fun savedState(file: SikolaFile, saved: Map<String, SavedFile>): SavedState {
    val kept = saved[shelfName(file)] ?: return SavedState.NOT_SAVED
    return if (kept.changedAt == file.changedAt) SavedState.SAVED else SavedState.REPLACED
}

/** Made from the address, so nothing a lecturer typed becomes a path. The ending stays, for the app that opens it. */
internal fun shelfName(file: SikolaFile): String {
    val ending = file.name.substringAfterLast('.', "").lowercase().takeIf { it.length in 1..EXTENSION_MAX && it.all { c -> c in 'a'..'z' || c in '0'..'9' } }
    return sha256Hex(file.path).take(NAME_LENGTH) + if (ending == null) "" else ".$ending"
}

private fun resultOf(outcome: GateOutcome): MaterialResult = when (outcome.kind) {
    OutcomeKind.STOPPED -> MaterialResult.STOPPED
    OutcomeKind.FILE_NOT_KEPT -> MaterialResult.NOT_KEPT
    OutcomeKind.NETWORK_ERROR, OutcomeKind.TIMEOUT -> MaterialResult.NO_CONNECTION
    OutcomeKind.TOKEN_ENDED, OutcomeKind.SERVICE_OFF, OutcomeKind.LOGIN_REQUIRED -> MaterialResult.ELSEWHERE
    OutcomeKind.HTTP_ERROR -> if (outcome.status == 403 || outcome.status == 404) MaterialResult.GONE else MaterialResult.FAILED
    OutcomeKind.REFUSED -> if (outcome.refusal == ClientRefusal.NO_TOKEN || outcome.refusal == ClientRefusal.SESSION_EXPIRED) MaterialResult.ELSEWHERE else MaterialResult.FAILED
    else -> if (outcome.errorcode != null) MaterialResult.GONE else MaterialResult.FAILED
}
