package dev.ikrar.sulo.core.watch

import dev.ikrar.sulo.core.json.asArray
import dev.ikrar.sulo.core.json.asBoolean
import dev.ikrar.sulo.core.json.asInteger
import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.json.parseJson
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.moodle.idOf
import dev.ikrar.sulo.core.radar.FAR_TASK_DAYS
import dev.ikrar.sulo.core.radar.TASK_MODULES
import dev.ikrar.sulo.core.radar.courseIdOf
import dev.ikrar.sulo.core.radar.kindOf
import dev.ikrar.sulo.core.request.CallResult
import dev.ikrar.sulo.core.tasks.cmIdOf
import dev.ikrar.sulo.core.text.trimSpace
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** The names of the settings that turn them off are in [NewsKind.setting]. */
@Serializable
public enum class NewsKind(internal val setting: String) {
    @SerialName("task_added") TASK_ADDED("materials"),

    /** A new activity with a deadline, seen in the course before the calendar has it. */
    @SerialName("task_activity") TASK_ACTIVITY("materials"),
    @SerialName("material") MATERIAL("materials"),
    @SerialName("due_changed") DUE_CHANGED("deadlines"),
    @SerialName("grade_feedback") GRADE_FEEDBACK("grades"),
    @SerialName("forum") FORUM("forum"),
}

/** One piece of news a background check found. Kept as it is while quiet hours hold it. */
@Serializable
public data class WatchNews(
    val kind: NewsKind,
    /** The same as the change log's, so nothing is told twice. */
    val key: String,
    val courseId: Long?,
    val name: String? = null,
    val eventId: Long? = null,
    val cmId: Long? = null,
    val notificationId: Long? = null,
)

/** What the checks since the plan have already seen. Starts empty with every new plan. */
@Serializable
public data class WatchMemory(
    val eventIds: List<Long>,
    val dueKeys: List<String>,
    val notificationLastId: Long?,
    /** By course id. */
    val cms: Map<String, List<Long>>,
)

public val EMPTY_MEMORY: WatchMemory = WatchMemory(emptyList(), emptyList(), null, emptyMap())

public class WatchFindings internal constructor(public val news: List<WatchNews>, public val memory: WatchMemory)

private const val DAY = 86_400L

/**
 * What a check's answers hold that the plan and the earlier checks did not. Null when anything has another shape or
 * belongs to another account: then nothing is said, and the app sorts it out when it is opened.
 */
public fun findNews(plan: WatchPlan, memory: WatchMemory, now: Long, results: List<CallResult>, radarIds: List<Long>): WatchFindings? {
    val base = baseCalls(plan.userId, now).size
    if (results.size != base + radarIds.size || !results.all { it.isOk }) return null
    if (results[0].data.asObject()?.get("userid").asInteger() != plan.userId) return null
    val search = NewsSearch(plan, memory, now)
    val isRead = search.readCalendar(results[1].data) && search.readNotifications(results[2].data) &&
        radarIds.withIndex().all { (index, id) -> search.readCourse(id, results[base + index].data) }
    return if (isRead) search.findings() else null
}

/** Each reader returns false for an answer it does not understand. */
private class NewsSearch(private val plan: WatchPlan, private val before: WatchMemory, private val now: Long) {
    private val known = plan.baseline.tasks.associateBy { it.eventId }
    private val taskCms = plan.baseline.tasks.mapNotNull { it.cmId }.toMutableSet()
    private val found = mutableListOf<WatchNews>()
    private val eventIds = before.eventIds.toMutableList()
    private val dueKeys = before.dueKeys.toMutableList()
    private val cms = before.cms.toMutableMap()
    private var lastId = before.notificationLastId

    fun findings() = WatchFindings(found.filter { plan.notify[it.kind.setting] == true }, WatchMemory(eventIds, dueKeys, lastId, cms))

    fun readCalendar(data: JsonElement?): Boolean {
        val events = data.asObject()?.get("events").asArray() ?: return false
        return events.all { event -> event.asObject()?.let(::readEvent) ?: false }
    }

