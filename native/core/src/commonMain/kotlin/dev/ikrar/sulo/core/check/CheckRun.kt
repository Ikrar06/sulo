package dev.ikrar.sulo.core.check

import dev.ikrar.sulo.core.account.isAccountPending
import dev.ikrar.sulo.core.courses.activeCourseIds
import dev.ikrar.sulo.core.model.Change
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.model.ClientRefusal
import dev.ikrar.sulo.core.model.RadarMeta
import dev.ikrar.sulo.core.model.SessionState
import dev.ikrar.sulo.core.model.SkipReason
import dev.ikrar.sulo.core.model.SyncOutcome
import dev.ikrar.sulo.core.model.SyncResult
import dev.ikrar.sulo.core.model.SyncStatus
import dev.ikrar.sulo.core.moodle.CourseUpdate
import dev.ikrar.sulo.core.moodle.parseCourseContents
import dev.ikrar.sulo.core.moodle.parseForums
import dev.ikrar.sulo.core.moodle.parseGradeBook
import dev.ikrar.sulo.core.moodle.parseGradeItems
import dev.ikrar.sulo.core.moodle.parseGroupWork
import dev.ikrar.sulo.core.moodle.parseNotifications
import dev.ikrar.sulo.core.news.compareHandIns
import dev.ikrar.sulo.core.moodle.parseUpdates
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.radar.RadarAnswers
import dev.ikrar.sulo.core.radar.RadarPlan
import dev.ikrar.sulo.core.radar.applyRadar
import dev.ikrar.sulo.core.radar.isLeftAlone
import dev.ikrar.sulo.core.radar.logChanges
import dev.ikrar.sulo.core.radar.scanNotifications
import dev.ikrar.sulo.core.request.CallResult
import dev.ikrar.sulo.core.request.GateOutcome
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.request.MoodleCall
import dev.ikrar.sulo.core.request.MoodleCalls
import dev.ikrar.sulo.core.request.NOT_RUN
import dev.ikrar.sulo.core.request.NativeLimits
import dev.ikrar.sulo.core.request.OutcomeKind
import dev.ikrar.sulo.core.request.RequestOptions
import dev.ikrar.sulo.core.request.readSession
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.storage.writeUser
import dev.ikrar.sulo.core.sync.Applied
import dev.ikrar.sulo.core.sync.SYNC_STATUS_KEY
import dev.ikrar.sulo.core.sync.SyncAnswers
import dev.ikrar.sulo.core.sync.SyncListener
import dev.ikrar.sulo.core.sync.SyncStage
import dev.ikrar.sulo.core.sync.SyncTools
import dev.ikrar.sulo.core.sync.brokenAt
import dev.ikrar.sulo.core.sync.recap
import dev.ikrar.sulo.core.sync.transportOutcome
import dev.ikrar.sulo.core.tasks.compareTaskTexts
import dev.ikrar.sulo.core.tasks.parseTaskDetails
import dev.ikrar.sulo.core.tasks.withDetails
import dev.ikrar.sulo.core.token.SikolaToken

/** Grades SIKOLA would not give are asked again after a day. */
private const val GRADES_AGAIN_SEC = 24 * 3600L

/** The first request: the calendar, the notifications, the course list when due, and what moved in which course. */
private class Head(val userId: Long, val radar: RadarMeta, val notes: CheckNotes, val withList: Boolean, val readsAll: Boolean, val watched: List<Long>, val returning: Set<Long>, /** The twice-daily comparison. */ val isDue: Boolean) {

    val newsLimit = if (radar.notificationsLastId == null || radar.notificationsWide == true) Limits.NOTIFICATIONS_LIMIT else Limits.NOTIFICATIONS_LIMIT_SMALL

    fun calls(now: Long) = listOf(MoodleCalls.calendarActionEvents(now), MoodleCalls.popupNotifications(userId, newsLimit)) +
        (if (withList) listOf(MoodleCalls.enrolledCourses(), MoodleCalls.enrolledCourses(inProgressOnly = true)) else emptyList()) +
        watched.map { MoodleCalls.updatesSince(it, notes.courses.getValue(it.toString()).askSince) }

    val firstUpdate = if (withList) 4 else 2
}

/** What has to be read of which course, and the courses SIKOLA already refused. */
private class Wanted(val contents: List<Long>, val grades: List<Long>, val refused: Map<Long, CallResult>, val updates: Map<Long, List<CourseUpdate>>,
    val moved: Map<Long, Moved>, val told: Set<Long>, val active: Set<Long>,
)

