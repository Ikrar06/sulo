package dev.ikrar.sulo.core.tasks

import dev.ikrar.sulo.core.account.OwnPage
import dev.ikrar.sulo.core.account.PageStatus
import dev.ikrar.sulo.core.account.ownPage
import dev.ikrar.sulo.core.courses.activeCourseIds
import dev.ikrar.sulo.core.model.GradeRead
import dev.ikrar.sulo.core.model.GradeSweepNote
import dev.ikrar.sulo.core.model.RequestSource
import dev.ikrar.sulo.core.model.SessionState
import dev.ikrar.sulo.core.model.Task
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.request.GateSettings
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.request.MoodleClient
import dev.ikrar.sulo.core.request.OutcomeKind
import dev.ikrar.sulo.core.request.readBudget
import dev.ikrar.sulo.core.request.readSession
import dev.ikrar.sulo.core.request.remainingQuota
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.storage.writeUserIfCurrent
import dev.ikrar.sulo.core.time.Clock

private const val CACHE_SEC = Limits.HTML_ON_DEMAND_TTL_H * 3600
private const val COOLDOWN_SEC = 120
private const val KEPT_MAX = 200

private const val SWEEP_GAP_SEC = 600

/** Requests the day keeps for syncs. */
private const val DAY_SPARE = 20

public enum class GradeResult {
    OK,

    /** Asked too soon again; [GradeOutcome.retryAt] says when it may. */
    COOLDOWN,

    /** [GradeOutcome.reason] says why. */
    FAILED,
    ACCOUNT_MISMATCH,
    USER_UNVERIFIED,
}

public data class GradeOutcome(
    val status: GradeResult,
    /** The grade of the task that was asked for. */
    val grade: AssignGrade? = null,
    val fetchedAt: Long? = null,
    /** Nothing was asked: the kept answer is new enough. */
    val isCached: Boolean = false,
    /** How many of the course's assignments have a grade. */
    val graded: Int = 0,
    /** Assignments just found graded, and so marked done. */
    val markedDone: Set<Long> = emptySet(),
    val retryAt: Long? = null,
    /** [GradeReasons], a refusal of the gate, or a transport failure. */
    val reason: String? = null,
)

public object GradeReasons {
    public const val NO_ACCOUNT: String = "NO_ACCOUNT"
    public const val SESSION_EXPIRED: String = "SESSION_EXPIRED"
    public const val NOT_A_TASK: String = "NOT_A_TASK"
    public const val NOT_A_COURSE: String = "NOT_A_COURSE"
    public const val REPORT_UNREADABLE: String = "REPORT_UNREADABLE"
}

public data class SweepResult(/** Course reports read. */ val read: Int, val markedDone: Int)

/**
 * The student's own grades, one page of SIKOLA for a whole course. Answers stay on this device as long as their task
 * is there, and never go into a notification, a copied list, a calendar file or a report.
 */
internal class GradeService(private val client: MoodleClient, private val store: KeyValueStore, private val clock: Clock, private val turn: StoreTurn, private val settings: GateSettings = GateSettings()) {

