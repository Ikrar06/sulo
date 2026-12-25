package dev.ikrar.sulo.core.sync

import dev.ikrar.sulo.core.account.ACCOUNT_PENDING_KEY
import dev.ikrar.sulo.core.account.AccountPending
import dev.ikrar.sulo.core.account.markPending
import dev.ikrar.sulo.core.account.mayCheckWhilePending
import dev.ikrar.sulo.core.account.readPending
import dev.ikrar.sulo.core.courses.activeCourseIds
import dev.ikrar.sulo.core.model.SessionState
import dev.ikrar.sulo.core.model.SkipReason
import dev.ikrar.sulo.core.model.SyncOutcome
import dev.ikrar.sulo.core.model.SyncResult
import dev.ikrar.sulo.core.model.SyncStatus
import dev.ikrar.sulo.core.model.SyncTrigger
import dev.ikrar.sulo.core.moodle.parseSession
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.presensi.ATTENDANCE_CACHE_SEC
import dev.ikrar.sulo.core.presensi.AttendanceResult
import dev.ikrar.sulo.core.presensi.AttendanceService
import dev.ikrar.sulo.core.presensi.readAttendance
import dev.ikrar.sulo.core.radar.RadarAnswers
import dev.ikrar.sulo.core.radar.RadarMode
import dev.ikrar.sulo.core.radar.RadarPlan
import dev.ikrar.sulo.core.radar.planRadar
import dev.ikrar.sulo.core.request.GateOutcome
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.request.MoodleCalls
import dev.ikrar.sulo.core.request.MoodleClient
import dev.ikrar.sulo.core.request.OutcomeKind
import dev.ikrar.sulo.core.request.RequestOptions
import dev.ikrar.sulo.core.request.callBatchOnceMore
import dev.ikrar.sulo.core.request.readBudget
import dev.ikrar.sulo.core.request.remainingQuota
import dev.ikrar.sulo.core.request.writeSession
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.storage.writeUser
import dev.ikrar.sulo.core.tasks.GradeService
import dev.ikrar.sulo.core.time.Clock

public const val SYNC_STATUS_KEY: String = "global:syncStatus"

public suspend fun readSyncStatus(store: KeyValueStore): SyncStatus =
    store.readJson<SyncStatus>(SYNC_STATUS_KEY) ?: SyncStatus(lastAttemptAt = null, lastOutcome = null)

/** The steps of "Menyiapkan Sulo", as they really finish. */
public enum class SyncStage { TASKS, COURSES, ATTENDANCE }

/** Only a view of the sync. A stage that did not run is not told. */
public fun interface SyncListener {
    public fun onStage(stage: SyncStage, isOk: Boolean)
}

/** What a sync works with. [alone] keeps the pages read after it apart from the user's own taps for them. */
internal class SyncTools(
    val client: MoodleClient,
    val store: KeyValueStore,
    val clock: Clock,
    val turn: StoreTurn,
    val grades: GradeService,
    val random: () -> Double,
    val alone: suspend (suspend () -> Unit) -> Unit = { it() },
)

/** One sync: one batch to SIKOLA, and what follows from it. */
internal class SyncRun(private val tools: SyncTools, private val request: SyncRequest, private val listener: SyncListener?) {
    private val store = tools.store
    private val clock = tools.clock
    private val now = clock.nowSeconds()
    private val answers = SyncAnswers(store, clock, tools.random)

    private fun told(stage: SyncStage, isOk: Boolean) {
        try {
            listener?.onStage(stage, isOk)
        } catch (_: Exception) {
            // A screen that fails to draw never ends a sync.
        }
    }

    suspend fun run(): SyncOutcome {
        val pending = readPending(store)
        val known = currentUser(store)
        if (pending != null && known != null) return written { checkAccount(known, pending) }
        if (request.trigger == SyncTrigger.SESSKEY) return skipped(SkipReason.NOT_NEEDED)
        skipReason(request, store, clock)?.let { return skipped(it) }
        return written { sync(known) }
    }

    private fun skipped(reason: SkipReason) = SyncOutcome(SyncResult.SKIPPED, reason = reason)

