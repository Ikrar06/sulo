package dev.ikrar.sulo.core.radar

import dev.ikrar.sulo.core.model.Change
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.model.CourseAccess
import dev.ikrar.sulo.core.model.CourseSnapshot
import dev.ikrar.sulo.core.model.RadarNews
import dev.ikrar.sulo.core.model.RadarRun
import dev.ikrar.sulo.core.model.Task
import dev.ikrar.sulo.core.moodle.CourseItem
import dev.ikrar.sulo.core.moodle.CourseState
import dev.ikrar.sulo.core.moodle.Parsed
import dev.ikrar.sulo.core.moodle.PopupNotification
import dev.ikrar.sulo.core.moodle.parseCourseState
import dev.ikrar.sulo.core.moodle.parseNotifications
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.request.CallResult
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.request.MoodleCalls
import dev.ikrar.sulo.core.request.NOT_RUN
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.storage.writeUser

/** This user may not open the course: not enrolled, hidden, no permission. Anything else is SIKOLA's own trouble. */
private val ACCESS_CODES = setOf(
    "requireloginerror", "require_login_exception", "nopermissions", "notenrolled", "coursehidden",
    "courseisnotvisible", "invalidcourseid", "invalidrecord", "errorcoursecontextnotvalid", "notavailable",
)

/** Keeps a course structure that was read outside a sync, so the next pass compares with it. */
internal suspend fun storeCourseState(store: KeyValueStore, userId: Long, courseId: Long, items: List<CourseItem>, now: Long) {
    val snapshots = readUser(store, userId, UserKeys.snapshots)
    val key = courseId.toString()
    val diff = diffCourse(snapshots[key], items, userId, courseId, now)
    writeUser(store, userId, UserKeys.snapshots, snapshots + (key to diff.next))
    logChanges(store, userId, diff.changes, now)
    val radar = readUser(store, userId, UserKeys.radar)
    writeUser(store, userId, UserKeys.radar, radar.copy(stateCheckedAt = radar.stateCheckedAt + (key to now)))
}

internal suspend fun logChanges(store: KeyValueStore, userId: Long, changes: List<Change>, now: Long) {
    if (changes.isEmpty()) return
    writeUser(store, userId, UserKeys.changes, appendChanges(readUser(store, userId, UserKeys.changes), changes, now))
}

/** For the account in use, from wherever the news came. Call it inside the store's turn. How many there were. */
internal suspend fun logNews(store: KeyValueStore, changes: List<Change>, now: Long): Int {
    val userId = currentUser(store) ?: return 0
    logChanges(store, userId, changes, now)
    return changes.size
}

/** A source that is disconnected takes its news along. Call it inside the store's turn. */
internal suspend fun dropNews(store: KeyValueStore, kinds: Set<ChangeKind>) {
    val userId = currentUser(store) ?: return
    val log = readUser(store, userId, UserKeys.changes)
    val left = log.filter { it.change.kind !in kinds }
    if (left.size != log.size) writeUser(store, userId, UserKeys.changes, left)
}

internal class RadarOutcome(
    /** Functions whose answers had another shape. */
    val broken: List<String>,
    /** No course could be read although the session was fine. */
    val isSikolaInTrouble: Boolean,
)

/** The answers to a [RadarPlan], and the tasks before and after this sync's calendar ([nextTasks] is null when it failed). */
internal class RadarAnswers(
    val plan: RadarPlan,
    val results: List<CallResult>,
    val origin: String,
    val previousTasks: List<Task>,
    val nextTasks: List<Task>?,
    /** The function that gave the structures, and how its answer is read. */
    val function: String = MoodleCalls.COURSE_STATE,
    val readCourse: (CallResult) -> Parsed<CourseState> = ::parseCourseState,
    /** Null drops the change before it is logged. */
    val refine: (Change) -> Change? = { it },
)

