package dev.ikrar.sulo.core.news

import dev.ikrar.sulo.core.check.Moved
import dev.ikrar.sulo.core.model.Change
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.model.ForumSetup
import dev.ikrar.sulo.core.model.Task
import dev.ikrar.sulo.core.moodle.Announcement
import dev.ikrar.sulo.core.moodle.BookItem
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.tasks.ASSIGN_MODULE
import dev.ikrar.sulo.core.write.SikolaWrites

/** What to compare with next time, and what is news now. */
internal class Compared<T>(val next: T, val changes: List<Change>)

internal fun modulePage(module: String, cmId: Long): String = "${Limits.SIKOLA_ORIGIN}/mod/$module/view.php?id=$cmId"

/**
 * One course's grades. Without [before] this is the first look, which says nothing. The mark itself never goes into a
 * change, and one that is hidden or taken away again is no news.
 */
internal fun compareGrades(before: Map<String, GradeNote>?, items: List<BookItem>, courseId: Long, now: Long): Compared<Map<String, GradeNote>> {
    val next = items.associate { item ->
        val old = before?.get(item.id.toString())
        val isSame = old != null && old.raw == item.raw && old.hasComment == item.hasComment
        item.id.toString() to if (isSame) old else GradeNote(item.raw, item.hasComment, now)
    }
    if (before == null) return Compared(next, emptyList())
    val changes = items.mapNotNull { item ->
        val old = before[item.id.toString()]
        val kind = when {
            item.raw != null && old?.raw == null -> ChangeKind.GRADE
            item.raw != null && item.raw != old?.raw -> ChangeKind.GRADE_CHANGED
            item.hasComment && old?.hasComment != true -> ChangeKind.COMMENT
            else -> return@mapNotNull null
        }
        val url = if (item.module != null && item.cmId != null) modulePage(item.module, item.cmId) else null
        Change(kind, courseId, item.cmId, item.module, item.name, url, since = old?.at, key = item.id.toString())
    }
    return Compared(next, changes)
}

/**
 * What the calendar says about work handed in. Moodle takes an assignment off it once it is handed in, by the student or
 * by their group, and puts it back when it is given back; SIKOLA's marks of change tell those from the student's own
 * ticks. They never tell who of a group did it: Moodle writes the hand-in down for every member. So the group's work is
 * news unless it went through Sulo, by [own], after [last], the check before this one.
 */
internal fun compareHandIns(previous: List<Task>, next: List<Task>, moved: Map<Long, Moved>, groupWork: Map<String, GroupWork>, own: SikolaWrites, last: Long, now: Long): List<Change> {
    val before = previous.associateBy { it.eventId }
    return next.mapNotNull { task ->
        val old = before[task.eventId] ?: return@mapNotNull null
        val cmId = task.cmId ?: return@mapNotNull null
        val marks = moved[task.courseId]
        if (task.module != ASSIGN_MODULE || marks == null) return@mapNotNull null
        val group = groupWork[cmId.toString()]
        val isMine = cmId in marks.handIns
        val isTicked = cmId in marks.completed && group?.hasOwnTick != false
        val goneSince = old.missingSince
        val isBack = goneSince != null && old.pastWindow != true && task.missingSince == null
        val isGone = goneSince == null && task.missingSince != null && task.pastWindow != true
        val isTakenBack = (own.takenBack[cmId.toString()] ?: 0) >= (goneSince ?: 0)
        val isHandedIn = own.submitting?.cmid == cmId || own.handedIn[cmId.toString()]?.let { it >= last } == true
        val kind = when {
            isBack && !isTakenBack && (isMine || group != null && !isTicked) -> ChangeKind.RETURNED
            isGone && group != null && !isHandedIn && !isTicked -> ChangeKind.GROUP_HANDED_IN
            else -> return@mapNotNull null
        }
        Change(kind, task.courseId, cmId, task.module, task.name, modulePage(ASSIGN_MODULE, cmId), since = goneSince ?: now)
    }
}

/** The newest one seen, and those after [before]. Changing an old one is no news. */
internal fun compareAnnouncements(before: Long?, found: List<Announcement>, forum: ForumSetup): Compared<Long> {
    val next = maxOf(before ?: 0L, found.maxOfOrNull { it.id } ?: 0L)
    val fresh = if (before == null) emptyList() else found.filter { it.id > before }.sortedBy { it.id }
    return Compared(next, fresh.map {
        val url = "${Limits.SIKOLA_ORIGIN}/mod/forum/discuss.php?d=${it.id}"
        Change(ChangeKind.ANNOUNCEMENT, forum.courseId, forum.cmId, "forum", it.subject, url, key = it.id.toString(), author = it.author, body = it.body)
    })
}