    /** Every assignment of a course: the kept read while it is new (unless [isAgain]), else its grade report. */
    suspend fun courseGrades(courseId: Long, isAgain: Boolean): GradeOutcome {
        val userId = currentUser(store) ?: return failed(GradeReasons.NO_ACCOUNT)
        val now = clock.nowSeconds()
        if (readUser(store, userId, UserKeys.courses).none { it.id == courseId }) return failed(GradeReasons.NOT_A_COURSE)
        val read = readUser(store, userId, UserKeys.gradeReads)[courseId.toString()]
        if (read?.unreadable == true) return failed(GradeReasons.REPORT_UNREADABLE)
        if (!isAgain && read?.fetchedAt != null && now - read.fetchedAt in 0 until CACHE_SEC) {
            val ours = gradableTasks(userId, now).filter { it.courseId == courseId }
            return GradeOutcome(GradeResult.OK, fetchedAt = read.fetchedAt, isCached = true, graded = gradedOf(userId, ours))
        }
        if (read != null && now - read.requestAt in 0 until COOLDOWN_SEC) return GradeOutcome(GradeResult.COOLDOWN, retryAt = read.requestAt + COOLDOWN_SEC)
        if (readSession(store).state == SessionState.EXPIRED) return failed(GradeReasons.SESSION_EXPIRED)

        // Before the request, so a page that never answers counts too.
        saveRead(userId, courseId, GradeRead(read?.fetchedAt, now))
        val page = page(userId, courseReportPath(courseId), now)
        if (page.status != PageStatus.OK) return failed(page)
        val report = parseCourseReport(page.html)
        if (report == null) {
            saveRead(userId, courseId, GradeRead(fetchedAt = null, requestAt = now, unreadable = true))
            return failed(GradeReasons.REPORT_UNREADABLE)
        }
        return keepReport(userId, courseId, report, now)
    }

    /** The grades of one course, from its page or from the token. */
    suspend fun keepReport(userId: Long, courseId: Long, report: Map<Long, ReportItem>, now: Long): GradeOutcome {
        val ours = turn.run {
            val before = gradableTasks(userId, now).filter { it.courseId == courseId }
            before + addFromReport(userId, courseId, report, now)
        }
        val answers = ours.mapNotNull { it.cmId }.filter { it in report }.associateWith { TaskGradeEntry(now, now, report.getValue(it).grade) }
        val marked = turn.run { saveAnswers(userId, answers) }
        saveRead(userId, courseId, GradeRead(now, now))
        return GradeOutcome(GradeResult.OK, fetchedAt = now, graded = gradedOf(userId, ours), markedDone = marked)
    }

    /** One task's grade: kept, from its course's report, or from its own page when that report cannot be read. */
    suspend fun taskGrade(cmId: Long, isAgain: Boolean): GradeOutcome {
        val userId = currentUser(store) ?: return failed(GradeReasons.NO_ACCOUNT)
        val now = clock.nowSeconds()
        val task = gradableTasks(userId, now).firstOrNull { it.cmId == cmId } ?: return failed(GradeReasons.NOT_A_TASK)
        val kept = readUser(store, userId, UserKeys.taskGrades)[cmId.toString()]
        if (!isAgain && kept?.grade != null && kept.fetchedAt != null && now - kept.fetchedAt in 0 until CACHE_SEC) {
            return GradeOutcome(GradeResult.OK, kept.grade, kept.fetchedAt, isCached = true)
        }
        if (readUser(store, userId, UserKeys.gradeReads)[task.courseId.toString()]?.unreadable == true) return assignmentPage(userId, cmId, kept, now)
        val course = courseGrades(task.courseId, isAgain)
        if (course.status != GradeResult.OK) return course
        val answer = readUser(store, userId, UserKeys.taskGrades)[cmId.toString()]?.grade
        // The report leaves out an assignment whose grade is hidden from students.
        return course.copy(grade = answer ?: AssignGrade(GradeKind.NOT_SHOWN), markedDone = course.markedDone.filter { it == cmId }.toSet())
    }

    private suspend fun assignmentPage(userId: Long, cmId: Long, kept: TaskGradeEntry?, now: Long): GradeOutcome {
        if (kept != null && now - kept.requestAt in 0 until COOLDOWN_SEC) return GradeOutcome(GradeResult.COOLDOWN, retryAt = kept.requestAt + COOLDOWN_SEC)
        if (readSession(store).state == SessionState.EXPIRED) return failed(GradeReasons.SESSION_EXPIRED)
        turn.run { saveAnswers(userId, mapOf(cmId to TaskGradeEntry(kept?.fetchedAt, now, kept?.grade))) }
        val page = page(userId, assignViewPath(cmId), now)
        if (page.status != PageStatus.OK) return failed(page)
        val grade = parseAssignGrade(page.html)
        val marked = turn.run { saveAnswers(userId, mapOf(cmId to TaskGradeEntry(now, now, grade))) }
        return GradeOutcome(GradeResult.OK, grade, now, markedDone = marked)
    }

