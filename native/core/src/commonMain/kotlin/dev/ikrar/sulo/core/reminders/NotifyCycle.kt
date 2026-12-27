package dev.ikrar.sulo.core.reminders

import dev.ikrar.sulo.core.account.isAccountPending
import dev.ikrar.sulo.core.courses.activeCourseIds
import dev.ikrar.sulo.core.model.SessionState
import dev.ikrar.sulo.core.model.Task
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.prefs.readPrefs
import dev.ikrar.sulo.core.request.readSession
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.storage.writeUserIfCurrent
import dev.ikrar.sulo.core.tasks.applyPersonalDue
import dev.ikrar.sulo.core.tasks.withOwnTasks
import kotlin.coroutines.cancellation.CancellationException

private const val KEEP_SENT_SEC = 30 * 86_400L

/** Among the sent keys: when the last cycle ran, and how far the notifications it scheduled reach. */
private const val CYCLE_KEY = "meta:cycle"
private const val COVERED_KEY = "meta:covered"

/** With nothing else to store, the cycle's time is written this often at most. */
private const val CYCLE_WRITE_SEC = 60

/** Shows a notification in the app's words, or throws. */
public fun interface Notifier {
    public suspend fun show(id: String, notice: Notice)
}

public class CycleRequest(
    public val now: Long,
    public val timeZone: String,
    public val dates: CampusDates,
    /** Other sources whose session ended. */
    public val relogin: List<Source> = emptyList(),
    /** The first cycle of a new plan: what the last plan already gave to the system was shown. */
    public val isNewPlan: Boolean = true,
)

public data class CycleResult(/** When to run again; null when nothing waits. */ val nextAt: Long?, val shown: List<NoticeKind>)

private class Planned(val userId: Long, val plan: Plan)

/**
 * Plans from what is stored, notes the keys, then shows. In that order: a reminder lost because the phone died in
 * between is made up for by the next one, a reminder shown twice is not. Sends nothing to SIKOLA.
 */
public suspend fun runNotifyCycle(store: KeyValueStore, turn: StoreTurn, request: CycleRequest, notifier: Notifier): CycleResult {
    val planned = turn.run { planAndNote(store, request) } ?: return CycleResult(null, emptyList())
    val shown = mutableListOf<Notice>()
    var isSameUser = true
    for (notice in planned.plan.send) {
        isSameUser = currentUser(store) == planned.userId
        if (!isSameUser) break
        try {
            notifier.show(notificationId(notice), notice)
            shown += notice
        } catch (stopped: CancellationException) {
            throw stopped
        } catch (_: Exception) {
            turn.run { countFailure(store, planned.userId, request.now) }
        }
    }
    turn.run { recordShown(store, shown.map { shownEntry(it, request.now) }) }
    return CycleResult(planned.plan.nextAt.takeIf { isSameUser }, shown.map { it.kind })
}

/** After the notifications of a whole plan were really given to the system: they reach until [coveredUntil]. */
public suspend fun notePlanScheduled(store: KeyValueStore, turn: StoreTurn, now: Long, coveredUntil: Long): Unit = turn.run {
    val userId = currentUser(store) ?: return@run
    val sent = readUser(store, userId, UserKeys.notified)
    writeUserIfCurrent(store, userId, UserKeys.notified, sent + mapOf(CYCLE_KEY to now, COVERED_KEY to coveredUntil))
}

private suspend fun planAndNote(store: KeyValueStore, request: CycleRequest): Planned? {
    val userId = currentUser(store)
    if (userId == null || isAccountPending(store)) return null
    val input = inputOf(store, userId, request)
    val plan = planReminders(input)
    val last = input.sent[CYCLE_KEY]
    if (plan.done.isEmpty() && plan.send.isEmpty() && last != null && request.now - last < CYCLE_WRITE_SEC) return Planned(userId, plan)
    val noted = input.sent + plan.done.associateWith { request.now } + (CYCLE_KEY to request.now)
    val isKept = writeUserIfCurrent(store, userId, UserKeys.notified, pruneSent(noted, request.now, input.tasks, liveKeys(input)))
    return if (isKept) Planned(userId, plan) else null
}

private suspend fun inputOf(store: KeyValueStore, userId: Long, request: CycleRequest): PlanInput {
    val states = readUser(store, userId, UserKeys.taskState)
    val sent = readUser(store, userId, UserKeys.notified)
    val session = readSession(store)
    val cycle = LastCycle(sent[CYCLE_KEY], sent[COVERED_KEY].takeIf { request.isNewPlan })
    return PlanInput(
        now = request.now,
        timeZone = request.timeZone,
        tasks = applyPersonalDue(withOwnTasks(readUser(store, userId, UserKeys.tasks), readUser(store, userId, UserKeys.ownTasks)), states).tasks,
        taskState = states,
        activeCourseIds = activeCourseIds(readUser(store, userId, UserKeys.courses)),
        prefs = readPrefs(store),
        sent = sent,
        session = SessionView(session.state, session.expiredAt, readUser(store, userId, UserKeys.sync).lastSyncAt),
        news = readUser(store, userId, UserKeys.changes),
        dates = request.dates,
        lastCycle = cycle.takeIf { it.at != null || sent.isEmpty() },
        relogin = request.relogin,
    )
}

/** Keys of what is still there, whatever their age: without them the same thing would be told again. */
private fun liveKeys(input: PlanInput): Set<String> {
    val session = input.session.expiredAt?.takeIf { input.session.state == SessionState.EXPIRED }?.let(::sessionKey)
    return (input.news.map(::newsKey) + input.dates.nudges.map(::nudgeKey) + listOfNotNull(session)).toSet()
}

/** Without keys a month old, and without those of tasks that are gone. */
internal fun pruneSent(sent: Map<String, Long>, now: Long, tasks: List<Task>, live: Set<String>): Map<String, Long> {
    val ids = tasks.map { it.eventId }.toSet()
    fun taskOf(key: String): Long? = key.split(':').takeIf { it.size > 2 && it[0] == "t" }?.get(1)?.toLongOrNull()?.takeIf { it >= 0 }
    return sent.filter { (key, at) -> key in live || now - at <= KEEP_SENT_SEC && taskOf(key).let { it == null || it in ids } }
}

private suspend fun countFailure(store: KeyValueStore, userId: Long, now: Long) {
    val stats = readUser(store, userId, UserKeys.stats)
    writeUserIfCurrent(store, userId, UserKeys.stats, stats.copy(notifyFailures = stats.notifyFailures + 1, lastNotifyFailureAt = now))
}
