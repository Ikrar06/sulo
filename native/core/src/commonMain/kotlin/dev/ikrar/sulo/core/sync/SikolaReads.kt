package dev.ikrar.sulo.core.sync

import dev.ikrar.sulo.core.check.CheckCause
import dev.ikrar.sulo.core.check.CheckRun
import dev.ikrar.sulo.core.courses.activeCourseIds
import dev.ikrar.sulo.core.model.SessionState
import dev.ikrar.sulo.core.model.SyncOutcome
import dev.ikrar.sulo.core.net.SerialQueue
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.presensi.AttendanceOutcome
import dev.ikrar.sulo.core.presensi.AttendanceResult
import dev.ikrar.sulo.core.presensi.AttendanceService
import dev.ikrar.sulo.core.request.GateSettings
import dev.ikrar.sulo.core.request.MoodleClient
import dev.ikrar.sulo.core.request.readSession
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.tasks.GradeOutcome
import dev.ikrar.sulo.core.tasks.GradeReasons
import dev.ikrar.sulo.core.tasks.GradeResult
import dev.ikrar.sulo.core.tasks.GradeService
import dev.ikrar.sulo.core.tasks.SweepResult
import dev.ikrar.sulo.core.time.Clock
import dev.ikrar.sulo.core.token.SikolaToken
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Everything Sulo reads from SIKOLA. One of these for the whole app, with the same [turn] as whatever else changes
 * the stored data. What has started runs to its end, also when its screen is closed.
 */
public class SikolaReads(
    private val client: MoodleClient,
    private val store: KeyValueStore,
    private val clock: Clock,
    private val turn: StoreTurn,
    /** Between 0 and 1. */
    random: () -> Double,
    /** Something no other sync has, for the lock between processes. */
    newId: () -> String,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    settings: GateSettings = GateSettings(),
    /** Null in what reads with the web session alone. */
    private val tokens: SikolaToken? = null,
) {
    private val syncs = SingleFlight(store, clock, newId, dispatcher)
    private val pages = SerialQueue(dispatcher)
    private val grades = GradeService(client, store, clock, turn, settings)
    private val tools = SyncTools(client, store, clock, turn, grades, random, settings) { task -> pages.run(task) }

    /** While one runs, everybody gets its answer; then [listener] hears nothing. */
    public suspend fun sync(request: SyncRequest, listener: SyncListener? = null): SyncOutcome =
        syncs.run { SyncRun(tools, request, listener).run() }

    /**
     * What the phone does by itself and on a pull: every followed course, with the token. Without a usable token it is
     * an ordinary [sync] with the web session. nextCheckSeconds says when the next one comes.
     */
    internal suspend fun check(cause: CheckCause, wantsCourseList: Boolean = false, listener: SyncListener? = null): SyncOutcome = syncs.run {
        tokens?.let { CheckRun(tools, it, cause, wantsCourseList, listener).run() }
            ?: SyncRun(tools, SyncRequest(cause.withSession, wantsCourseList = wantsCourseList), listener).run()
    }

    /** All courses, when the attendance screen opens, or by the user's own refresh ([isForced]). */
    public suspend fun refreshAttendance(isForced: Boolean): AttendanceOutcome = attendance { it.refreshRecap(isForced) }

    /** One course's sessions, when its details open. */
    public suspend fun refreshAttendance(courseId: Long, isForced: Boolean): AttendanceOutcome =
        attendance { it.refreshCourse(courseId, isForced) }

    /** The same just before and just after a scan, when every change in it counts. Only for the student's own scan. */
    public suspend fun attendanceAroundScan(courseId: Long): AttendanceOutcome =
        attendance { it.refreshCourse(courseId, isForced = true, isForScan = true) }

    /** "Lihat nilai" on a task. */
    public suspend fun taskGrade(cmId: Long, isAgain: Boolean): GradeOutcome = grade { it.taskGrade(cmId, isAgain) }

    /** "Lihat nilai" on a course. */
    public suspend fun courseGrades(courseId: Long, isAgain: Boolean): GradeOutcome = grade { it.courseGrades(courseId, isAgain) }

    /** When the task list opens: every followed course not read in the last hour. */
    public suspend fun sweepGrades(): SweepResult = pages.run {
        try {
            grades.sweep(GradeService.OPEN_FRESH_SEC)
        } catch (_: Exception) {
            SweepResult(read = 0, markedDone = 0)
        }
    }

    private suspend fun grade(ask: suspend (GradeService) -> GradeOutcome): GradeOutcome = pages.run {
        try {
            ask(grades)
        } catch (_: Exception) {
            GradeOutcome(GradeResult.FAILED, reason = THREW)
        }
    }

    private suspend fun attendance(ask: suspend (AttendanceService) -> AttendanceOutcome): AttendanceOutcome = pages.run {
        try {
            val userId = currentUser(store)
            when {
                userId == null -> AttendanceOutcome(AttendanceResult.FAILED, reason = GradeReasons.NO_ACCOUNT)
                readSession(store).state == SessionState.EXPIRED -> AttendanceOutcome(AttendanceResult.FAILED, reason = GradeReasons.SESSION_EXPIRED)
                else -> ask(AttendanceService(client, store, clock, turn, userId, activeCourseIds(readUser(store, userId, UserKeys.courses))))
            }
        } catch (_: Exception) {
            AttendanceOutcome(AttendanceResult.FAILED, reason = THREW)
        }
    }

    private companion object {
        const val THREW = "threw"
    }
}