/** The phone's check of every followed course, with the token. One request when nothing changed. */
internal class CheckRun(private val tools: SyncTools, private val tokens: SikolaToken, private val cause: CheckCause, private val wantsCourseList: Boolean, private val listener: SyncListener?) {
    private val store = tools.store
    private val now = tools.clock.nowSeconds()
    private val answers = SyncAnswers(store, tools.clock, tools.random, tools.settings.backoffMinutes)
    private val options = RequestOptions(cause.source)

    /** Null when the token cannot be used: then the web session is the way. */
    suspend fun run(): SyncOutcome? {
        val userId = currentUser(store) ?: return null
        if (isAccountPending(store)) return null
        val last = readUser(store, userId, UserKeys.sync).lastSyncAt
        if (!wantsCourseList && last != null && now - last in 0 until cause.gapSec) return SyncOutcome(SyncResult.SKIPPED, reason = SkipReason.FRESH)
        val outcome = try {
            check(userId) ?: return null
        } catch (_: Exception) {
            brokenAt("check")
        }
        store.writeJson(SYNC_STATUS_KEY, SyncStatus(now, outcome))
        return outcome
    }

    private suspend fun check(userId: Long): SyncOutcome? {
        val head = head(userId)
        val first = tokens.askAll(head.calls(now), options.copy(withCourseList = head.withList))
        if (first.failure != null && isTokenUseless(first.failure)) return null
        if (first.failure != null && first.results.all { it.errorcode == NOT_RUN }) {
            told(SyncStage.TASKS, isOk = false)
            return transportOutcome(first.failure)
        }
        val lists = if (head.withList) first.results.subList(2, 4) else null
        val applied = keptFor(userId) { answers.keep(userId, first.results[0], lists, now) } ?: return leftBehind()
        told(SyncStage.TASKS, isOk = applied.nextTasks != null)
        told(SyncStage.COURSES, isOk = !applied.isCourseListBroken)

        val wanted = wanted(head, first, applied)
        val calls = wanted.contents.map(MoodleCalls::courseContents) + wanted.grades.map { MoodleCalls.gradeItems(it, userId) }
            // In one go, and only for courses that are read anyway.
            .let { if (wanted.contents.isEmpty()) it else it + MoodleCalls.forums(wanted.contents) + MoodleCalls.assignments(wanted.contents) }
        val second = ask(calls, first.failure)
        val contents = wanted.contents.zip(second.results).toMap()
        val grades = wanted.grades.zip(second.results.drop(wanted.contents.size)).toMap()

        val news = keptFor(userId) { compare(head, applied, wanted, first, contents, grades, second.results.takeLast(2)) } ?: return leftBehind()
        val broken = keptFor(userId) { keepCourses(head, applied, first.results[1], contents + wanted.refused, news) } ?: return leftBehind()
        val forums = news.dueForums(wanted.moved, wanted.active) { it in wanted.told || head.isDue }
        val third = ask(forums.map(MoodleCalls::announcements), second.failure)
        keptFor(userId) {
            logChanges(store, userId, forums.zip(third.results).flatMap { (forum, result) -> news.readAnnouncements(forum, result) }, now)
            writeUser(store, userId, UserKeys.newsNotes, news.notes)
        } ?: return leftBehind()
        // Never reached: its course is asked about again from where it was.
        val unread = forums.zip(third.results).filter { (_, result) -> result.errorcode == NOT_RUN }.map { (forum, _) -> forum.courseId }.toSet()
        val gradesFailed = grades.filterValues { it.errorcode != NOT_RUN }.filterNot { (id, result) -> keepGrades(userId, id, result) }.keys
        val result = applied.alsoBroken(broken)
        keptFor(userId) {
            writeNotes(head, wanted, first.servedAt ?: now, contents, grades, gradesFailed, unread)
            if (third.failure == null) answers.writeTimes(result, now)
        } ?: return leftBehind()
        if (third.failure != null) return transportOutcome(third.failure)
        readAttendance(result)
        return result.outcome(now)
    }

    private suspend fun ask(calls: List<MoodleCall>, failure: GateOutcome?): Asked =
        if (failure == null) tokens.askAll(calls, options) else Asked(calls.map { CallResult(null, NOT_RUN) }, failure)