    /**
     * Every followed course whose report is older than [freshSec], in one go, without a tap. Its pages stay outside
     * the loop guard but inside the day's budget. A refusal, an ended session or no connection ends it; the rest
     * waits for next time. Never ends a sync.
     */
    suspend fun sweep(freshSec: Int): SweepResult {
        val userId = currentUser(store) ?: return NOTHING
        if (readSession(store).state == SessionState.EXPIRED) return NOTHING
        val now = clock.nowSeconds()
        val last = readUser(store, userId, UserKeys.gradeSweep).at
        if (last != null && now - last in 0 until SWEEP_GAP_SEC) return NOTHING
        val room = remainingQuota(readBudget(store, clock), settings).posts - DAY_SPARE
        val due = if (room <= 0) emptyList() else dueCourses(userId, now, freshSec).take(room)
        if (due.isEmpty()) return NOTHING
        writeUserIfCurrent(store, userId, UserKeys.gradeSweep, GradeSweepNote(now))
        var result = NOTHING
        for (courseId in due) {
            val outcome = courseGrades(courseId, isAgain = true)
            when {
                outcome.status == GradeResult.OK -> result = SweepResult(result.read + 1, result.markedDone + outcome.markedDone.size)
                // One course with a broken page never holds the others.
                outcome.reason == GradeReasons.REPORT_UNREADABLE || outcome.reason == OutcomeKind.HTTP_ERROR.key -> Unit
                else -> break
            }
        }
        return result
    }

    private suspend fun dueCourses(userId: Long, now: Long, freshSec: Int): List<Long> {
        val courses = readUser(store, userId, UserKeys.courses)
        val followed = activeCourseIds(courses)
        val reads = readUser(store, userId, UserKeys.gradeReads)
        return courses.map { it.id }.filter { it in followed && isReportDue(reads[it.toString()], now, freshSec) }.sortedWith(sweepOrder(reads))
    }

    private suspend fun page(userId: Long, path: String, now: Long): OwnPage = ownPage(client, store, userId, path, RequestSource.ASSIGN, now)

    private suspend fun saveRead(userId: Long, courseId: Long, read: GradeRead): Unit = turn.run {
        writeUserIfCurrent(store, userId, UserKeys.gradeReads, readUser(store, userId, UserKeys.gradeReads) + (courseId.toString() to read))
    }

    private suspend fun gradableTasks(userId: Long, now: Long): List<Task> {
        val states = readUser(store, userId, UserKeys.taskState)
        return readUser(store, userId, UserKeys.tasks).filter { showsGradeCard(it, states.of(it.eventId).doneManually, now) }
    }

    private suspend fun gradedOf(userId: Long, tasks: List<Task>): Int {
        val grades = readUser(store, userId, UserKeys.taskGrades)
        return tasks.count { grades[it.cmId.toString()]?.grade?.kind == GradeKind.GRADED }
    }

    /** Assignments of the report that no task has: kept as tasks that already left SIKOLA's list. */
    private suspend fun addFromReport(userId: Long, courseId: Long, report: Map<Long, ReportItem>, now: Long): List<Task> {
        val tasks = readUser(store, userId, UserKeys.tasks)
        val known = tasks.mapNotNull { it.cmId }.toSet()
        val added = report.filter { (cmId, item) -> cmId !in known && item.grade.kind != GradeKind.UNKNOWN }.map { (cmId, item) ->
            Task(
                // Negative, so never a SIKOLA event, and far above an added task's.
                eventId = -cmId,
                cmId = cmId,
                courseId = courseId,
                name = item.name.ifEmpty { "#$cmId" },
                module = ASSIGN_MODULE,
                dueAt = null,
                url = Limits.SIKOLA_ORIGIN + assignViewPath(cmId),
                overdue = false,
                firstSeenAt = now,
                lastSeenAt = now,
                missingSince = now,
                fromReport = true,
            )
        }
        if (added.isNotEmpty()) writeUserIfCurrent(store, userId, UserKeys.tasks, tasks + added)
        return added
    }

