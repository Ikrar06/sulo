package dev.ikrar.sulo.core.presensi

import dev.ikrar.sulo.core.account.OwnPage
import dev.ikrar.sulo.core.account.PageStatus
import dev.ikrar.sulo.core.account.ownPage
import dev.ikrar.sulo.core.model.CourseSnapshot
import dev.ikrar.sulo.core.model.RequestSource
import dev.ikrar.sulo.core.moodle.parseCourseState
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.radar.logChanges
import dev.ikrar.sulo.core.radar.storeCourseState
import dev.ikrar.sulo.core.request.ATTENDANCE_PAGE
import dev.ikrar.sulo.core.request.MoodleCalls
import dev.ikrar.sulo.core.request.MoodleClient
import dev.ikrar.sulo.core.request.OutcomeKind
import dev.ikrar.sulo.core.request.RequestOptions
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.storage.writeUserIfCurrent
import dev.ikrar.sulo.core.time.Clock

internal const val ATTENDANCE_CACHE_SEC = 24 * 3600
private const val COOLDOWN_SEC = 120
private const val KNOWN_MAX = 10

/** Course structures that one tap may ask for, to find an attendance activity. */
internal const val MAX_PROBES = 3
internal const val ATTENDANCE_MODULE = "attendance"

public enum class AttendanceResult(internal val key: String) {
    OK("ok"),

    /** The kept copy is new enough; nothing was asked. */
    FRESH("fresh"),

    /** Asked too soon again; [AttendanceOutcome.retryAt] says when it may. */
    COOLDOWN("cooldown"),
    NO_ATTENDANCE("no_attendance"),
    NOT_FOLLOWED("not_monitored"),

    /** The page is no longer one Sulo knows. */
    UNKNOWN_SHAPE("unknown_shape"),
    FAILED("failed"),
    ACCOUNT_MISMATCH("account_mismatch"),
    USER_UNVERIFIED("user_unverified"),
}

public data class AttendanceOutcome(
    val status: AttendanceResult,
    val retryAt: Long? = null,
    /** FAILED: a refusal or a transport failure, in code. */
    val reason: String? = null,
    /** OK for one course: the page also says that the code just sent has been recorded. */
    val isConfirmed: Boolean = false,
    /** OK for one course: what the page lists. */
    val sessions: List<SessionRow>? = null,
)

internal suspend fun readAttendance(store: KeyValueStore, userId: Long): AttendanceData =
    readUser(store, userId, UserKeys.attendance).let { it.copy(knownCmids = it.knownCmids.orEmpty()) }

/** Each course's attendance activity in the stored structures; one the student can open goes before a hidden one. */
internal fun attendanceActivities(snapshots: Map<String, CourseSnapshot>): Map<Long, Long> =
    snapshots.values.sortedBy { it.courseId }.mapNotNull { snapshot ->
        val found = snapshot.items.values.filter { it.module == ATTENDANCE_MODULE }.sortedBy { it.cmId }
        (found.firstOrNull { it.uservisible } ?: found.firstOrNull())?.let { snapshot.courseId to it.cmId }
    }.toMap()

private fun remember(known: List<Long>?, newest: List<Long>): List<Long> = (newest + known.orEmpty()).distinct().take(KNOWN_MAX)