    /** Grades, work handed in and what the courses hold now, against what the last checks saw. [setups]: of forums, then of assignments. */
    private suspend fun compare(head: Head, applied: Applied, wanted: Wanted, first: Asked, contents: Map<Long, CallResult>, grades: Map<Long, CallResult>, setups: List<CallResult>): CheckNews {
        val told = head.radar.notificationsLastId?.let { last -> parseNotifications(first.results[1]).data?.let { scanNotifications(it, last, Limits.SIKOLA_ORIGIN) } }
        val news = CheckNews(readUser(store, head.userId, UserKeys.newsNotes).without(head.returning), told?.changes.orEmpty().mapNotNull { it.notification }, now)
        // Before the new setup: a course that is new here has nothing to compare with.
        val handIns = compareHandIns(applied.previousTasks, applied.tasks, wanted.moved, news.notes.groupWork, readUser(store, head.userId, UserKeys.sikolaWrites), readUser(store, head.userId, UserKeys.sync).lastSyncAt ?: 0, now)
        val courses = contents.mapNotNull { (id, result) -> parseCourseContents(result).data?.let { id to it.items } }.toMap()
        if (courses.isNotEmpty()) news.readCourses(courses, parseForums(setups[0]).data, parseGroupWork(setups[1]).data)
        val log = readUser(store, head.userId, UserKeys.changes)
        val changes = grades.flatMap { (id, result) -> parseGradeBook(result, head.userId).data?.let { news.readGrades(id, it, log) }.orEmpty() }
        // The lecturer's words about why it is given back are not news of their own.
        val returned = handIns.filter { it.kind == ChangeKind.RETURNED }.map { it.cmId }.toSet()
        val texts = setups.getOrNull(1)?.let { keepTexts(head, applied, wanted, it) }.orEmpty()
        logChanges(store, head.userId, texts + handIns + changes.filterNot { it.kind == ChangeKind.COMMENT && it.cmId in returned }, now)
        writeUser(store, head.userId, UserKeys.newsNotes, news.notes)
        return news
    }

    /** What lecturers wrote about the assignments of the courses just read. Returns what changed in it. */
    private suspend fun keepTexts(head: Head, applied: Applied, wanted: Wanted, setup: CallResult): List<Change> {
        val userId = head.userId
        val moved = wanted.moved.filterValues { it.contents }.keys.map { it.toString() }
        val materials = readUser(store, userId, UserKeys.materials)
        if (moved.any { it in materials }) writeUser(store, userId, UserKeys.materials, materials.mapValues { (id, kept) -> if (id in moved) kept.copy(at = 0) else kept })
        val read = parseTaskDetails(setup, now) ?: return emptyList()
        val before = readUser(store, userId, UserKeys.taskDetails)
        writeUser(store, userId, UserKeys.taskDetails, withDetails(before, read, wanted.contents.toSet(), applied.courses.map { it.id }.toSet()))
        return compareTaskTexts(before, read, applied.tasks).filterNot { it.courseId in head.returning }
    }

    private suspend fun head(userId: Long): Head {
        val radar = readUser(store, userId, UserKeys.radar)
        val notes = readUser(store, userId, UserKeys.checks)
        val listAt = readUser(store, userId, UserKeys.sync).lastCourseListAt
        val isListDue = listAt == null || wantsCourseList || now - listAt >= Limits.COURSE_LIST_MIN_GAP_H * 3600
        val isDue = notes.fullAt == null || now - notes.fullAt !in 0 until NativeLimits.FULL_CHECK_GAP_SEC
        val readsAll = cause.readsAll || isDue
        val known = readUser(store, userId, UserKeys.snapshots)
        val active = activeCourseIds(readUser(store, userId, UserKeys.courses)).filterNot { isLeftAlone(radar, it, now) }
        val returning = notes.returning(active)
        // Also when everything is read: only the marks say who handed in and which announcements are new.
        val watched = active.filter { it.toString() in notes.courses && it.toString() in known && it !in returning }
        return Head(userId, radar, notes, isListDue, readsAll, watched, returning, isDue)
    }

    private fun wanted(head: Head, first: Asked, applied: Applied): Wanted {
        val answered = head.watched.withIndex().associate { (index, id) -> id to first.results[head.firstUpdate + index] }
        val read = answered.mapValues { parseUpdates(it.value) }
        val refused = answered.filter { (id, result) -> !head.readsAll && result.errorcode != NOT_RUN && read.getValue(id).data == null && result.errorcode != null }
        val updates = read.mapNotNull { (id, parsed) -> parsed.data?.let { id to it } }.toMap()
        val moved = updates.mapValues { (id, found) -> movedSince(head.notes.courses.getValue(id.toString()), found) }
        val told = toldCourses(head, first.results[1])
        // Not reached this time: its mark stays as it is, and the next check asks again.
        val skipped = answered.filterValues { !head.readsAll && it.errorcode == NOT_RUN }.keys
        val active = activeCourseIds(applied.courses).filter { it !in refused && it !in skipped && !isLeftAlone(head.radar, it, now) }
        // A course without marks is new, or its answer about them made no sense: read whole.
        fun isWhole(id: Long) = head.readsAll || id !in updates || id in told
        val gradesDue = active.filter { isWhole(it) || moved.getValue(it).grades }.filterNot { hasGradesRefused(head, it) }
        return Wanted(active.filter { isWhole(it) || moved.getValue(it).contents }, gradesDue, refused, updates, moved, told, active.toSet())
    }

