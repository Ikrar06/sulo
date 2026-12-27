package dev.ikrar.sulo.core.check

import dev.ikrar.sulo.core.account.isAccountPending
import dev.ikrar.sulo.core.courses.activeCourseIds
import dev.ikrar.sulo.core.model.ClientRefusal
import dev.ikrar.sulo.core.model.RadarMeta
import dev.ikrar.sulo.core.model.SessionState
import dev.ikrar.sulo.core.model.SkipReason
import dev.ikrar.sulo.core.model.SyncOutcome
import dev.ikrar.sulo.core.model.SyncResult
import dev.ikrar.sulo.core.model.SyncStatus
import dev.ikrar.sulo.core.moodle.CourseUpdate
import dev.ikrar.sulo.core.moodle.parseCourseContents
import dev.ikrar.sulo.core.moodle.parseGradeItems
import dev.ikrar.sulo.core.moodle.parseNotifications
import dev.ikrar.sulo.core.moodle.parseUpdates
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.radar.RadarAnswers
import dev.ikrar.sulo.core.radar.RadarPlan
import dev.ikrar.sulo.core.radar.applyRadar
import dev.ikrar.sulo.core.radar.isLeftAlone
import dev.ikrar.sulo.core.radar.scanNotifications
import dev.ikrar.sulo.core.request.CallResult
import dev.ikrar.sulo.core.request.GateOutcome
import dev.ikrar.sulo.core.request.Limits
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
import dev.ikrar.sulo.core.token.SikolaToken

/** Grades SIKOLA would not give are asked again after a day. */
private const val GRADES_AGAIN_SEC = 24 * 3600L

/** The first request: the calendar, the notifications, the course list when due, and what moved in which course. */
private class Head(val userId: Long, val radar: RadarMeta, val notes: CheckNotes, val withList: Boolean, val readsAll: Boolean, val watched: List<Long>) {
    val newsLimit = if (radar.notificationsLastId == null || radar.notificationsWide == true) Limits.NOTIFICATIONS_LIMIT else Limits.NOTIFICATIONS_LIMIT_SMALL

    fun calls(now: Long) = listOf(MoodleCalls.calendarActionEvents(now), MoodleCalls.popupNotifications(userId, newsLimit)) +
        (if (withList) listOf(MoodleCalls.enrolledCourses(), MoodleCalls.enrolledCourses(inProgressOnly = true)) else emptyList()) +
        watched.map { MoodleCalls.updatesSince(it, notes.courses.getValue(it.toString()).askSince) }

    val firstUpdate = if (withList) 4 else 2
}

/** What has to be read of which course, and the courses SIKOLA already refused. */
private class Wanted(val contents: List<Long>, val grades: List<Long>, val refused: Map<Long, CallResult>, val updates: Map<Long, List<CourseUpdate>>)

/** The phone's check of every followed course, with the token. One request when nothing changed. */
internal class CheckRun(private val tools: SyncTools, private val tokens: SikolaToken, private val cause: CheckCause, private val wantsCourseList: Boolean, private val listener: SyncListener?) {
    private val store = tools.store
    private val now = tools.clock.nowSeconds()
    private val answers = SyncAnswers(store, tools.clock, tools.random)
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
        val second = if (first.failure == null) tokens.askAll(calls, options) else Asked(calls.map { CallResult(null, NOT_RUN) }, first.failure)
        val contents = wanted.contents.zip(second.results).toMap()
        val grades = wanted.grades.zip(second.results.drop(wanted.contents.size)).toMap()

        val broken = keptFor(userId) { keepCourses(head, applied, first.results[1], contents + wanted.refused) } ?: return leftBehind()
        val gradesFailed = grades.filterValues { it.errorcode != NOT_RUN }.filterNot { (id, result) -> keepGrades(userId, id, result) }.keys
        val result = applied.alsoBroken(broken)
        keptFor(userId) {
            writeNotes(head, wanted, first.servedAt ?: now, contents, grades, gradesFailed)
            if (second.failure == null) answers.writeTimes(result, now)
        } ?: return leftBehind()
        if (second.failure != null) return transportOutcome(second.failure)
        readAttendance(result)
        return result.outcome(now)
    }

    private suspend fun head(userId: Long): Head {
        val radar = readUser(store, userId, UserKeys.radar)
        val notes = readUser(store, userId, UserKeys.checks)
        val listAt = readUser(store, userId, UserKeys.sync).lastCourseListAt
        val isListDue = listAt == null || wantsCourseList || now - listAt >= Limits.COURSE_LIST_MIN_GAP_H * 3600
        val readsAll = cause.readsAll || notes.fullAt == null || now - notes.fullAt !in 0 until NativeLimits.FULL_CHECK_GAP_SEC
        val known = readUser(store, userId, UserKeys.snapshots)
        val active = activeCourseIds(readUser(store, userId, UserKeys.courses)).filterNot { isLeftAlone(radar, it, now) }
        val watched = if (readsAll) emptyList() else active.filter { it.toString() in notes.courses && it.toString() in known }
        return Head(userId, radar, notes, isListDue, readsAll, watched)
    }

    private fun wanted(head: Head, first: Asked, applied: Applied): Wanted {
        val answered = head.watched.withIndex().associate { (index, id) -> id to first.results[head.firstUpdate + index] }
        val read = answered.mapValues { parseUpdates(it.value) }
        val refused = answered.filter { (id, result) -> result.errorcode != NOT_RUN && read.getValue(id).data == null && result.errorcode != null }
        val updates = read.mapNotNull { (id, parsed) -> parsed.data?.let { id to it } }.toMap()
        val moved = updates.mapValues { (id, found) -> movedSince(head.notes.courses.getValue(id.toString()), found) }
        val told = toldCourses(head, first.results[1])
        // Not reached this time: its mark stays as it is, and the next check asks again.
        val skipped = answered.filterValues { it.errorcode == NOT_RUN }.keys
        val active = activeCourseIds(applied.courses).filter { it !in refused && it !in skipped && !isLeftAlone(head.radar, it, now) }
        // A course without marks is new, or its answer about them made no sense: read whole.
        fun isWhole(id: Long) = head.readsAll || id !in updates || id in told
        val gradesDue = active.filter { isWhole(it) || moved.getValue(it).grades }.filterNot { hasGradesRefused(head, it) }
        return Wanted(active.filter { isWhole(it) || moved.getValue(it).contents }, gradesDue, refused, updates)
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
    private suspend fun keepCourses(head: Head, applied: Applied, news: CallResult, courses: Map<Long, CallResult>): List<String> {
        val ids = courses.keys.toList()
        val plan = RadarPlan(head.userId, ids, withNotifications = true, notificationsLimit = head.newsLimit)
        val found = RadarAnswers(
            plan, listOf(news) + ids.map(courses::getValue), Limits.SIKOLA_ORIGIN, applied.previousTasks, applied.nextTasks,
            MoodleCalls.CONTENTS, ::parseCourseContents,
        )
        return applyRadar(store, found, now).broken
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
    private suspend fun writeNotes(head: Head, wanted: Wanted, servedAt: Long, contents: Map<Long, CallResult>, grades: Map<Long, CallResult>, gradesFailed: Set<Long>) {
        val before = readUser(store, head.userId, UserKeys.checks)
        val isRead = { id: Long -> contents[id]?.let { parseCourseContents(it).data != null } ?: (id in wanted.updates) }
        val hasGrades = { id: Long -> grades[id]?.errorcode != NOT_RUN }
        val done = (wanted.updates.keys + contents.keys).filter { isRead(it) && hasGrades(it) }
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
