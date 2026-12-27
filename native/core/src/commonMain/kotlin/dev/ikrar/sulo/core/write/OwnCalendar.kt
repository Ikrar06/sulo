package dev.ikrar.sulo.core.write

import dev.ikrar.sulo.core.json.asBoolean
import dev.ikrar.sulo.core.json.asInteger
import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.remote.readRemoteConfig
import dev.ikrar.sulo.core.request.MoodleWriter
import dev.ikrar.sulo.core.request.OutcomeKind
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.tasks.OwnTask
import kotlinx.serialization.json.JsonElement

/** What the calendar should hold for a task. */
private data class CalendarEvent(val name: String, val at: Long)

private fun OwnTask.asEvent(): CalendarEvent? = dueAt?.let { CalendarEvent(title, it.floorDiv(60L) * 60) }

/** One added task before and after an edit; null when it is new or deleted. */
public data class OwnTaskEdit(val before: OwnTask?, val after: OwnTask?)

/** The tasks an edit of the list touched. An entry saved again counts as touched even when nothing in it differs. */
public fun ownTaskChanges(before: List<OwnTask>, after: List<OwnTask>): List<OwnTaskEdit> {
    val was = before.associateBy { it.id }
    val kept = after.map { it.id }.toSet()
    return after.filter { was[it.id] !== it }.map { OwnTaskEdit(was[it.id], it) } +
        before.filter { it.id !in kept }.map { OwnTaskEdit(it, null) }
}

/** Keeps the student's private SIKOLA calendar in line with their added tasks. It only ever deletes its own events. */
internal class OwnCalendar(private val writer: MoodleWriter, private val store: KeyValueStore) {
    suspend fun update(isChosen: Boolean, edit: OwnTaskEdit): WriteResult {
        val user = currentUser(store) ?: return WriteResult.SKIPPED
        if (!isChosen || !writeAllowed(readRemoteConfig(store), WriteFeature.CALENDAR)) return WriteResult.SKIPPED
        val taskId = (edit.after ?: edit.before)?.id?.toString() ?: return WriteResult.SKIPPED
        val wanted = edit.after?.asEvent()
        val eventId = readUser(store, user, UserKeys.sikolaWrites).calendar[taskId]
        if (eventId == null) return if (wanted == null) WriteResult.SKIPPED else create(user, taskId, wanted)
        if (wanted != null && wanted == edit.before?.asEvent()) return WriteResult.SKIPPED
        val removed = delete(user, taskId, eventId)
        return if (removed == WriteResult.SENT && wanted != null) create(user, taskId, wanted) else removed
    }

    private suspend fun delete(user: Long, taskId: String, eventId: Long): WriteResult {
        val kind = writer.callWrite(WriteCalls.deleteEvent(eventId), user).kind
        // An error from SIKOLA means the event is already gone.
        if (kind != OutcomeKind.OK && kind != OutcomeKind.WRITE_ERROR) return WriteResult.FAILED
        updateWrites(store, user) { it.copy(calendar = it.calendar - taskId) }
        return WriteResult.SENT
    }

    private suspend fun create(user: Long, taskId: String, event: CalendarEvent): WriteResult {
        val outcome = writer.callWrite(WriteCalls.createUserEvent(userEventForm(user, event.name, event.at)), user)
        if (outcome.kind == OutcomeKind.WRITE_ERROR) return WriteResult.REFUSED
        if (outcome.kind != OutcomeKind.OK) return WriteResult.FAILED
        val made = readMadeEvent(outcome.data) ?: return WriteResult.REFUSED
        updateWrites(store, user) { it.copy(calendar = it.calendar + (taskId to made.id)) }
        if (made.startsAt == event.at) return WriteResult.SENT
        // SIKOLA read the time in another zone, so the event is wrong: take it out again.
        delete(user, taskId, made.id)
        return WriteResult.REFUSED
    }
}

internal data class MadeEvent(val id: Long, val startsAt: Long)

/** The event SIKOLA made, or null when the form had an error or the answer has another shape. */
internal fun readMadeEvent(answer: JsonElement?): MadeEvent? {
    val fields = answer.asObject() ?: return null
    if ("validationerror" in fields && fields["validationerror"].asBoolean() == null) return null
    val event = fields["event"].asObject() ?: return null
    return MadeEvent(event["id"].asInteger() ?: return null, event["timestart"].asInteger() ?: return null)
}
