package dev.ikrar.sulo.core.request

import dev.ikrar.sulo.core.model.ClientRefusal
import dev.ikrar.sulo.core.model.RequestSource
import dev.ikrar.sulo.core.model.SessionState
import dev.ikrar.sulo.core.net.Domain
import dev.ikrar.sulo.core.net.Outgoing
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.net.SerialQueue
import dev.ikrar.sulo.core.net.SessionAgeLogger
import dev.ikrar.sulo.core.net.TechLogEntry
import dev.ikrar.sulo.core.net.encodeComponent
import dev.ikrar.sulo.core.net.isServerFailure
import dev.ikrar.sulo.core.net.recordTech
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.remote.readRemoteConfig
import dev.ikrar.sulo.core.time.Clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Reading from SIKOLA. Sync and background work get this and nothing more, so they cannot write. */
public interface MoodleClient {
    public suspend fun callBatch(calls: List<MoodleCall>, options: RequestOptions = RequestOptions()): GateOutcome

    /** One page from the list in AllowedPages.kt, e.g. "/my/". */
    public suspend fun fetchPage(pathAndQuery: String, options: RequestOptions = RequestOptions()): GateOutcome
}

public data class RequestOptions(
    val source: RequestSource = RequestSource.MANUAL,
    /** The batch also carries the daily course list. */
    val withCourseList: Boolean = false,
    /** Counts as activity for SIKOLA, so the session lasts longer. Only for what the user asked or switched on. */
    val keepSession: Boolean = false,
)

/** What the app provides besides the store, the clock and the network. */
public interface GateHost {
    /** The current session's key, or null when there is none. Never logged and never stored by the core. */
    public suspend fun sesskey(): String?

    /** True below a required update: then nothing leaves for SIKOLA. */
    public suspend fun updateRequired(): Boolean

    /** A few seconds, before SIKOLA is asked a second time whether the session is really over. */
    public suspend fun waitBeforeConfirming()

    /** The session is over for sure; the app puts its stored session away. */
    public suspend fun onSessionEnded(why: String)
}

public class GateSettings(
    public val dailyBudget: Int = Limits.DAILY_BUDGET,
    public val dailyCallBudget: Int = Limits.DAILY_CALL_BUDGET,
    /** The phone never ends a session on one answer. False only to compare with the extension. */
    public val confirmsLogin: Boolean = true,
    public val noSessionUpdate: Boolean = Limits.SEND_NOSESSIONUPDATE,
    public val loopGuardPosts: Int = Limits.LOOP_GUARD_POSTS,
    /** From here on the app says that it checks less often today; null when it never does. */
    public val saverPosts: Int? = Limits.SOFT_DAILY_POSTS,
    /** Kept from checks that nobody asked for. */
    public val tapReserve: Quota = Quota(0, 0),
    /** For trouble that only shows inside an answer; the same list as the scheduler's. */
    public val backoffMinutes: List<Int> = STEPS_OF_1_2_0,
    /** What a wait made only of lost connections does not hold; the same list as the scheduler's. */
    internal val tapsPastALostLine: Set<String> = TAPS_PAST_A_LOST_LINE,
)

/**
 * The one door to SIKOLA. Every request passes the same checks in the same order: what is asked, a required update,
 * the remote switch, the session, the backoff, the sesskey, and last the budget, which is taken just before sending.
 * One request at a time, whoever asks, and once started it is finished even if nobody waits (SerialQueue).
 */