/** Reads attendance pages. Nothing here can record attendance: the gate only lets the student's own views through. */
internal class AttendanceService(
    private val client: MoodleClient,
    private val store: KeyValueStore,
    private val clock: Clock,
    private val turn: StoreTurn,
    private val userId: Long,
    private val followed: Set<Long>,
) {
    private class Found(val cmId: Long?, val via: String? = null, val probes: Int = 0) {
        fun note(now: Long, status: String, reason: String? = null) = AttendanceNote(now, status, reason, via, probes)
    }

    private suspend fun save(data: AttendanceData) = writeUserIfCurrent(store, userId, UserKeys.attendance, data)

    private suspend fun page(cmId: Long, view: String): OwnPage =
        ownPage(client, store, userId, "$ATTENDANCE_PAGE?id=$cmId&$view", RequestSource.ATTENDANCE, clock.nowSeconds())

    /** [isForced] is the user's own refresh, held back by nothing but the short wait. */
    private fun holdBack(cachedAt: Long?, askedAt: Long?, now: Long, isForced: Boolean): AttendanceOutcome? = when {
        !isForced && cachedAt != null && now - cachedAt in 0 until ATTENDANCE_CACHE_SEC -> AttendanceOutcome(AttendanceResult.FRESH)
        askedAt != null && now - askedAt in 0 until COOLDOWN_SEC -> AttendanceOutcome(AttendanceResult.COOLDOWN, retryAt = askedAt + COOLDOWN_SEC)
        else -> null
    }

    /**
     * Any attendance activity opens the recap of all courses. In this order: the stored structures, one seen before,
     * and only when [maxProbes] allows, the structures of followed courses that were never read, one request each.
     */
    private suspend fun findActivity(data: AttendanceData, maxProbes: Int): Found {
        val snapshots = readUser(store, userId, UserKeys.snapshots)
        val stored = attendanceActivities(snapshots)
        val best = stored.entries.firstOrNull { it.key in followed }?.value ?: stored.values.firstOrNull()
        if (best != null) return Found(best, "snapshot")
        data.knownCmids?.firstOrNull()?.let { return Found(it, "known") }

        val checkedAt = readUser(store, userId, UserKeys.radar).stateCheckedAt
        val candidates = followed.filter { it.toString() !in snapshots }.sortedWith(compareBy({ checkedAt[it.toString()] ?: 0L }, { it }))
        var probes = 0
        for (courseId in candidates.take(minOf(maxProbes, MAX_PROBES))) {
            probes += 1
            val answer = client.callBatch(listOf(MoodleCalls.courseState(courseId)), RequestOptions(RequestSource.ATTENDANCE))
            if (answer.kind != OutcomeKind.OK) break
            val items = parseCourseState(answer.results.first()).data?.items ?: continue
            turn.run { storeCourseState(store, userId, courseId, items, clock.nowSeconds()) }
            val activities = items.filter { it.module == ATTENDANCE_MODULE }
            (activities.firstOrNull { it.isOpenToUser } ?: activities.firstOrNull())?.let { return Found(it.id, "probe", probes) }
        }
        return Found(null, probes = probes)
    }

    /** Every followed course in one page. */
    suspend fun refreshRecap(isForced: Boolean, maxProbes: Int = MAX_PROBES): AttendanceOutcome {
        val now = clock.nowSeconds()
        val before = readAttendance(store, userId)
        holdBack(before.recap?.fetchedAt, before.lastRequestAt, now, isForced)?.let { return it }
        val found = findActivity(before, maxProbes)
        if (found.cmId == null) {
            val asked = if (found.probes > 0) now else before.lastRequestAt
            save(before.copy(lastRequestAt = asked, lastOutcome = found.note(now, AttendanceResult.NO_ATTENDANCE.key)))
            return AttendanceOutcome(AttendanceResult.NO_ATTENDANCE)
        }
        val data = before.copy(knownCmids = remember(before.knownCmids, listOf(found.cmId)), lastRequestAt = now)
        // Before the request, so a page that never answers counts too.
        save(data)
        val page = page(found.cmId, "mode=1")
        if (page.status != PageStatus.OK) {
            val outcome = failed(page)
            if (outcome.status != AttendanceResult.ACCOUNT_MISMATCH) save(data.copy(lastOutcome = found.note(now, outcome.status.key, outcome.reason)))
            return outcome
        }
        val all = parseRecap(page.html)
        if (all == null) {
            save(data.copy(unknownShapeAt = now, lastOutcome = found.note(now, AttendanceResult.UNKNOWN_SHAPE.key)))
            return AttendanceOutcome(AttendanceResult.UNKNOWN_SHAPE)
        }
        val rows = all.filter { it.courseId in followed }
        val next = data.copy(
            recap = Recap(now, rows),
            unknownShapeAt = null,
            knownCmids = remember(data.knownCmids, rows.map { it.cmid }),
            lastOutcome = found.note(now, AttendanceResult.OK.key, "${all.size} rows, ${rows.size} followed"),
        )
        // In one turn and to the known account: another one may sign in at any moment.
        turn.run { if (save(next)) logChanges(store, userId, noPoints(data.recap?.rows.orEmpty(), rows), now) }
        return AttendanceOutcome(AttendanceResult.OK)
    }

    /** One followed course's sessions, when its details are opened, or around a scan: then without the short wait. */
    suspend fun refreshCourse(courseId: Long, isForced: Boolean, isForScan: Boolean = false): AttendanceOutcome {
        if (courseId !in followed) return AttendanceOutcome(AttendanceResult.NOT_FOLLOWED)
        val now = clock.nowSeconds()
        val before = readAttendance(store, userId)
        val cmId = before.recap?.rows?.firstOrNull { it.courseId == courseId }?.cmid
            ?: attendanceActivities(readUser(store, userId, UserKeys.snapshots))[courseId]
            ?: return AttendanceOutcome(AttendanceResult.NO_ATTENDANCE)
        val key = cmId.toString()
        if (!isForScan) holdBack(before.details[key]?.fetchedAt, before.detailRequestAt?.get(key), now, isForced)?.let { return it }
        val data = before.copy(detailRequestAt = before.detailRequestAt.orEmpty() + (key to now))
        save(data)
        val page = page(cmId, "view=5")
        if (page.status == PageStatus.USER_UNVERIFIED) {
            save(data.copy(lastOutcome = AttendanceNote(now, AttendanceResult.USER_UNVERIFIED.key, "detail")))
        }
        if (page.status != PageStatus.OK) return failed(page)
        val sessions = parseSessions(page.html, clock.timeZone())
        if (sessions == null) {
            save(data.copy(unknownShapeAt = now))
            return AttendanceOutcome(AttendanceResult.UNKNOWN_SHAPE)
        }
        save(data.copy(unknownShapeAt = null, details = data.details + (key to CourseSessions(now, sessions))))
        return AttendanceOutcome(AttendanceResult.OK, isConfirmed = saysRecorded(page.html), sessions = sessions)
    }

    private fun failed(page: OwnPage): AttendanceOutcome = when (page.status) {
        PageStatus.ACCOUNT_MISMATCH -> AttendanceOutcome(AttendanceResult.ACCOUNT_MISMATCH)
        PageStatus.USER_UNVERIFIED -> AttendanceOutcome(AttendanceResult.USER_UNVERIFIED)
        else -> AttendanceOutcome(AttendanceResult.FAILED, reason = page.reason)
    }
}