/** Turns a batch's answers into news, snapshots and the radar's own notes. */
internal suspend fun applyRadar(store: KeyValueStore, answers: RadarAnswers, now: Long): RadarOutcome {
    val userId = answers.plan.userId
    val radar = readUser(store, userId, UserKeys.radar)
    val taskChanges = answers.nextTasks?.let { diffTasks(answers.previousTasks, it, isBaseline = !radar.calendarBaseline) }.orEmpty()

    val news = if (answers.plan.withNotifications) readNews(answers, radar.notificationsLastId) else NewsPass(RadarNews.SKIPPED)
    val courses = CoursePass(readUser(store, userId, UserKeys.snapshots), radar.courseAccess.orEmpty(), radar.stateCheckedAt, answers.readCourse)
    val first = if (answers.plan.withNotifications) 1 else 0
    answers.plan.courseIds.forEachIndexed { index, id -> courses.read(userId, id, answers.results.getOrNull(first + index), now) }

    logChanges(store, userId, (taskChanges + news.changes + courses.changes).mapNotNull(answers.refine), now)
    if (courses.accessFailures > 0 || courses.otherFailures > 0) {
        val stats = readUser(store, userId, UserKeys.stats)
        val next = stats.copy(
            courseAccessFailures = (stats.courseAccessFailures ?: 0) + courses.accessFailures,
            courseOtherFailures = (stats.courseOtherFailures ?: 0) + courses.otherFailures,
        )
        writeUser(store, userId, UserKeys.stats, next)
    }
    writeUser(store, userId, UserKeys.snapshots, courses.snapshots)
    val next = radar.copy(
        stateCheckedAt = courses.checkedAt,
        notificationsLastId = news.lastId ?: radar.notificationsLastId,
        calendarBaseline = radar.calendarBaseline || answers.nextTasks != null,
        courseAccess = courses.access,
        notificationsFetchedAt = if (news.status == RadarNews.OK) now else radar.notificationsFetchedAt,
        notificationsWide = if (news.status == RadarNews.OK) news.isWide.takeIf { it } else radar.notificationsWide,
        lastRun = RadarRun(now, answers.plan.courseIds.size, courses.stored, courses.errors, news.status),
    )
    writeUser(store, userId, UserKeys.radar, next)
    val broken = listOfNotNull(MoodleCalls.NOTIFICATIONS.takeIf { news.status == RadarNews.BROKEN }, answers.function.takeIf { courses.isBroken })
    return RadarOutcome(broken, answers.plan.courseIds.let { it.isNotEmpty() && courses.otherFailures == it.size })
}

private class NewsPass(val status: RadarNews, val changes: List<Change> = emptyList(), val lastId: Long? = null, val isWide: Boolean = false)

private fun readNews(answers: RadarAnswers, lastId: Long?): NewsPass {
    val parsed = answers.results.firstOrNull()?.let(::parseNotifications) ?: return NewsPass(RadarNews.ERROR)
    val found = parsed.data ?: return NewsPass(if (parsed.errorcode == null) RadarNews.BROKEN else RadarNews.ERROR)
    val scan = scanNotifications(found, lastId, answers.origin)
    return NewsPass(RadarNews.OK, scan.changes, scan.lastId, mayHideMore(found, answers.plan.notificationsLimit, lastId))
}

/** A small page that is all new may hide more: the next one is asked for whole. */
private fun mayHideMore(found: List<PopupNotification>, limit: Int, lastId: Long?): Boolean =
    lastId != null && limit < Limits.NOTIFICATIONS_LIMIT && found.size >= limit && found.all { it.id > lastId }

/** Goes through the course structures of one batch. */
private class CoursePass(
    var snapshots: Map<String, CourseSnapshot>,
    var access: Map<String, CourseAccess>,
    var checkedAt: Map<String, Long>,
    private val readCourse: (CallResult) -> Parsed<CourseState>,
) {
    val changes = mutableListOf<Change>()
    val errors = mutableMapOf<String, Int>()
    var stored = 0
    var accessFailures = 0
    var otherFailures = 0
    var isBroken = false

    fun read(userId: Long, courseId: Long, result: CallResult?, now: Long) {
        // Moodle stopped the batch before this course: it was not looked at, and comes first next time.
        if (result?.errorcode == NOT_RUN) return count(NOT_RUN)
        val key = courseId.toString()
        checkedAt = checkedAt + (key to now)
        val state = readCourse(result ?: return count("missing"))
        val items = state.data?.items
        if (items != null) {
            val diff = diffCourse(snapshots[key], items, userId, courseId, now)
            snapshots = snapshots + (key to diff.next)
            changes += diff.changes
            access = access - key
            stored += 1
        } else if (state.errorcode == null) {
            count("parser_broken")
            isBroken = true
        } else {
            count(state.errorcode)
            refused(key, state.errorcode, now)
        }
    }

    private fun refused(key: String, code: String, now: Long) {
        if (code !in ACCESS_CODES) {
            otherFailures += 1
            return
        }
        val failures = (access[key]?.failures ?: 0) + 1
        access = access + (key to CourseAccess(failures, now, code, flagged = failures >= ACCESS_FLAG_AFTER))
        accessFailures += 1
    }

    private fun count(code: String) {
        errors[code] = (errors[code] ?: 0) + 1
    }
}