    private fun hasGradesRefused(head: Head, id: Long): Boolean =
        head.notes.courses[id.toString()]?.gradesFailedAt?.let { now - it in 0 until GRADES_AGAIN_SEC } == true

    /** SIKOLA's own notifications are a sign to look at that course now, for what its marks may leave out. */
    private fun toldCourses(head: Head, result: CallResult): Set<Long> {
        val last = head.radar.notificationsLastId ?: return emptySet()
        val found = parseNotifications(result).data ?: return emptySet()
        return scanNotifications(found, last, Limits.SIKOLA_ORIGIN).changes.mapNotNull { it.courseId }.toSet()
    }

    /** A course that failed keeps what is stored of it. */
    private suspend fun keepCourses(head: Head, applied: Applied, news: CallResult, courses: Map<Long, CallResult>, found: CheckNews): List<String> {
        // Its old structure goes only once there is a new one.
        val restarted = head.returning.filter { id -> courses[id]?.let { parseCourseContents(it).data } != null }.map { it.toString() }
        if (restarted.isNotEmpty()) writeUser(store, head.userId, UserKeys.snapshots, readUser(store, head.userId, UserKeys.snapshots) - restarted.toSet())
        val ids = courses.keys.toList()
        val plan = RadarPlan(head.userId, ids, withNotifications = true, notificationsLimit = head.newsLimit)
        val answered = RadarAnswers(
            plan, listOf(news) + ids.map(courses::getValue), Limits.SIKOLA_ORIGIN, applied.previousTasks, applied.nextTasks,
            MoodleCalls.CONTENTS, ::parseCourseContents, found::refine,
        )
        return applyRadar(store, answered, now).broken
    }

    /** Never fails the check: grades are read again another time. */
    private suspend fun keepGrades(userId: Long, courseId: Long, result: CallResult): Boolean = try {
        val report = parseGradeItems(result, userId).data
        if (report != null) tools.grades.keepReport(userId, courseId, report, now)
        report != null
    } catch (_: Exception) {
        false
    }

    /** Only what was really read moves on; everything else is asked about from where it was. */
    private suspend fun writeNotes(head: Head, wanted: Wanted, servedAt: Long, contents: Map<Long, CallResult>, grades: Map<Long, CallResult>, gradesFailed: Set<Long>, unread: Set<Long>) {
        val before = readUser(store, head.userId, UserKeys.checks)
        val isRead = { id: Long -> contents[id]?.let { parseCourseContents(it).data != null } ?: (id in wanted.updates) }
        val hasGrades = { id: Long -> grades[id]?.errorcode != NOT_RUN }
        val done = (wanted.updates.keys + contents.keys).filter { isRead(it) && hasGrades(it) && it !in unread }
        val marks = done.associate { id ->
            val failedAt = when (id) {
                in gradesFailed -> now
                in grades -> null
                else -> before.courses[id.toString()]?.gradesFailedAt
            }
            id.toString() to CourseMark(servedAt, wanted.updates[id].orEmpty().map { it.key }, failedAt)
        }
        val isWhole = head.readsAll && (contents.values + grades.values).none { it.errorcode == NOT_RUN }
        val next = CheckNotes(if (isWhole) now else before.fullAt, before.courses + marks)
        writeUser(store, head.userId, UserKeys.checks, next)
    }

    /** Attendance has no function of its own: its page needs the web session, and waits for the next one. */
    private suspend fun readAttendance(applied: Applied) {
        if (readSession(store).state == SessionState.EXPIRED) return
        tools.alone {
            val isOk = try {
                tools.recap(applied, isFirst = false)
            } catch (_: Exception) {
                false
            }
            told(SyncStage.ATTENDANCE, isOk)
        }
    }

    /** Null when the account changed or was deleted while SIKOLA was answering: then nothing is stored. */
    private suspend fun <T : Any> keptFor(userId: Long, keep: suspend () -> T): T? = tools.turn.run {
        if (currentUser(store) == userId && !isAccountPending(store)) keep() else null
    }

    private fun leftBehind() = SyncOutcome(SyncResult.SKIPPED, reason = SkipReason.ACCOUNT_MISMATCH)

    private fun isTokenUseless(outcome: GateOutcome): Boolean = when (outcome.kind) {
        OutcomeKind.TOKEN_ENDED, OutcomeKind.SERVICE_OFF, OutcomeKind.LOGIN_REQUIRED -> true
        else -> outcome.refusal == ClientRefusal.NO_TOKEN
    }

    private fun told(stage: SyncStage, isOk: Boolean) {
        try {
            listener?.onStage(stage, isOk)
        } catch (_: Exception) {
            // A screen that fails to draw never ends a check.
        }
    }
}
