package dev.ikrar.sulo.core.write

import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.remote.readRemoteConfig
import dev.ikrar.sulo.core.request.MoodleWriter
import dev.ikrar.sulo.core.request.OutcomeKind
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.tasks.OWN_MODULE

/** Ticks or unticks the activity of a task on SIKOLA, when the user turned that on: lecturers can see it. */
internal suspend fun completionToSikola(
    writer: MoodleWriter,
    store: KeyValueStore,
    isChosen: Boolean,
    eventId: Long,
    isDone: Boolean,
): WriteResult {
    val user = currentUser(store) ?: return WriteResult.SKIPPED
    if (!isChosen || !writeAllowed(readRemoteConfig(store), WriteFeature.COMPLETION)) return WriteResult.SKIPPED
    val task = readUser(store, user, UserKeys.tasks).firstOrNull { it.eventId == eventId && it.module != OWN_MODULE }
    val cmId = task?.cmId ?: return WriteResult.SKIPPED
    if (cmId in readUser(store, user, UserKeys.sikolaWrites).noCompletion) return WriteResult.SKIPPED
    return when (writer.callWrite(WriteCalls.setCompletion(cmId, isDone), user).kind) {
        OutcomeKind.OK -> WriteResult.SENT
        OutcomeKind.WRITE_ERROR -> {
            updateWrites(store, user) { it.copy(noCompletion = it.noCompletion + cmId) }
            WriteResult.REFUSED
        }
        else -> WriteResult.FAILED
    }
}