    /** Keeps the answers of tasks that are still there, and marks done what is graded for the first time. */
    private suspend fun saveAnswers(userId: Long, answers: Map<Long, TaskGradeEntry>): Set<Long> {
        val before = readUser(store, userId, UserKeys.taskGrades)
        val tasks = readUser(store, userId, UserKeys.tasks)
        val states = readUser(store, userId, UserKeys.taskState)
        val firstGraded = answers.filter { (cmId, entry) ->
            entry.grade?.kind == GradeKind.GRADED && before[cmId.toString()]?.grade?.kind != GradeKind.GRADED
        }.keys
        val kept = tasks.mapNotNull { it.cmId?.toString() }.toSet()
        writeUserIfCurrent(store, userId, UserKeys.taskGrades, pruneGrades(before + answers.mapKeys { it.key.toString() }, kept))
        val finished = tasks.filter { it.cmId in firstGraded && !states.of(it.eventId).doneManually }
        if (finished.isNotEmpty()) {
            writeUserIfCurrent(store, userId, UserKeys.taskState, finished.fold(states) { all, task -> setDone(all, task.eventId, true) })
        }
        return finished.mapNotNull { it.cmId }.toSet()
    }

    private fun failed(reason: String) = GradeOutcome(GradeResult.FAILED, reason = reason)

    private fun failed(page: OwnPage): GradeOutcome = when (page.status) {
        PageStatus.ACCOUNT_MISMATCH -> GradeOutcome(GradeResult.ACCOUNT_MISMATCH)
        PageStatus.USER_UNVERIFIED -> GradeOutcome(GradeResult.USER_UNVERIFIED)
        else -> GradeOutcome(GradeResult.FAILED, reason = page.reason)
    }

    companion object {
        /** Opening the task list reads a report again after an hour, a sync after six. */
        const val OPEN_FRESH_SEC = 3600
        const val SYNC_FRESH_SEC = 6 * 3600
        private val NOTHING = SweepResult(read = 0, markedDone = 0)
    }
}

/** Only answers for tasks still kept, the newest by their last request. */
internal fun pruneGrades(grades: Map<String, TaskGradeEntry>, kept: Set<String>): Map<String, TaskGradeEntry> {
    val ours = grades.filterKeys { it in kept }
    if (ours.size <= KEPT_MAX) return ours
    val order = compareByDescending<Map.Entry<String, TaskGradeEntry>> { it.value.requestAt }.thenBy { it.key.toLong() }
    return ours.entries.sortedWith(order).take(KEPT_MAX).associate { it.key to it.value }
}

/** Never read, or read [freshSec] ago; not one Sulo cannot read, nor one just tried. */
internal fun isReportDue(read: GradeRead?, now: Long, freshSec: Int): Boolean = when {
    read == null -> true
    read.unreadable == true -> false
    read.fetchedAt == null -> now - read.requestAt >= COOLDOWN_SEC
    else -> now - read.fetchedAt >= freshSec
}

/** Never tried, then the oldest read, then those that failed last time: a failing course is never first in line. */
internal fun sweepOrder(reads: Map<String, GradeRead>): Comparator<Long> {
    fun hasFailed(read: GradeRead) = read.fetchedAt != read.requestAt
    fun rank(read: GradeRead?) = if (read == null) 0 else if (hasFailed(read)) 2 else 1
    fun time(read: GradeRead?): Long = if (read == null) 0 else if (hasFailed(read)) read.requestAt else read.fetchedAt ?: 0
    return compareBy({ rank(reads[it.toString()]) }, { time(reads[it.toString()]) })
}
