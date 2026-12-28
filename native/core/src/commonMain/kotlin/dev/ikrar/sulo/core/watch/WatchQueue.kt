package dev.ikrar.sulo.core.watch

import dev.ikrar.sulo.core.account.isAccountPending
import dev.ikrar.sulo.core.model.SyncOutcome
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.radar.RadarPlan
import dev.ikrar.sulo.core.reminders.newsKey
import dev.ikrar.sulo.core.request.GateOutcome
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.request.NativeLimits
import dev.ikrar.sulo.core.request.NOT_RUN
import dev.ikrar.sulo.core.request.OutcomeKind
import dev.ikrar.sulo.core.request.interpretBatch
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.storage.writeUserIfCurrent
import dev.ikrar.sulo.core.sync.BatchPlan
import dev.ikrar.sulo.core.sync.SyncAnswers
import dev.ikrar.sulo.core.time.Clock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** More answers than this waiting for the app: keep the newest, and sync in full when it opens. */
public const val WATCH_QUEUE_MAX: Int = 20

/** "Masuk lagi" from the background at most this often. */
public const val EXPIRED_NOTICE_GAP_SEC: Int = 24 * 3600

/** The answers of one background check, kept encrypted by the app until it is opened. They hold the student's data. */
@Serializable
public class WatchAnswer(public val ranAt: Long, public val plannedAt: Long, public val radarIds: List<Long>, public val body: String)

/** Null when the check brought nothing to keep. */
public fun watchAnswer(ranAt: Long, plannedAt: Long, radarIds: List<Long>, outcome: GateOutcome): WatchAnswer? {
    if (outcome.kind != OutcomeKind.OK || outcome.results.isEmpty()) return null
    // As Moodle sent it: what it never ran was not in its answer.
    val sent = outcome.results.filter { it.errorcode != NOT_RUN }.map { result ->
        val content = result.errorcode?.let { "exception" to JsonObject(mapOf("errorcode" to JsonPrimitive(it))) } ?: ("data" to (result.data ?: return null))
        JsonObject(mapOf("error" to JsonPrimitive(!result.isOk), content))
    }
    return WatchAnswer(ranAt, plannedAt, radarIds, JsonArray(sent).toString())
}

public data class WatchApplied(val ranAt: Long, /** Null when the answer could not be read: sync in full. */ val outcome: SyncOutcome?)

/**
 * Stores the answers the way a sync would, oldest first, when the app opens. Sends nothing: no second batch, no
 * attendance, no grades; the budget was counted when they were asked for. While another account waits, none is read.
 */
public suspend fun applyWatchAnswers(store: KeyValueStore, clock: Clock, turn: StoreTurn, random: () -> Double, answers: List<WatchAnswer>): List<WatchApplied> {
    val writer = SyncAnswers(store, clock, random, NativeLimits.BACKOFF_STEPS_MIN)
    val done = mutableListOf<WatchApplied>()
    if (isAccountPending(store)) return done
    for (answer in answers.sortedBy { it.ranAt }) {
        val userId = currentUser(store) ?: break
        val plan = BatchPlan(answer.ranAt, withCourseList = false, RadarPlan(userId, answer.radarIds, withNotifications = true, Limits.NOTIFICATIONS_LIMIT))
        val reply = HttpReply(HttpReplyKind.ANSWER, 200, mapOf("content-type" to "application/json"), answer.body)
        val read = interpretBatch(reply, plan.calls)
        done += WatchApplied(answer.ranAt, if (read.kind == OutcomeKind.OK) turn.run { applyOne(writer, userId, plan, read, answer.ranAt) } else null)
    }
    return done
}

private suspend fun applyOne(writer: SyncAnswers, userId: Long, plan: BatchPlan, read: GateOutcome, ranAt: Long): SyncOutcome {
    val applied = writer.apply(userId, plan, read.results, ranAt)
    if (applied.stopped == null) writer.writeTimes(applied, ranAt)
    return applied.outcome(ranAt)
}

/**
 * On a phone only the worker announces news. After its answers, and after every sync the user started, all entries
 * count as told, so the reminder cycle never announces them. Gives how many were new.
 */
public suspend fun markChangesHandled(store: KeyValueStore, turn: StoreTurn, now: Long): Int = turn.run {
    val userId = currentUser(store) ?: return@run 0
    val notified = readUser(store, userId, UserKeys.notified)
    val fresh = readUser(store, userId, UserKeys.changes).filter { it.notify }.map(::newsKey).filter { it !in notified }
    if (fresh.isNotEmpty()) writeUserIfCurrent(store, userId, UserKeys.notified, notified + fresh.associateWith { now })
    fresh.size
}
