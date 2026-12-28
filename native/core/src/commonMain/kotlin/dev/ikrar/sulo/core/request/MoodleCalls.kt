package dev.ikrar.sulo.core.request

import dev.ikrar.sulo.core.model.ForumSetup
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** One Moodle function with its arguments. */
public class MoodleCall internal constructor(public val methodname: String, internal val args: JsonObject)

private const val DAY = 86_400L
private const val ANNOUNCEMENTS_LIMIT = 10

/** The five functions Sulo may read with, and the only place their arguments are written. */
public object MoodleCalls {
    internal const val SESSION: String = "core_session_time_remaining"
    internal const val CALENDAR: String = "core_calendar_get_action_events_by_timesort"
    internal const val COURSE_STATE: String = "core_courseformat_get_state"
    internal const val NOTIFICATIONS: String = "message_popup_get_popup_notifications"
    internal const val COURSES: String = "core_course_get_enrolled_courses_by_timeline_classification"

    /** Names the account a token belongs to. Of the answer only the number is read. */
    internal const val SITE_INFO: String = "core_webservice_get_site_info"

    // Only for the token (2.0.0).
    internal const val UPDATES: String = "core_course_get_updates_since"
    internal const val CONTENTS: String = "core_course_get_contents"
    internal const val GRADE_ITEMS: String = "gradereport_user_get_grade_items"
    internal const val FORUMS: String = "mod_forum_get_forums_by_courses"
    internal const val ANNOUNCEMENTS: String = "mod_forum_get_forum_discussions"
    internal const val ASSIGNMENTS: String = "mod_assign_get_assignments"

    private val allowed = setOf(SESSION, CALENDAR, COURSE_STATE, NOTIFICATIONS, COURSES)

    /** SESSION and COURSE_STATE exist only for the web session. */
    private val allowedByToken = setOf(SITE_INFO, CALENDAR, NOTIFICATIONS, COURSES, UPDATES, CONTENTS, GRADE_ITEMS, FORUMS, ANNOUNCEMENTS, ASSIGNMENTS)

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

    /** Which activities of a course moved since then, by number only. */
    public fun updatesSince(courseId: Long, since: Long): MoodleCall = MoodleCall(
        UPDATES,
        buildJsonObject {
            put("courseid", courseId)
            put("since", since)
        },
    )

    /** A course's sections and activities, without the list of files in them. */
    public fun courseContents(courseId: Long): MoodleCall = MoodleCall(
        CONTENTS,
        buildJsonObject {
            put("courseid", courseId)
            putJsonArray("options") {
                addJsonObject {
                    put("name", "excludecontents")
                    put("value", true)
                }
            }
        },
    )

    /** The same with every file's name, size and address. Large, so only when the student opens the course's materials. */
    internal fun courseFiles(courseId: Long): MoodleCall = MoodleCall(CONTENTS, buildJsonObject { put("courseid", courseId) })

    /** The student's own grades in one course. Asked with their own number: without it SIKOLA would want everyone's. */
    public fun gradeItems(courseId: Long, userId: Long): MoodleCall = MoodleCall(
        GRADE_ITEMS,
        buildJsonObject {
            put("courseid", courseId)
            put("userid", userId)
        },
    )

    /** How the forums of these courses are set up. Nobody's words are in the answer. */
    public fun forums(courseIds: List<Long>): MoodleCall =
        MoodleCall(FORUMS, buildJsonObject { putJsonArray("courseids") { courseIds.forEach { add(JsonPrimitive(it)) } } })

    /**
     * The newest announcements. Only for a forum of the kind "news", where lecturers alone can begin: in any other
     * forum these would be the words of other students.
     */
    internal fun announcements(forum: ForumSetup): MoodleCall {
        require(forum.isAnnouncements) { "not an announcement forum" }
        return MoodleCall(
            ANNOUNCEMENTS,
            buildJsonObject {
                put("forumid", forum.forumId)
                put("page", 0)
                put("perpage", ANNOUNCEMENTS_LIMIT)
            },
        )
    }

    /**
     * How the assignments of these courses are set up. Where the student's own work stands is never asked: Moodle's
     * function for it writes an empty hand-in down for every assignment that was not opened yet.
     */
    public fun assignments(courseIds: List<Long>): MoodleCall =
        MoodleCall(ASSIGNMENTS, buildJsonObject { putJsonArray("courseids") { courseIds.forEach { add(JsonPrimitive(it)) } } })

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
