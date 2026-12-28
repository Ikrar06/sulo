package dev.ikrar.sulo.core.moodle

import dev.ikrar.sulo.core.text.trimSpace
import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.json.parseJson
import dev.ikrar.sulo.core.request.CallResult
import dev.ikrar.sulo.core.request.MoodleCalls

// The answers of the five functions Sulo reads with, reduced to what it uses. Words Moodle translates (formattedtime,
// modname, action.name) are checked but never kept: kinds come from codes and times from timestamps.

internal data class SessionAnswer(val userId: Long, val secondsLeft: Double)

internal data class CalendarEvent(
    val id: Long,
    val name: String,
    /** The activity's name without Moodle's "is due". */
    val activityName: String?,
    val module: String?,
    val instance: Long?,
    val dueAt: Long,
    val isOverdue: Boolean,
    val courseId: Long,
    val url: String,
    /** The address of the action's button, for an event without one of its own. */
    val actionUrl: String?,
)

internal data class CourseState(val courseId: Long, val sections: List<CourseSection>, val items: List<CourseItem>)

internal data class CourseSection(
    val id: Long,
    val number: Long,
    val title: String,
    val itemIds: List<Long>,
    val isVisible: Boolean,
    /** The lecturer marked it as the current week. */
    val isCurrent: Boolean,
)

internal data class CourseItem(
    val id: Long,
    val name: String,
    val module: String,
    val isVisible: Boolean,
    val isOpenToUser: Boolean,
    val sectionId: Long,
    /** Null for what has no page of its own, such as a label. */
    val url: String?,
    /** The name of its section, when that has one. */
    val section: String? = null,
    val isComplete: Boolean = false,
    /** The student ticks it off by hand. */
    val hasOwnTick: Boolean = false,
)

/** Without the message itself, which may hold a grade or a lecturer's comment. */
internal data class PopupNotification(
    val id: Long,
    val subject: String,
    val component: String,
    val eventType: String,
    val createdAt: Long,
    val isRead: Boolean,
    val contextUrl: String?,
    /** Read once for the course's id, then dropped. */
    val customData: String?,
)

internal data class EnrolledCourse(
    val id: Long,
    val fullName: String,
    val shortName: String,
    val startsAt: Long,
    /** 0 when not set. */
    val endsAt: Long,
)

/** Data, or why there is none. Broken data is never an empty list: Sulo would tell the student nothing is due. */
internal class Parsed<T : Any>(
    val data: T?,
    /** The function that was asked. */
    val where: String,
    /** Moodle's own error for this call. */
    val errorcode: String? = null,
    /** Paths and codes of what did not fit, when the answer has another shape. */
    val problems: List<String> = emptyList(),
)

internal fun parseSession(result: CallResult): Parsed<SessionAnswer> = parse(MoodleCalls.SESSION, result) {
    SessionAnswer(integerFrom(1, "userid"), number("timeremaining"))
}

internal fun parseCalendar(result: CallResult): Parsed<List<CalendarEvent>> = parse(MoodleCalls.CALENDAR, result) {
    val events = list("events") { calendarEvent() }
    numberIfAny("firstid")
    numberIfAny("lastid")
    events
}

private fun FieldReader.calendarEvent(): CalendarEvent {
    val event = CalendarEvent(
        id = integer("id"),
        name = text("name"),
        activityName = textIfAny("activityname"),
        module = textOrNull("modulename"),
        instance = integerOrNull("instance"),
        dueAt = integerFrom(0, "timesort"),
        isOverdue = boolean("overdue"),
        courseId = child("course").integer("id"),
        url = "",
        actionUrl = childOrNull("action")?.plainTextOf("url"),
    )
    return event.copy(url = text("url"))
}

/** This one answers with JSON inside a text. */
internal fun parseCourseState(result: CallResult): Parsed<CourseState> {
    val where = MoodleCalls.COURSE_STATE
    result.errorcode?.let { return Parsed(null, where, errorcode = it) }
    val text = result.data.asText() ?: return Parsed(null, where, problems = listOf("(root): ${FieldReader.WRONG_TYPE}"))
    val inner = parseJson(text) ?: return Parsed(null, where, problems = listOf("(root): custom"))
    return parse(where, CallResult(inner, null)) {
        val course = child("course").id("id")
        val sections = list("section") { courseSection() }
        val titles = sections.associate { it.id to it.title.trimSpace() }
        CourseState(course, sections, list("cm") { courseItem() }.map { it.copy(section = titles[it.sectionId]?.ifEmpty { null }) })
    }
}

private fun FieldReader.courseSection(): CourseSection {
    val id = id("id")
    val number = integer("number")
    val title = textIfPresent("title")
    val rawTitle = textIfPresent("rawtitle")
    val section = CourseSection(id, number, title ?: rawTitle.orEmpty(), ids("cmlist"), boolean("visible"), boolean("current"))
    if (isFine && title == null && rawTitle == null) problem("title", "custom")
    return section
}

private fun FieldReader.courseItem(): CourseItem {
    val id = id("id")
    val name = text("name")
    text("modname")
    return CourseItem(id, name, text("module"), boolean("visible"), boolean("uservisible"), id("sectionid"), textIfPresent("url"))
}

internal fun parseNotifications(result: CallResult): Parsed<List<PopupNotification>> = parse(MoodleCalls.NOTIFICATIONS, result) {
    val notifications = list("notifications") {
        PopupNotification(
            integer("id"), text("subject"), text("component"), text("eventtype"), integerFrom(0, "timecreated"),
            boolean("read"), textIfAny("contexturl"), textIfAny("customdata"),
        )
    }
    integerFrom(0, "unreadcount")
    notifications
}

internal fun parseCourses(result: CallResult): Parsed<List<EnrolledCourse>> = parse(MoodleCalls.COURSES, result) {
    val courses = list("courses") {
        val course = EnrolledCourse(
            integer("id"), text("fullname"), text("shortname"), integerFrom(0, "startdate"), integerFrom(0, "enddate"),
        )
        boolean("isfavourite")
        boolean("hidden")
        text("viewurl")
        course
    }
    integer("nextoffset")
    courses
}

internal fun <T : Any> parse(where: String, result: CallResult, read: FieldReader.() -> T): Parsed<T> {
    result.errorcode?.let { return Parsed(null, where, errorcode = it) }
    val fields = result.data.asObject()
        ?: return Parsed(null, where, problems = listOf("(root): ${FieldReader.WRONG_TYPE}"))
    val problems = mutableListOf<String>()
    val data = FieldReader(fields, "", problems).read()
    return if (problems.isEmpty()) Parsed(data, where) else Parsed(null, where, problems = problems)
}
