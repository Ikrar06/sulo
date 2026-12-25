package dev.ikrar.sulo.core.tasks

import kotlinx.serialization.Serializable

/** The module code an added task carries, never a Moodle one. */
public const val OWN_MODULE: String = "own"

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
