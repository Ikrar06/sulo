package dev.ikrar.sulo.core.sync

import dev.ikrar.sulo.core.account.markPending
import dev.ikrar.sulo.core.courses.buildCourses
import dev.ikrar.sulo.core.courses.newInProgressIds
import dev.ikrar.sulo.core.courses.scored
import dev.ikrar.sulo.core.model.CourseRecord
import dev.ikrar.sulo.core.model.RadarNews
import dev.ikrar.sulo.core.model.RadarRun
import dev.ikrar.sulo.core.model.SessionState
import dev.ikrar.sulo.core.model.SyncOutcome
import dev.ikrar.sulo.core.model.SyncResult
import dev.ikrar.sulo.core.model.Task
import dev.ikrar.sulo.core.moodle.Parsed
import dev.ikrar.sulo.core.moodle.SessionAnswer
import dev.ikrar.sulo.core.moodle.parseCalendar
import dev.ikrar.sulo.core.moodle.parseCourses
import dev.ikrar.sulo.core.moodle.parseSession
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.radar.RadarAnswers
import dev.ikrar.sulo.core.radar.applyRadar
import dev.ikrar.sulo.core.request.BACKOFF_KEY
import dev.ikrar.sulo.core.request.CallResult
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.request.MoodleCalls
import dev.ikrar.sulo.core.request.recordFailure
import dev.ikrar.sulo.core.request.writeSession
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.storage.switchUser
import dev.ikrar.sulo.core.storage.writeUser
import dev.ikrar.sulo.core.tasks.mergeTasks
import dev.ikrar.sulo.core.tasks.pruneTaskState
import dev.ikrar.sulo.core.tasks.upcomingCourseIds
import dev.ikrar.sulo.core.time.Clock

/** SIKOLA answers the session call with one of these until the user has done something there. */
private val ACTION_CODES = setOf("sitepolicynotagreed", "usernotfullysetup", "forcepasswordchange")

internal fun brokenAt(where: String) = SyncOutcome(SyncResult.PARSER_BROKEN, where = where)

/** The session call failed although the request went well. */
internal fun sessionFailure(session: Parsed<SessionAnswer>): SyncOutcome = when (val code = session.errorcode) {
    null -> brokenAt(MoodleCalls.SESSION)
    in ACTION_CODES -> SyncOutcome(SyncResult.SIKOLA_ACTION_NEEDED, code = code)
    else -> brokenAt("${MoodleCalls.SESSION} errorcode $code")
}

/** What the answers left behind, for the steps that come after and may ask SIKOLA again. */
internal class Applied(
    /** Set when nothing may follow: another account, or no session. */
    val stopped: SyncOutcome? = null,
    val userId: Long = 0,
    val previousTasks: List<Task> = emptyList(),
    /** Null when the calendar could not be read: then the tasks are the ones from before. */
    val nextTasks: List<Task>? = null,
    val courses: List<CourseRecord> = emptyList(),
    val courseListFetched: Boolean = false,
    /** Functions whose answers had another shape. */
    val broken: List<String> = emptyList(),
) {
    val tasks: List<Task> get() = nextTasks ?: previousTasks
    val isCourseListBroken: Boolean get() = MoodleCalls.COURSES in broken

    fun alsoBroken(more: List<String>) = Applied(stopped, userId, previousTasks, nextTasks, courses, courseListFetched, broken + more)

    fun outcome(now: Long): SyncOutcome = when {
        stopped != null -> stopped
        broken.isNotEmpty() -> brokenAt(broken.joinToString(", "))
        else -> SyncOutcome(SyncResult.OK, now, tasks.count { it.missingSince == null }, courseListFetched)
    }
}

/**
 * Stores what one batch answered: the account check, the tasks, the courses, then the radar. Sends nothing. A failed
 * part leaves its old data as it was.
 */
internal class SyncAnswers(private val store: KeyValueStore, private val clock: Clock, private val random: () -> Double, private val backoffMinutes: List<Int>) {

    suspend fun apply(knownUser: Long?, plan: BatchPlan, results: List<CallResult>, now: Long): Applied {
        val session = parseSession(results[0])
        val userId = session.data?.userId ?: return Applied(stopped = sessionFailure(session))
        // Another account: hidden, not deleted, and nothing of this batch is kept. The user decides.
        if (knownUser != null && knownUser != userId) {
            markPending(store, userId, now)
            return Applied(stopped = SyncOutcome(SyncResult.ACCOUNT_MISMATCH, userId = userId))
        }
        switchUser(store, userId)
        writeSession(store, clock, SessionState.OK, userId)

        val kept = keep(userId, results[1], if (plan.withCourseList) results.subList(2, 4) else null, now)
        // A plan made for this account. A first sync has none, and its courses follow in a batch of their own.
        if (knownUser != userId || plan.radar == null) return kept
        val radar = RadarAnswers(plan.radar, results.drop(plan.radarStart), Limits.SIKOLA_ORIGIN, kept.previousTasks, kept.nextTasks)
        return kept.alsoBroken(readRadar(radar, now))
    }

