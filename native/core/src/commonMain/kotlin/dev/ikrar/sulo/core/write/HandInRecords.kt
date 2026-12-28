package dev.ikrar.sulo.core.write

import dev.ikrar.sulo.core.model.HandInRecord
import dev.ikrar.sulo.core.model.KeptFile
import dev.ikrar.sulo.core.model.Task
import dev.ikrar.sulo.core.model.TaskLocalState
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.storage.writeUserIfCurrent
import dev.ikrar.sulo.core.tasks.of

/** Enough for any assignment; a list is only kept to be shown. */
private const val FILES_MAX = 100

/**
 * As far as it still holds: SIKOLA's own calendar, read since, has the last word. A draft that is gone from the calendar
 * was handed in on SIKOLA, and a task that is back was taken back there.
 */
public fun recordOf(state: TaskLocalState?, task: Task): HandInRecord? =
    state?.handIn?.takeIf { it.draft == (task.missingSince == null) && task.pastWindow != true }

/** Everything that is there after [added] went beside [before]. */
internal fun filesTogether(before: List<KeptFile>, added: List<KeptFile>): List<KeptFile> =
    before.filter { file -> added.none { it.name == file.name } } + added

/**
 * Writes down what SIKOLA said became of an assignment, so the screens still know after Sulo was closed, and the task
 * leaves the open ones at once, the way the next check would find it. The same record as the extension keeps.
 */
internal class HandInRecords(private val store: KeyValueStore, private val turn: StoreTurn) {
    /** What is there by what Sulo knows; empty when it was never told. */
    suspend fun filesOf(user: Long, cmId: Long): List<KeptFile> {
        val task = taskOf(user, cmId) ?: return emptyList()
        return recordOf(readUser(store, user, UserKeys.taskState)[task.eventId.toString()], task)?.files.orEmpty()
    }

    suspend fun handedIn(user: Long, cmId: Long, files: List<KeptFile>, at: Long): Unit =
        keep(user, cmId, HandInRecord(at, draft = false, elsewhere = false, files.take(FILES_MAX))) { it.copy(missingSince = it.missingSince ?: at) }

    suspend fun drafted(user: Long, cmId: Long, files: List<KeptFile>, elsewhere: Boolean, at: Long): Unit =
        keep(user, cmId, HandInRecord(at, draft = true, elsewhere, files.take(FILES_MAX))) { it }

    /** Nothing is handed in any more, so it can be done again. */
    suspend fun takenBack(user: Long, cmId: Long): Unit = keep(user, cmId, null) { it.copy(missingSince = null) }

    private suspend fun taskOf(user: Long, cmId: Long): Task? = readUser(store, user, UserKeys.tasks).firstOrNull { it.cmId == cmId }

    private suspend fun keep(user: Long, cmId: Long, record: HandInRecord?, change: (Task) -> Task): Unit = turn.run {
        val eventId = taskOf(user, cmId)?.eventId ?: return@run
        val states = readUser(store, user, UserKeys.taskState)
        writeUserIfCurrent(store, user, UserKeys.taskState, states + (eventId.toString() to states.of(eventId).copy(handIn = record)))
        val tasks = readUser(store, user, UserKeys.tasks)
        val next = tasks.map { if (it.eventId == eventId) change(it) else it }
        if (next != tasks) writeUserIfCurrent(store, user, UserKeys.tasks, next)
    }
}