public class SikolaGate(
    private val scheduler: Scheduler,
    internal val store: KeyValueStore,
    internal val clock: Clock,
    internal val host: GateHost,
    internal val settings: GateSettings = GateSettings(),
    internal val sessionAge: SessionAgeLogger? = null,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : MoodleClient {
    private val queue = SerialQueue(dispatcher)

    override suspend fun callBatch(calls: List<MoodleCall>, options: RequestOptions): GateOutcome =
        logged(calls.joinToString("+") { it.methodname }) { batch(calls, options) }

    override suspend fun fetchPage(pathAndQuery: String, options: RequestOptions): GateOutcome =
        logged("page") { page(pathAndQuery, options) }

    /** [tellsSession]: the outcome says something about the web session. An answer to the token does not. */
    internal suspend fun logged(name: String, tellsSession: Boolean = true, task: suspend () -> GateOutcome): GateOutcome = queue.run {
        val outcome = task()
        writeDown(name, outcome)
        if (tellsSession) tellSession(outcome)
        outcome
    }

    internal suspend fun tellSession(outcome: GateOutcome): Unit = quietly {
        when (outcome.kind) {
            OutcomeKind.OK, OutcomeKind.PAGE, OutcomeKind.JSON -> sessionAge?.success(clock.nowSeconds())
            OutcomeKind.LOGIN_REQUIRED -> sessionAge?.expired(clock.nowSeconds())
            else -> Unit
        }
    }

    internal suspend fun writeDown(name: String, outcome: GateOutcome): Unit =
        quietly { recordTech(store, TechLogEntry(clock.nowSeconds(), name, outcome.logLine)) }

    internal suspend fun batch(calls: List<MoodleCall>, options: RequestOptions): GateOutcome {
        if (calls.isEmpty() || !calls.all { MoodleCalls.isAllowed(it.methodname) }) return refused(ClientRefusal.NOT_ALLOWLISTED)
        closedReason(options.source)?.let { return refused(it) }
        val outcome = post(calls, options, freshConnection = false)
        return if (outcome.kind == OutcomeKind.LOGIN_REQUIRED) settleLogin(outcome, options) else outcome
    }

    internal suspend fun page(pathAndQuery: String, options: RequestOptions): GateOutcome {
        val url = allowedPageUrl(pathAndQuery) ?: return refused(ClientRefusal.NOT_ALLOWLISTED)
        closedReason(options.source)?.let { return refused(it) }
        val outcome = send(Outgoing(url, "GET", trigger = options.source.key), options, ::interpretPage)
        return if (outcome.kind == OutcomeKind.LOGIN_REQUIRED) settleLogin(outcome, options) else outcome
    }

    /** [needsSession]: false for what is signed with the token, which works on after the web session ended. */
    internal suspend fun closedReason(source: RequestSource, needsSession: Boolean = true): ClientRefusal? = when {
        host.updateRequired() -> ClientRefusal.UPDATE_REQUIRED
        !readRemoteConfig(store).enabled -> ClientRefusal.DISABLED_REMOTELY
        needsSession && readSession(store).state == SessionState.EXPIRED -> ClientRefusal.SESSION_EXPIRED
        isHeld(readBackoff(store), clock.nowSeconds(), source.key, settings.tapsPastALostLine) -> ClientRefusal.BACKING_OFF
        else -> null
    }

    private suspend fun post(calls: List<MoodleCall>, options: RequestOptions, freshConnection: Boolean): GateOutcome {
        val sesskey = host.sesskey()
        if (sesskey.isNullOrEmpty()) return refused(ClientRefusal.NO_SESSKEY)
        val outgoing = Outgoing(
            url = Limits.SIKOLA_ORIGIN + batchPath(sesskey, settings.noSessionUpdate && !options.keepSession),
            method = "POST",
            contentType = "application/json",
            body = batchBody(calls),
            freshConnection = freshConnection,
            trigger = options.source.key,
            calls = calls.size,
        )
        return send(outgoing, options) { interpretBatch(it, calls) }
    }

    internal suspend fun send(outgoing: Outgoing, options: RequestOptions, read: (HttpReply) -> GateOutcome): GateOutcome {
        val kept = if (options.source in BY_ITSELF) settings.tapReserve else Quota(0, 0)
        val wanted = Reservation(options.source, outgoing.calls, options.withCourseList, settings.dailyBudget - kept.posts, settings.dailyCallBudget - kept.calls, settings.loopGuardPosts)
        val result = scheduler.request(Domain.SIKOLA, outgoing.copy(reserve = { reserveRequest(store, clock, wanted) }))
        val reply = result.reply ?: return refused(result.refusal ?: ClientRefusal.NOT_ALLOWLISTED)
        return when {
            reply.kind == HttpReplyKind.NETWORK_ERROR -> GateOutcome(OutcomeKind.NETWORK_ERROR)
            reply.kind == HttpReplyKind.TIMEOUT -> GateOutcome(OutcomeKind.TIMEOUT)
            reply.kind == HttpReplyKind.FILE_UNREADABLE -> GateOutcome(OutcomeKind.FILE_UNREADABLE)
            reply.kind == HttpReplyKind.STOPPED -> GateOutcome(OutcomeKind.STOPPED)
            reply.kind == HttpReplyKind.FILE_NOT_KEPT -> GateOutcome(OutcomeKind.FILE_NOT_KEPT)
            isServerFailure(reply) -> httpError(reply.status)
            else -> read(reply)
        }
    }

    /**
     * SIKOLA asked to sign in. One such answer has been wrong on real phones, so the session only ends when a second
     * small request over a new connection, a few seconds later, says the same.
     */
    internal suspend fun settleLogin(first: GateOutcome, options: RequestOptions): GateOutcome {
        val why = first.detail.orEmpty()
        if (!settings.confirmsLogin) return endSession(why)
        host.waitBeforeConfirming()
        val again = post(listOf(MoodleCalls.sessionTimeRemaining()), options, freshConnection = true)
        writeDown("confirm:${MoodleCalls.SESSION}", again)
        if (again.kind != OutcomeKind.LOGIN_REQUIRED) return GateOutcome(OutcomeKind.SESSION_UNCONFIRMED, detail = "$why>${again.kind.key}")
        return endSession("$why+${again.detail}")
    }

    private suspend fun endSession(why: String): GateOutcome {
        writeSession(store, clock, SessionState.EXPIRED)
        quietly { host.onSessionEnded(why) }
        return loginRequired(why)
    }
}

/** For what must never turn a finished request into a failure: logs, and telling the app. */
internal suspend fun quietly(task: suspend () -> Unit) {
    try {
        task()
    } catch (_: Exception) {
        // The request already happened; its outcome is what counts.
    }
}

internal fun batchPath(sesskey: String, noSessionUpdate: Boolean): String =
    "/lib/ajax/service.php?sesskey=${encodeComponent(sesskey)}" + if (noSessionUpdate) "&nosessionupdate=true" else ""

private fun batchBody(calls: List<MoodleCall>): String = JsonArray(
    calls.mapIndexed { index, call ->
        JsonObject(mapOf("index" to JsonPrimitive(index), "methodname" to JsonPrimitive(call.methodname), "args" to call.args))
    },
).toString()

/**
 * A batch, and when Moodle stopped it at one call's error, the calls that did not run once more: at most one extra
 * request, with the session call first. What is still missing after that waits for the next sync.
 */
internal suspend fun MoodleClient.callBatchOnceMore(calls: List<MoodleCall>, options: RequestOptions): GateOutcome {
    val first = callBatch(calls, options)
    val missing = first.results.indices.filter { first.results[it].errorcode == NOT_RUN }
    if (first.kind != OutcomeKind.OK || missing.isEmpty()) return first
    val rest = listOf(MoodleCalls.sessionTimeRemaining()) + missing.map(calls::get)
    val again = callBatch(rest, options.copy(withCourseList = false))
    if (again.kind != OutcomeKind.OK) return first
    val answers = missing.withIndex().associate { (position, index) -> index to again.results[position + 1] }
    return GateOutcome(OutcomeKind.OK, results = first.results.mapIndexed { index, result -> answers[index] ?: result })
}
