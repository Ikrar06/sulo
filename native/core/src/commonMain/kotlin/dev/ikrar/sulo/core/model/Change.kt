package dev.ikrar.sulo.core.model

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.KeepGeneratedSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonTransformingSerializer

/** One piece of news. Which fields are set follows from [kind]; the others stay null. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable(with = ChangeSerializer::class)
@KeepGeneratedSerializer
public data class Change(
    val kind: ChangeKind,
    val courseId: Long? = null,
    val cmId: Long? = null,
    val module: String? = null,
    val name: String? = null,
    val url: String? = null,
    /** When the snapshot it was compared with was taken, for changes in a course's structure. */
    val since: Long? = null,
    val eventId: Long? = null,
    /** TASK_ADDED. */
    val dueAt: Long? = null,
    /** RENAMED; ACTIVITY_STATUS has only the new one, in SIPAKAMASE's own words. */
    val fromName: String? = null,
    val toName: String? = null,
    /** DUE_CHANGED; null means without a due time. */
    val fromDue: Long? = null,
    val toDue: Long? = null,
    /** Grades, forum and other notifications. */
    val notification: KeptNotification? = null,
    /**
     * NEOSIA_GRADE: course code and semester, never the letter. GRADE, GRADE_CHANGED and COMMENT: the grade book's id.
     * ANNOUNCEMENT: the discussion's id. The news from NEOSIA, SIPAKAMASE and the calendar: what makes it one of a kind.
     */
    val key: String? = null,
    /** ANNOUNCEMENT: the lecturer's name, and the message as plain text. */
    val author: String? = null,
    val body: String? = null,
    /** ADDED and SHOWN: a forum whose settings ask for work. */
    val isTask: Boolean? = null,
    /** TASK_TEXT: it was handed in already, so it is no reason to notify. */
    val isHandedIn: Boolean? = null,
    /** NO_POINTS: the meetings recorded by then. */
    val taken: Int? = null,
    /** CALENDAR_MOVED: the new days; the last one is null when it is open. */
    @SerialName("start") val startDay: String? = null,
    @SerialName("end") val endDay: String? = null,
)

/** Stored as 1.2.0 does: "from" and "to" hold names in one kind and times in another. */
internal object ChangeSerializer : JsonTransformingSerializer<Change>(generated()) {
    private val names = mapOf("from" to "fromName", "to" to "toName")
    private val times = mapOf("from" to "fromDue", "to" to "toDue")
    private val stored = (names.entries + times.entries).associate { it.value to it.key }

    override fun transformDeserialize(element: JsonElement): JsonElement {
        if (element !is JsonObject) return element
        val hasNames = (element["kind"] as? JsonPrimitive)?.content in listOf("renamed", "activity_status")
        val fields = if (hasNames) names else times
        return JsonObject(element.mapKeys { fields[it.key] ?: it.key })
    }

    override fun transformSerialize(element: JsonElement): JsonElement =
        if (element is JsonObject) JsonObject(element.mapKeys { stored[it.key] ?: it.key }) else element
}

@OptIn(ExperimentalSerializationApi::class)
private fun generated(): KSerializer<Change> = Change.generatedSerializer()

@Serializable
public data class ChangeLogEntry(
    /** Stable, also the notification's key. */
    val id: String,
    val at: Long,
    val change: Change,
    /** Should give a system notification, if settings and quiet hours allow. */
    val notify: Boolean,
    val seen: Boolean,
    /** App opens since it was logged. */
    val opens: Int,
)