    /** The calendar, and [lists] when the course list was asked for: all courses, then those in progress. */
    suspend fun keep(userId: Long, calendar: CallResult, lists: List<CallResult>?, now: Long): Applied {
        val previousTasks = readUser(store, userId, UserKeys.tasks)
        val nextTasks = keepCalendar(userId, previousTasks, calendar, now)
        val upcoming = upcomingCourseIds(nextTasks ?: previousTasks, now)
        val previousCourses = readUser(store, userId, UserKeys.courses)
        val fresh = lists?.let { readCourseList(it, previousCourses, upcoming, now) }
        val courses = fresh ?: previousCourses.map { it.scored(it.id in upcoming, now) }
        if (fresh != null) suggestReview(userId, fresh)
        writeUser(store, userId, UserKeys.courses, courses)

        val broken = mutableListOf<String>()
        if (nextTasks == null) broken += MoodleCalls.CALENDAR
        if (lists != null && fresh == null) broken += MoodleCalls.COURSES
        return Applied(null, userId, previousTasks, nextTasks, courses, fresh != null, broken)
    }

    suspend fun writeTimes(applied: Applied, now: Long) {
        val before = readUser(store, applied.userId, UserKeys.sync)
        val next = before.copy(
            lastSyncAt = if (applied.broken.isEmpty()) now else before.lastSyncAt,
            lastCourseListAt = if (applied.courseListFetched) now else before.lastCourseListAt,
        )
        writeUser(store, applied.userId, UserKeys.sync, next)
    }

    private suspend fun keepCalendar(userId: Long, previous: List<Task>, result: CallResult, now: Long): List<Task>? {
        val events = parseCalendar(result).data ?: return null
        val courseEnds = readUser(store, userId, UserKeys.courses).filter { it.enddate > 0 }.associate { it.id to it.enddate }
        val tasks = mergeTasks(previous, events, now, Limits.CALENDAR_LOOKBACK_DAYS, courseEnds)
        writeUser(store, userId, UserKeys.tasks, tasks)
        val states = readUser(store, userId, UserKeys.taskState)
        writeUser(store, userId, UserKeys.taskState, pruneTaskState(states, tasks.map { it.eventId }.toSet()))
        return tasks
    }

    private fun readCourseList(lists: List<CallResult>, previous: List<CourseRecord>, upcoming: Set<Long>, now: Long): List<CourseRecord>? {
        val all = parseCourses(lists[0]).data ?: return null
        val inProgress = parseCourses(lists[1]).data ?: return null
        return buildCourses(all, inProgress.map { it.id }.toSet(), upcoming, previous, now)
    }

    /** A new semester never changes the user's choices by itself: it only suggests to look at them. */
    private suspend fun suggestReview(userId: Long, courses: List<CourseRecord>) {
        val onboarding = readUser(store, userId, UserKeys.onboarding)
        if (onboarding.completedAt == null) return
        val fresh = newInProgressIds(courses, onboarding.confirmedInProgress)
        val isSame = fresh.size == onboarding.reviewSuggested.size && fresh.all { it in onboarding.reviewSuggested }
        if (!isSame) writeUser(store, userId, UserKeys.onboarding, onboarding.copy(reviewSuggested = fresh))
    }

    /** The radar never stops the tasks: what goes wrong in it is written down and the sync goes on. */
    private suspend fun readRadar(answers: RadarAnswers, now: Long): List<String> = try {
        val outcome = applyRadar(store, answers, now)
        if (outcome.isSikolaInTrouble) recordFailure(store, clock, null, random, BACKOFF_KEY, backoffMinutes)
        outcome.broken
    } catch (_: IllegalArgumentException) {
        noteRadar(answers.plan.userId, now, answers.plan.courseIds.size, "exception")
        emptyList()
    }

    /** The radar's part of a first sync, asked for on its own. */
    suspend fun applyFirstRadar(answers: RadarAnswers, now: Long) { applyRadar(store, answers, now) }

    suspend fun noteRadar(userId: Long, now: Long, planned: Int, failure: String) {
        val radar = readUser(store, userId, UserKeys.radar)
        val run = RadarRun(now, planned, stored = 0, errors = emptyMap(), notifications = RadarNews.SKIPPED, failure = failure)
        writeUser(store, userId, UserKeys.radar, radar.copy(lastRun = run))
    }
}