    private suspend fun written(work: suspend () -> SyncOutcome): SyncOutcome {
        val outcome = try {
            work()
        } catch (_: Exception) {
            brokenAt("sync")
        }
        store.writeJson(SYNC_STATUS_KEY, SyncStatus(now, outcome))
        return outcome
    }

    /** Another account waits for the user's answer: only who is signed in is asked, and no one's data is touched. */
    private suspend fun checkAccount(known: Long, pending: AccountPending): SyncOutcome {
        if (!mayCheckWhilePending(pending, request.trigger, now)) return skipped(SkipReason.ACCOUNT_MISMATCH)
        val answer = tools.client.callBatch(listOf(MoodleCalls.sessionTimeRemaining()), RequestOptions(request.trigger.source))
        if (answer.kind != OutcomeKind.OK) return transportOutcome(answer)
        val session = parseSession(answer.results.first())
        val seen = session.data?.userId ?: return sessionFailure(session)
        if (seen == known) {
            store.remove(listOf(ACCOUNT_PENDING_KEY))
            writeSession(store, clock, SessionState.OK, known)
            return SyncOutcome(SyncResult.ACCOUNT_RESTORED)
        }
        if (seen == pending.userId) store.writeJson(ACCOUNT_PENDING_KEY, pending.copy(lastCheckAt = now)) else markPending(store, seen, now)
        return SyncOutcome(SyncResult.ACCOUNT_MISMATCH, userId = seen)
    }

    private suspend fun sync(known: Long?): SyncOutcome {
        val budget = readBudget(store, clock)
        val mode = syncMode(request.trigger, budget.used)
        val isLight = isLight(request.trigger)
        val listAt = known?.let { readUser(store, it, UserKeys.sync).lastCourseListAt }
        val isListDue = listAt == null || request.wantsCourseList || now - listAt >= Limits.COURSE_LIST_MIN_GAP_H * 3600
        val radar = known?.let { radarPlan(it, mode, isLight) }
        val plan = planBatch(now, isListDue && mode != RadarMode.SAVER, listAt == null, radar, remainingQuota(budget))

        val options = RequestOptions(request.trigger.source, plan.withCourseList, keepSession = isLight)
        val answer = tools.client.callBatchOnceMore(plan.calls, options)
        if (answer.kind != OutcomeKind.OK) {
            told(SyncStage.TASKS, isOk = false)
            return transportOutcome(answer)
        }
        val applied = tools.turn.run { answers.apply(known, plan, answer.results, now) }
        applied.stopped?.let { return it }
        told(SyncStage.TASKS, isOk = applied.nextTasks != null)
        told(SyncStage.COURSES, isOk = !applied.isCourseListBroken)

        val isFirst = known != applied.userId
        val mayReadPages = !isFirst && !isRadarMissing(applied, plan) || firstRadar(applied, mode)
        tools.turn.run { writeSyncTimes(applied) }
        if (!isLight && mode != RadarMode.SAVER && mayReadPages) tools.alone { readPages(applied, isFirst) }
        if (applied.broken.isNotEmpty()) return brokenAt(applied.broken.joinToString(", "))
        return SyncOutcome(SyncResult.OK, now, applied.tasks.count { it.missingSince == null }, applied.courseListFetched)
    }

    private suspend fun writeSyncTimes(applied: Applied) {
        val before = readUser(store, applied.userId, UserKeys.sync)
        val next = before.copy(
            lastSyncAt = if (applied.broken.isEmpty()) now else before.lastSyncAt,
            lastCourseListAt = if (applied.courseListFetched) now else before.lastCourseListAt,
        )
        writeUser(store, applied.userId, UserKeys.sync, next)
    }

    private suspend fun radarPlan(userId: Long, mode: RadarMode, isLight: Boolean): RadarPlan {
        val active = activeCourseIds(readUser(store, userId, UserKeys.courses))
        return planRadar(userId, active, readUser(store, userId, UserKeys.radar), readUser(store, userId, UserKeys.tasks), mode, isLight, now)
    }

    /** No course was ever looked at, and this batch could not have done it either. */
    private suspend fun isRadarMissing(applied: Applied, plan: BatchPlan): Boolean =
        plan.radar?.courseIds.orEmpty().isEmpty() && activeCourseIds(applied.courses).isNotEmpty() &&
            readUser(store, applied.userId, UserKeys.radar).stateCheckedAt.isEmpty()

