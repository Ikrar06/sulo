package dev.ikrar.sulo.core.write

import dev.ikrar.sulo.core.net.SerialQueue
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.prefs.readPrefs
import dev.ikrar.sulo.core.platform.PickedFile
import dev.ikrar.sulo.core.request.MoodleWriter
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.time.Clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Everything the user can write to SIKOLA, one action at a time. Call these only from the user's own tap, never from
 * a schedule. An action that has started runs to its end even if its screen is closed: a file must not stay halfway.
 */
public class UserWrites(
    private val writer: MoodleWriter,
    private val store: KeyValueStore,
    private val clock: Clock,
    /** The same one as in SikolaReads. */
    private val turn: StoreTurn,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val queue = SerialQueue(dispatcher)
    private val calendar = OwnCalendar(writer, store)
    private val handIn = HandIn(writer, store, clock)

    /** After the undo time of a done mark is over, or when the user takes the mark away. */
    public suspend fun markCompletion(eventId: Long, isDone: Boolean): WriteResult =
        action(WriteResult.FAILED) { completionToSikola(writer, store, readPrefs(store).doneToSikola, eventId, isDone) }

    public suspend fun markNewsRead(entryId: String): WriteResult =
        action(WriteResult.FAILED) { markNotificationRead(writer, store, clock, turn, entryId) }

    public suspend fun updateCalendar(edit: OwnTaskEdit): WriteResult =
        action(WriteResult.FAILED) { calendar.update(readPrefs(store).ownToSikolaCalendar, edit) }

    public suspend fun prepareHandIn(cmId: Long): PrepareResult =
        action(PrepareResult(PrepareKind.FAILED, why = THREW)) { handIn.prepare(cmId) }

    /** Only after the student saw the file's name and size and confirmed. */
    public suspend fun handIn(cmId: Long, file: PickedFile): HandInResult =
        action(HandInResult(HandInKind.FAILED, why = THREW)) { handIn.submit(cmId, file) }

    /** True when an earlier hand-in was cut off before SIKOLA answered. Not queued, so it answers during one too. */
    public suspend fun wasInterrupted(cmId: Long): Boolean = handIn.wasInterrupted(cmId)

    public suspend fun forgetInterrupted(cmId: Long): Unit = queue.run { handIn.forgetInterrupted(cmId) }

    /** A storage or key error of the platform ends the action, not the app. */
    private suspend fun <T> action(ifItThrows: T, task: suspend () -> T): T = queue.run {
        try {
            task()
        } catch (_: Exception) {
            ifItThrows
        }
    }

    private companion object {
        const val THREW = "threw"
    }
}
