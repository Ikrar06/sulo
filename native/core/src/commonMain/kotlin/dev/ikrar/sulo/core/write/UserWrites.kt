package dev.ikrar.sulo.core.write

import dev.ikrar.sulo.core.net.SerialQueue
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.prefs.readPrefs
import dev.ikrar.sulo.core.presensi.ScanAnswer
import dev.ikrar.sulo.core.presensi.ScanLink
import dev.ikrar.sulo.core.presensi.ScanResult
import dev.ikrar.sulo.core.presensi.ScanSender
import dev.ikrar.sulo.core.request.MoodleWriter
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.time.Clock
import dev.ikrar.sulo.core.token.WebSession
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
    /** For handing in after the web session ended. Null: only with the session there is. */
    webSession: WebSession? = null,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val queue = SerialQueue(dispatcher)
    private val calendar = OwnCalendar(writer, store)
    private val handIns = OwnHandIns(writer, store, clock, webSession, HandInRecords(store, turn))
    private val scans = ScanSender(writer, store, webSession)

    /** After the undo time of a done mark is over, or when the user takes the mark away. */
    public suspend fun markCompletion(eventId: Long, isDone: Boolean): WriteResult =
        action(WriteResult.FAILED) { completionToSikola(writer, store, readPrefs(store).doneToSikola, eventId, isDone) }

    public suspend fun markNewsRead(entryId: String): WriteResult =
        action(WriteResult.FAILED) { markNotificationRead(writer, store, clock, turn, entryId) }

    public suspend fun updateCalendar(edit: OwnTaskEdit): WriteResult =
        action(WriteResult.FAILED) { calendar.update(readPrefs(store).ownToSikolaCalendar, edit) }

    /** Only for a code the camera has just read, once for each scan. What became of it is seen in SIKOLA's own list. */
    public suspend fun sendScan(link: ScanLink): ScanAnswer = action(ScanAnswer(ScanResult.UNSURE)) { scans.send(link) }

    /** Reads the assignment's form and how it stands, for the confirmation. */
    public suspend fun prepareHandIn(cmId: Long): Preparation =
        action(Preparation(problem = HandInProblem.FAILED)) { handIns.prepare(cmId) }

    /**
     * Only after the user saw each file's name and size, and the names of those that go, and confirmed. [prepared] is
     * what the confirmation was made from; null reads the form again. [onStep] is told from the core's own thread.
     */
    public suspend fun handIn(cmId: Long, order: HandInOrder, prepared: PreparedForm? = null, onStep: (HandInStep) -> Unit = {}): HandInAnswer =
        action(HandInAnswer.Problem(HandInProblem.FAILED)) { handIns.send(cmId, order, prepared, onStep) }

    /** Hands in the draft that is on SIKOLA. [agreed]: the statement the user ticked, word for word. */
    public suspend fun finishDraft(cmId: Long, agreed: String = ""): HandInAnswer =
        action(HandInAnswer.Problem(HandInProblem.FAILED)) { handIns.finishDraft(cmId, agreed) }

    /** "Look again" after a [HandInAnswer.CutOff]. Never sends anything. */
    public suspend fun checkHandIn(cmId: Long, sent: List<StoredFile>, gone: List<String> = emptyList()): HandInAnswer =
        action(HandInAnswer.CutOff(sent, gone)) { handIns.check(cmId, sent, gone) }

    /** Takes back all that is handed in. Only after the user confirmed exactly that. */
    public suspend fun withdraw(cmId: Long): WithdrawAnswer = action(WithdrawAnswer.FAILED) { handIns.withdraw(cmId) }

    /** "Look again" after [WithdrawAnswer.CUT_OFF]. Never sends anything. */
    public suspend fun checkWithdrawn(cmId: Long): WithdrawAnswer = action(WithdrawAnswer.CUT_OFF) { handIns.checkWithdrawn(cmId) }

    /** True when nobody saw how an earlier hand-in ended. Not queued, so it answers during one too. */
    public suspend fun wasInterrupted(cmId: Long): Boolean = handIns.wasInterrupted(cmId)

    /** What was interrupted: true for taking back, false for handing in. */
    public suspend fun wasTakingBack(cmId: Long): Boolean = handIns.wasTakingBack(cmId)

    public suspend fun forgetInterrupted(cmId: Long): Unit = queue.run { handIns.forgetInterrupted(cmId) }

    /** A storage or key error of the platform ends the action, not the app. */
    private suspend fun <T> action(ifItThrows: T, task: suspend () -> T): T = queue.run {
        try {
            task()
        } catch (_: Exception) {
            ifItThrows
        }
    }
}
