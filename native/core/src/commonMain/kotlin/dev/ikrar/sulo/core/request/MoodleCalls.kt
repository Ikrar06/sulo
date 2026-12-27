package dev.ikrar.sulo.core.request

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** One Moodle function with its arguments. */
public class MoodleCall internal constructor(public val methodname: String, internal val args: JsonObject)

private const val DAY = 86_400L

/** The five functions Sulo may read with, and the only place their arguments are written. */
public object MoodleCalls {
    internal const val SESSION: String = "core_session_time_remaining"
    internal const val CALENDAR: String = "core_calendar_get_action_events_by_timesort"
    internal const val COURSE_STATE: String = "core_courseformat_get_state"
    internal const val NOTIFICATIONS: String = "message_popup_get_popup_notifications"
    internal const val COURSES: String = "core_course_get_enrolled_courses_by_timeline_classification"

    /** Names the account a token belongs to. Of the answer only the number is read. */
    internal const val SITE_INFO: String = "core_webservice_get_site_info"

    private val allowed = setOf(SESSION, CALENDAR, COURSE_STATE, NOTIFICATIONS, COURSES)

    /** SESSION and COURSE_STATE exist only for the web session. */
    private val allowedByToken = setOf(SITE_INFO, CALENDAR, NOTIFICATIONS, COURSES)

    public fun isAllowed(methodname: String): Boolean = methodname in allowed

    public fun isAllowedByToken(methodname: String): Boolean = methodname in allowedByToken

    internal fun siteInfo(): MoodleCall = MoodleCall(SITE_INFO, JsonObject(emptyMap()))

    public fun sessionTimeRemaining(): MoodleCall = MoodleCall(SESSION, JsonObject(emptyMap()))

    public fun calendarActionEvents(now: Long): MoodleCall = MoodleCall(
        CALENDAR,
        buildJsonObject {
            put("timesortfrom", now - Limits.CALENDAR_LOOKBACK_DAYS * DAY)
            put("timesortto", now + Limits.CALENDAR_LOOKAHEAD_DAYS * DAY)
            put("limitnum", Limits.CALENDAR_LIMIT)
        },
    )

    public fun courseState(courseId: Long): MoodleCall =
        MoodleCall(COURSE_STATE, JsonObject(mapOf("courseid" to JsonPrimitive(courseId))))

    public fun popupNotifications(userId: Long, limit: Int = Limits.NOTIFICATIONS_LIMIT): MoodleCall = MoodleCall(
        NOTIFICATIONS,
        buildJsonObject {
            put("useridto", userId)
            put("limit", limit)
            put("offset", 0)
        },
    )

    public fun enrolledCourses(inProgressOnly: Boolean = false): MoodleCall = MoodleCall(
        COURSES,
        buildJsonObject {
            put("classification", if (inProgressOnly) "inprogress" else "all")
            put("limit", 0)
            put("offset", 0)
        },
    )
}
