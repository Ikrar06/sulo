package dev.ikrar.sulo.core.tasks

import dev.ikrar.sulo.core.model.Task
import dev.ikrar.sulo.core.text.collapseSpace
import dev.ikrar.sulo.core.text.trimSpace
import kotlinx.serialization.Serializable

/** The module code an added task carries, never a Moodle one. */
public const val OWN_MODULE: String = "own"
public const val OWN_TITLE_MAX: Int = 120

/** The course an added task without one shows under. No SIKOLA course has this id. */
public const val NO_COURSE: Long = 0

/** A task the student added. It stays on the device, unless they choose to have its time in their SIKOLA calendar. */
@Serializable
public data class OwnTask(
    /** Negative and never reused, so it never meets a SIKOLA event id. */
    val id: Long,
    val title: String,
    val courseId: Long? = null,
    val dueAt: Long? = null,
    val createdAt: Long,
)

public fun isOwnTask(task: Task): Boolean = task.module == OWN_MODULE

/** Whether a task counts in lists, reminders and the morning summary. */
public fun followsTask(activeCourseIds: Set<Long>, task: Task): Boolean = isOwnTask(task) || task.courseId in activeCourseIds

/** The title as stored, or null when nothing is left of it. */
public fun cleanTitle(raw: String): String? = raw.collapseSpace().take(OWN_TITLE_MAX).trimSpace().ifEmpty { null }

private fun OwnTask.asTask() = Task(
    eventId = id,
    cmId = null,
    courseId = courseId ?: NO_COURSE,
    name = title,
    module = OWN_MODULE,
    dueAt = dueAt,
    url = "",
    overdue = false,
    firstSeenAt = createdAt,
    lastSeenAt = createdAt,
    missingSince = null,
)

/** SIKOLA's tasks and the added ones, for screens and reminders. Sync and the radar never see the added ones. */
public fun withOwnTasks(tasks: List<Task>, own: List<OwnTask>): List<Task> = tasks + own.map { it.asTask() }

/** From the time, a hundred a second, and below every id in the list. */
internal fun nextOwnId(list: List<OwnTask>, now: Long): Long = minOf(-(now * 100), (list.minOfOrNull { it.id } ?: 0).coerceAtMost(0) - 1)

/** The list with one more task, or as it was when the title is empty. */
public fun addOwnTask(list: List<OwnTask>, title: String, courseId: Long?, dueAt: Long?, now: Long): List<OwnTask> {
    val clean = cleanTitle(title) ?: return list
    return list + OwnTask(nextOwnId(list, now), clean, courseId, dueAt, now)
}

/** An empty title leaves the old one. */
public fun updateOwnTask(list: List<OwnTask>, id: Long, title: String, courseId: Long?, dueAt: Long?): List<OwnTask> =
    list.map { if (it.id == id) it.copy(title = cleanTitle(title) ?: it.title, courseId = courseId, dueAt = dueAt) else it }

public fun removeOwnTask(list: List<OwnTask>, id: Long): List<OwnTask> = list.filterNot { it.id == id }
