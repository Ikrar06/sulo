package dev.ikrar.sulo.core.model

import kotlinx.serialization.Serializable

@Serializable
public data class Task(
    /** Calendar event id, the stable key for reminders. */
    val eventId: Long,
    val cmId: Long?,
    val courseId: Long,
    val name: String,
    /** Module code ("assign", "quiz"), never the translated name. */
    val module: String,
    val dueAt: Long?,
    val url: String,
    val overdue: Boolean,
    val firstSeenAt: Long,
    val lastSeenAt: Long,
    /** Set when the task left the calendar: probably submitted. */
    val missingSince: Long?,
    /** It left because its due date passed out of the window, so Sulo cannot tell whether it was handed in. */
    val pastWindow: Boolean? = null,
    /** Known only from the course's grade report; it has no due date. */
    val fromReport: Boolean? = null,
)

@Serializable
public data class TaskStep(val id: String, val text: String, val done: Boolean)

/** What the user added to a task on this device. Never sent to SIKOLA. */
@Serializable
public data class TaskLocalState(
    val eventId: Long,
    val doneManually: Boolean,
    val snoozedUntil: Long?,
    val steps: List<TaskStep>,
    val note: String,
    val customDueAt: Long? = null,
    /** When it was marked done; null for a mark from 1.2.0, which did not keep the time. */
    val doneAt: Long? = null,
)
