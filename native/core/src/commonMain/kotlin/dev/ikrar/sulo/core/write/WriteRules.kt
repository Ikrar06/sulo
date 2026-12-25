package dev.ikrar.sulo.core.write

import dev.ikrar.sulo.core.json.asArray
import dev.ikrar.sulo.core.json.asBoolean
import dev.ikrar.sulo.core.json.asInteger
import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.json.parseJson
import dev.ikrar.sulo.core.net.parseForm
import dev.ikrar.sulo.core.net.valueOf
import dev.ikrar.sulo.core.remote.RemoteConfig
import dev.ikrar.sulo.core.request.MoodleCall
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** What Sulo may write to SIKOLA, each behind its own remote switch `write.{key}.enabled`. */
public enum class WriteFeature(public val key: String) {
    NOTIFICATIONS_READ("notificationsRead"),
    COMPLETION("completion"),
    CALENDAR("calendar"),
    SUBMIT("submit"),
    ATTENDANCE("attendance"),
}

/** Off unless the config says exactly true: a missing or odd switch is never permission. */
public fun writeAllowed(config: RemoteConfig, feature: WriteFeature): Boolean =
    config.enabled && config.write.asObject()?.get(feature.key).asObject()?.get("enabled").asBoolean() == true

/** Stands where a form carries the session key until the gate sends it, so the key is in no other part of the app. */
public const val SESSKEY_FORM_MARKER: String = "SESSKEYNATIVE"

private const val NOTIFICATION_READ = "core_message_mark_notification_read"
private const val COMPLETION = "core_completion_update_activity_completion_status_manually"
private const val CALENDAR_FORM = "core_calendar_submit_create_update_form"
private const val CALENDAR_DELETE = "core_calendar_delete_calendar_events"
private const val FORM_MAX = 4000

/** The four Moodle functions Sulo may write with, and the only place their arguments are written. */
internal object WriteCalls {
    fun markNotificationRead(notificationId: Long, readAt: Long) = MoodleCall(
        NOTIFICATION_READ,
        buildJsonObject {
            put("notificationid", notificationId)
            put("timeread", readAt)
        },
    )

    fun setCompletion(cmId: Long, completed: Boolean) = MoodleCall(
        COMPLETION,
        buildJsonObject {
            put("cmid", cmId)
            put("completed", completed)
        },
    )

    fun createUserEvent(form: String) = MoodleCall(CALENDAR_FORM, buildJsonObject { put("formdata", form) })

    fun deleteEvent(eventId: Long) = MoodleCall(
        CALENDAR_DELETE,
        JsonObject(
            mapOf(
                "events" to JsonArray(
                    listOf(
                        buildJsonObject {
                            put("eventid", eventId)
                            put("repeat", false)
                        },
                    ),
                ),
            ),
        ),
    )
}

/** The feature of an allowed write with exactly the right arguments; null refuses it. */
internal fun checkWrite(call: MoodleCall): WriteFeature? {
    val args = call.args
    return when (call.methodname) {
        NOTIFICATION_READ -> WriteFeature.NOTIFICATIONS_READ.takeIf {
            args.keys == setOf("notificationid", "timeread") && isId(args["notificationid"].asInteger()) &&
                (args["timeread"].asInteger() ?: -1) >= 0
        }
        COMPLETION -> WriteFeature.COMPLETION.takeIf {
            args.keys == setOf("cmid", "completed") && isId(args["cmid"].asInteger()) && args["completed"].asBoolean() != null
        }
        CALENDAR_FORM -> WriteFeature.CALENDAR.takeIf {
            args.keys == setOf("formdata") && args["formdata"].asText()?.let(::isNewUserEvent) == true
        }
        CALENDAR_DELETE -> WriteFeature.CALENDAR.takeIf {
            args.keys == setOf("events") && isOneEvent(args["events"].asArray())
        }
        else -> null
    }
}

private fun isId(value: Long?): Boolean = value != null && value > 0

/** A user's own new event; never a course, group or site one, and never a change to an existing one. */
private fun isNewUserEvent(form: String): Boolean {
    if (form.length > FORM_MAX) return false
    val fields = parseForm(form)
    return fields.valueOf("eventtype") == "user" && fields.valueOf("id") == "0" &&
        fields.none { it.name == "courseid" || it.name == "groupid" || it.name == "categoryid" }
}

private fun isOneEvent(events: JsonArray?): Boolean {
    val event = events?.singleOrNull().asObject() ?: return false
    return event.keys == setOf("eventid", "repeat") && isId(event["eventid"].asInteger()) && event["repeat"].asBoolean() == false
}

/**
 * The function a finished body calls, or null when it may not leave: exactly one allowed write, nothing beside it, and
 * in a calendar form the session key only as the marker.
 */
internal fun writeOfBody(body: String): String? {
    val item = parseJson(body).asArray()?.singleOrNull().asObject() ?: return null
    if (item.keys != setOf("index", "methodname", "args") || item["index"].asInteger() != 0L) return null
    val name = item["methodname"].asText() ?: return null
    val call = MoodleCall(name, item["args"].asObject() ?: return null)
    if (checkWrite(call) == null) return null
    if (name == CALENDAR_FORM) {
        val keys = parseForm(call.args["formdata"].asText().orEmpty()).filter { it.name == "sesskey" }
        if (keys.singleOrNull()?.value != SESSKEY_FORM_MARKER) return null
    }
    return name
}

/** The body of one write, with the marker still in place. */
internal fun writeBody(call: MoodleCall): String = JsonArray(
    listOf(JsonObject(mapOf("index" to JsonPrimitive(0), "methodname" to JsonPrimitive(call.methodname), "args" to call.args))),
).toString()
