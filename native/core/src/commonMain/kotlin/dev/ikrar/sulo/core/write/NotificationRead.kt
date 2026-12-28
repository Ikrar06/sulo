package dev.ikrar.sulo.core.write

import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.model.ChangeLogEntry
import dev.ikrar.sulo.core.model.KeptNotification
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.remote.readRemoteConfig
import dev.ikrar.sulo.core.request.MoodleWriter
import dev.ikrar.sulo.core.request.OutcomeKind
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.storage.writeUserIfCurrent
import dev.ikrar.sulo.core.time.Clock

private val FROM_NOTIFICATIONS = setOf(
    ChangeKind.GRADE_FEEDBACK, ChangeKind.FORUM, ChangeKind.OTHER_NOTIFICATION,
    ChangeKind.GRADE, ChangeKind.GRADE_CHANGED, ChangeKind.COMMENT, ChangeKind.ANNOUNCEMENT,
)

/** The SIKOLA notification behind a piece of news, when SIKOLA still has it unread. */
internal fun unreadNotificationOf(entry: ChangeLogEntry): KeptNotification? =
    entry.change.notification?.takeIf { entry.change.kind in FROM_NOTIFICATIONS && !it.read }

/** Marks the notification behind an opened piece of news read on SIKOLA too. Opening it never waits for this. */
internal suspend fun markNotificationRead(writer: MoodleWriter, store: KeyValueStore, clock: Clock, turn: StoreTurn, entryId: String): WriteResult {
    val user = currentUser(store) ?: return WriteResult.SKIPPED
    if (!writeAllowed(readRemoteConfig(store), WriteFeature.NOTIFICATIONS_READ)) return WriteResult.SKIPPED
    val note = turn.run { markedHere(store, user, entryId) } ?: return WriteResult.SKIPPED
    val outcome = writer.callWrite(WriteCalls.markNotificationRead(note.id, clock.nowSeconds()), user)
    return if (outcome.kind == OutcomeKind.OK) WriteResult.SENT else WriteResult.FAILED
}

/** Marked read on this device before SIKOLA is asked, so one tap is one try. Null when there is nothing to mark. */
private suspend fun markedHere(store: KeyValueStore, user: Long, entryId: String): KeptNotification? {
    val log = readUser(store, user, UserKeys.changes)
    val note = log.firstOrNull { it.id == entryId }?.let(::unreadNotificationOf) ?: return null
    val marked = log.map { if (it.id == entryId) it.copy(change = it.change.copy(notification = note.copy(read = true))) else it }
    writeUserIfCurrent(store, user, UserKeys.changes, marked)
    return note
}
