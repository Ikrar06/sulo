package dev.ikrar.sulo.core.check

import dev.ikrar.sulo.core.model.Change
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.model.ChangeLogEntry
import dev.ikrar.sulo.core.model.ForumSetup
import dev.ikrar.sulo.core.model.KeptNotification
import dev.ikrar.sulo.core.moodle.BookItem
import dev.ikrar.sulo.core.moodle.CourseItem
import dev.ikrar.sulo.core.moodle.parseAnnouncements
import dev.ikrar.sulo.core.news.GroupWork
import dev.ikrar.sulo.core.news.NewsNotes
import dev.ikrar.sulo.core.news.compareAnnouncements
import dev.ikrar.sulo.core.news.compareGrades
import dev.ikrar.sulo.core.request.CallResult
import dev.ikrar.sulo.core.tasks.assignmentId

private const val WEEK = 7 * 86_400L

/** What one check finds by comparing with [notes]. Asks and stores nothing itself. */
internal class CheckNews(var notes: NewsNotes, private val told: List<KeptNotification>, private val now: Long) {
    private val contentsRead = mutableSetOf<Long>()
    private val gradesRead = mutableSetOf<Long>()

    /** What a course has now. A setup that could not be read is null: then the old one stays. */
    fun readCourses(courses: Map<Long, List<CourseItem>>, forums: List<ForumSetup>?, groupWork: Set<Long>?) {
        contentsRead += courses.keys
        if (forums != null) {
            val complete = courses.values.flatten().filter { it.isComplete }.map { it.id }.toSet()
            val fresh = forums.filter { it.courseId in courses }.associate { it.cmId.toString() to it.copy(isComplete = it.cmId in complete) }
            notes = notes.copy(forums = notes.forums.filterValues { it.courseId !in courses } + fresh)
        }
        if (groupWork != null) {
            val fresh = courses.flatMap { (courseId, items) -> items.filter { it.id in groupWork }.map { it.id.toString() to GroupWork(courseId, it.hasOwnTick) } }
            notes = notes.copy(groupWork = notes.groupWork.filterValues { it.courseId !in courses } + fresh)
        }
    }

    /** [log]: a grade SIKOLA already sent word of is not told again. */
    fun readGrades(courseId: Long, items: List<BookItem>, log: List<ChangeLogEntry>): List<Change> {
        gradesRead += courseId
        val key = courseId.toString()
        val compared = compareGrades(notes.grades[key], items, courseId, now)
        notes = notes.copy(grades = notes.grades + (key to compared.next))
        val known = log.filter { it.change.kind == ChangeKind.GRADE_FEEDBACK && now - it.at < WEEK }.mapNotNull { it.change.notification?.contexturl?.let(::assignmentId) }.toSet()
        return compared.changes.filterNot { it.cmId in known }.map { change ->
            change.copy(notification = told.lastOrNull { it.contexturl?.let(::assignmentId) == change.cmId && change.cmId != null })
        }
    }

    /** The announcement forums that moved or were never looked at. */
    fun dueForums(moved: Map<Long, Moved>, courseIds: Set<Long>, readsAnyway: (Long) -> Boolean): List<ForumSetup> {
        val marked = moved.values.flatMap { it.discussions }.toSet()
        return notes.forums.values.filter { it.isAnnouncements && it.courseId in courseIds }
            .filter { it.cmId in marked || it.cmId.toString() !in notes.announcements || readsAnyway(it.courseId) }
    }

    /** An answer that failed or has another shape changes nothing. */
    fun readAnnouncements(forum: ForumSetup, result: CallResult): List<Change> {
        val key = forum.cmId.toString()
        val compared = compareAnnouncements(notes.announcements[key], parseAnnouncements(result).data ?: return emptyList(), forum)
        notes = notes.copy(announcements = notes.announcements + (key to compared.next))
        return compared.changes.map { change -> change.copy(notification = told.lastOrNull { it.contexturl?.substringBefore('#') == change.url }) }
    }

    /**
     * SIKOLA's own notifications are only a sign to look: what Sulo compared itself is not told twice, and signing in
     * is nothing to tell. In a forum they may hold what other students wrote. A new forum that asks for work is a task.
     */
    fun refine(change: Change): Change? = when (change.kind) {
        ChangeKind.GRADE_FEEDBACK -> change.takeIf { it.courseId !in gradesRead }
        ChangeKind.FORUM -> change.takeIf { news -> notes.forums.values.none { it.courseId == news.courseId } }
        ChangeKind.OTHER_NOTIFICATION -> when (change.notification?.eventtype) {
            "newlogin" -> null
            "coursecontentupdated" -> change.takeIf { it.courseId !in contentsRead }
            else -> change
        }
        ChangeKind.ADDED, ChangeKind.SHOWN -> if (notes.forums[change.cmId.toString()]?.isTask == true) change.copy(isTask = true) else change
        else -> change
    }
}