    private fun readEvent(event: JsonObject): Boolean {
        val id = event["id"].asInteger() ?: return false
        val timesort = event["timesort"].asInteger() ?: return false
        val courseId = event["course"].asObject()?.get("id").asInteger() ?: return false
        val title = event["name"].asText() ?: return false
        if (!plan.baseline.tasksReady) return true
        val name = event["activityname"].asText()?.trimSpace()?.ifEmpty { null } ?: title.trimSpace()
        val cmId = event["url"].asText()?.let(::cmIdOf) ?: event["action"].asObject()?.get("url").asText()?.let(::cmIdOf)
        val dueAt = timesort.takeIf { it > 0 }
        val task = known[id]
        when {
            task == null -> addTask(WatchNews(NewsKind.TASK_ADDED, "task:$id:added", courseId, name, eventId = id, cmId = cmId), dueAt)
            task.dueAt != dueAt -> {
                val key = "task:$id:due:${dueAt ?: "none"}"
                if (key !in dueKeys) found += WatchNews(NewsKind.DUE_CHANGED, key, courseId, name, eventId = id).also { dueKeys += key }
            }
        }
        return true
    }

    private fun addTask(task: WatchNews, dueAt: Long?) {
        val id = task.eventId ?: return
        if (id in eventIds) return
        eventIds += id
        if (task.cmId != null) taskCms += task.cmId
        // It only entered the window the calendar is asked for.
        val isFar = dueAt != null && dueAt - now > FAR_TASK_DAYS * DAY
        val isTold = task.cmId != null && task.cmId in plan.baseline.announcedCms
        if (!isFar && !isTold) found += task
    }

    fun readNotifications(data: JsonElement?): Boolean {
        val all = data.asObject()?.get("notifications").asArray() ?: return false
        val baseline = plan.baseline.notificationLastId ?: return true
        val seen = maxOf(baseline, lastId ?: -1L)
        val fresh = all.map { item ->
            val fields = item.asObject() ?: return false
            val id = fields["id"].asInteger() ?: return false
            val component = fields["component"].asText() ?: return false
            val eventType = fields["eventtype"].asText() ?: return false
            Triple(id, kindOf(component, eventType), fields["customdata"].asText())
        }.filter { it.first > seen }.sortedBy { it.first }
        for ((id, change, customData) in fresh) {
            lastId = maxOf(lastId ?: -1L, id)
            val kind = when (change) {
                ChangeKind.GRADE_FEEDBACK -> NewsKind.GRADE_FEEDBACK
                ChangeKind.FORUM -> NewsKind.FORUM
                else -> continue
            }
            found += WatchNews(kind, "note:$id", courseIdOf(customData), notificationId = id)
        }
        return true
    }

    /** This one answers with JSON inside a text. */
    fun readCourse(courseId: Long, data: JsonElement?): Boolean {
        val items = data.asText()?.let(::parseJson).asObject()?.get("cm").asArray() ?: return false
        // Never looked at: the app takes the first snapshot.
        val baseline = plan.baseline.courseCms["$courseId"] ?: return true
        val seen = (baseline + cms["$courseId"].orEmpty()).toMutableSet()
        for (item in items) {
            val fields = item.asObject() ?: return false
            val id = idOf(fields["id"]) ?: return false
            val module = fields["module"].asText() ?: return false
            val name = fields["name"].asText() ?: return false
            if (!seen.add(id)) continue
            cms["$courseId"] = cms["$courseId"].orEmpty() + id
            val isVisible = fields["visible"].asBoolean() != false && fields["uservisible"].asBoolean() != false
            // With a task of its own, the task is the news.
            if (module == "label" || !isVisible || id in taskCms) continue
            val kind = if (module in TASK_MODULES) NewsKind.TASK_ACTIVITY else NewsKind.MATERIAL
            found += WatchNews(kind, "cm:$courseId:$id:added", courseId, name, cmId = id)
        }
        return true
    }
}
