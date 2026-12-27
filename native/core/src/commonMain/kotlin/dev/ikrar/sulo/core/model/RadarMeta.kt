package dev.ikrar.sulo.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A course whose structure could not be read because this user may not see it. */
@Serializable
public data class CourseAccess(
    /** In a row; a good read starts again. */
    val failures: Int,
    val lastFailedAt: Long,
    val lastErrorcode: String,
    /** Failed often enough to be shown in the course's settings. */
    val flagged: Boolean,
)

@Serializable
public enum class RadarNews {
    @SerialName("ok") OK,
    @SerialName("skipped") SKIPPED,
    @SerialName("broken") BROKEN,
    @SerialName("error") ERROR,
}

/** What the last radar pass did, in codes and counts, for the diagnosis in the settings. */
@Serializable
public data class RadarRun(
    val at: Long,
    /** Course structures asked for. */
    val planned: Int,
    val stored: Int,
    /** Moodle's error codes with their counts. */
    val errors: Map<String, Int>,
    val notifications: RadarNews,
    /** Why the radar did not run, or what stopped it. */
    val failure: String? = null,
)

@Serializable
public data class RadarMeta(
    /** By course id. */
    val stateCheckedAt: Map<String, Long>,
    /** The highest notification id seen; null until the first fetch, which only sets it. */
    val notificationsLastId: Long?,
    /** The first calendar sync says nothing about new tasks; afterwards this is true. */
    val calendarBaseline: Boolean,
    val courseAccess: Map<String, CourseAccess>? = null,
    val notificationsFetchedAt: Long? = null,
    /** The last small page was all new, so there may be more: ask for the full page next time. */
    val notificationsWide: Boolean? = null,
    val lastRun: RadarRun? = null,
)

/** Counts on this device only, never sent. */
@Serializable
public data class LocalStats(
    val notifyFailures: Int,
    val lastNotifyFailureAt: Long?,
    val courseAccessFailures: Int? = null,
    val courseOtherFailures: Int? = null,
)