    /**
     * An account's first batch cannot ask about courses it does not know yet, so they follow at once in a second one.
     * False when that one answered for another account or for none: then no page may be read after it either.
     */
    private suspend fun firstRadar(applied: Applied, mode: RadarMode): Boolean {
        val userId = applied.userId
        val tasks = readUser(store, userId, UserKeys.tasks)
        val radar = readUser(store, userId, UserKeys.radar)
        val inTurns = if (mode == RadarMode.FULL) RadarMode.NORMAL else mode
        val wished = planRadar(userId, activeCourseIds(applied.courses), radar, tasks, inTurns, alwaysNews = false, now)
        val plan = planBatch(now, isCourseListDue = false, isCourseListMissing = false, wished, remainingQuota(readBudget(store, clock))).radar ?: return true
        if (plan.calls.isEmpty()) return noted(userId, planned = 0, if (mode == RadarMode.SAVER) "saver" else "nothing_to_check")

        val answer = tools.client.callBatchOnceMore(listOf(MoodleCalls.sessionTimeRemaining()) + plan.calls, RequestOptions(request.trigger.source))
        if (answer.kind != OutcomeKind.OK) return noted(userId, plan.courseIds.size, "first_sync:${answer.kind.key}")
        val seen = parseSession(answer.results.first()).data?.userId ?: return false
        if (seen != userId) {
            markPending(store, seen, now)
            return false
        }
        val found = RadarAnswers(plan, answer.results.drop(1), Limits.SIKOLA_ORIGIN, applied.previousTasks, applied.nextTasks)
        tools.turn.run { answers.applyFirstRadar(found, now) }
        return true
    }

    private suspend fun noted(userId: Long, planned: Int, failure: String): Boolean {
        tools.turn.run { answers.noteRadar(userId, now, planned, failure) }
        return true
    }

    /** The attendance recap once a day, and the grade reports that are due. Neither can fail the sync. */
    private suspend fun readPages(applied: Applied, isFirst: Boolean) {
        val isOk = try {
            recap(applied, isFirst)
        } catch (_: Exception) {
            false
        }
        told(SyncStage.ATTENDANCE, isOk)
        try {
            tools.grades.sweep(GradeService.SYNC_FRESH_SEC)
        } catch (_: Exception) {
            // Read again by a later sync.
        }
    }

    private suspend fun recap(applied: Applied, isFirst: Boolean): Boolean {
        val last = readAttendance(store, applied.userId).recap?.fetchedAt
        if (last != null && now - last < ATTENDANCE_CACHE_SEC) return true
        val service = AttendanceService(tools.client, store, clock, tools.turn, applied.userId, activeCourseIds(applied.courses))
        // Looking for the activity may cost one request in a first sync; later the radar finds it.
        val outcome = service.refreshRecap(isForced = false, maxProbes = if (isFirst) 1 else 0)
        return outcome.status == AttendanceResult.OK || outcome.status == AttendanceResult.FRESH || outcome.status == AttendanceResult.NO_ATTENDANCE
    }
}

internal fun transportOutcome(answer: GateOutcome): SyncOutcome = when (answer.kind) {
    OutcomeKind.REFUSED -> SyncOutcome(SyncResult.SKIPPED, reason = answer.refusal?.let { SkipReason.valueOf(it.name) })
    OutcomeKind.LOGIN_REQUIRED -> SyncOutcome(SyncResult.SESSION_EXPIRED)
    OutcomeKind.INVALID_SESSKEY -> SyncOutcome(SyncResult.INVALID_SESSKEY)
    // Only when nothing reached the network. A slow SIKOLA is not the user's connection.
    OutcomeKind.NETWORK_ERROR -> SyncOutcome(SyncResult.OFFLINE)
    OutcomeKind.TIMEOUT, OutcomeKind.HTTP_ERROR, OutcomeKind.SESSION_UNCONFIRMED -> SyncOutcome(SyncResult.SERVER_ERROR)
    else -> brokenAt("transport")
}
