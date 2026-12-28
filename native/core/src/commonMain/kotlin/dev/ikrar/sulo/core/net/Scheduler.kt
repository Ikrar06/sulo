package dev.ikrar.sulo.core.net

import dev.ikrar.sulo.core.model.ClientRefusal
import dev.ikrar.sulo.core.platform.CachePolicy
import dev.ikrar.sulo.core.platform.FileSave
import dev.ikrar.sulo.core.platform.FileUpload
import dev.ikrar.sulo.core.platform.HttpClient
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.UserAgent
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.request.NativeLimits
import dev.ikrar.sulo.core.request.PHONE_TAPS_PAST_A_LOST_LINE
import dev.ikrar.sulo.core.request.TAPS_PAST_A_LOST_LINE
import dev.ikrar.sulo.core.request.isHeld
import dev.ikrar.sulo.core.request.parseRetryAfter
import dev.ikrar.sulo.core.request.readBackoff
import dev.ikrar.sulo.core.request.recordFailure
import dev.ikrar.sulo.core.request.recordNetworkFailure
import dev.ikrar.sulo.core.request.recordSuccess
import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.time.Clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.Serializable

/** What a caller asks for. The domain's fixed rules are added here and cannot be changed by the caller. */
internal data class Outgoing(
    val url: String,
    val method: String,
    val contentType: String? = null,
    val body: String? = null,
    val upload: FileUpload? = null,
    val freshConnection: Boolean = false,
    val trigger: String,
    val calls: Int = 0,
    /** Null: the ordinary one. */
    val timeoutMs: Int? = null,
    /** Takes the request from the daily budget just before it is sent; false refuses it. */
    val reserve: (suspend () -> Boolean)? = null,
    /** A request signed with the token goes without the web session's cookies. */
    val withoutCookies: Boolean = false,
    val agent: UserAgent = UserAgent.SULO,
    /** Carries a password: only to the domain's own sign-in address. */
    val isSignIn: Boolean = false,
    val accept: String? = null,
    /** Only for a domain that needs one. */
    val bearer: Secret? = null,
    val save: FileSave? = null,
) {
    override fun toString(): String = "Outgoing($method ${url.substringBefore('?')})"
}

/** Exactly one of the two is set. A 429 or 5xx comes back as a reply too; [HttpReply.status] tells. */
internal data class NetResult(val refusal: ClientRefusal?, val reply: HttpReply?)

/** One sent request, for development builds only. Never a query (it carries the sesskey) and never a body. */
@Serializable
public data class RequestLogEntry(
    val at: Long,
    val domain: String,
    val path: String,
    val trigger: String,
    val calls: Int,
    val bytes: Int?,
    val outcome: String,
)

/**
 * The only place that uses the network. For every request, in order: the domain takes it, the address is on
 * it, it is not backing off, the budget allows it. Then one request, and its result feeds that domain's backoff.
 * There must be one scheduler per app: two would mean two queues, and so two requests at the same time.
 */
public class Scheduler(
    private val http: HttpClient,
    private val store: KeyValueStore,
    private val clock: Clock,
    /** Spreads the backoff, [0, 1]; 1 means the full wait. */
    private val random: () -> Double,
    private val onRequest: (suspend (RequestLogEntry) -> Unit)? = null,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    /** Other than the phone's own only to compare with 1.2.0. */
    private val backoffMinutes: List<Int> = NativeLimits.BACKOFF_STEPS_MIN,
    private val sikolaTaps: Set<String> = PHONE_TAPS_PAST_A_LOST_LINE,
) {
    private val queues = Domain.entries.associateWith { SerialQueue(dispatcher) }

    internal suspend fun request(domain: Domain, outgoing: Outgoing): NetResult =
        queues.getValue(domain).run { send(domain, outgoing) }

    private suspend fun send(domain: Domain, outgoing: Outgoing): NetResult {
        if (domain.needsBearer && outgoing.bearer == null && !outgoing.isSignIn) return refused(ClientRefusal.DOMAIN_DENIED)
        val address = Address.parse(outgoing.url)
        if (address == null || !isAllowedOn(domain, address, outgoing)) return refused(ClientRefusal.NOT_ALLOWLISTED)
        val now = clock.nowSeconds()
        val taps = if (domain == Domain.SIKOLA) sikolaTaps else TAPS_PAST_A_LOST_LINE
        if (isHeld(readBackoff(store, domain.backoffKey), now, outgoing.trigger, taps)) return refused(ClientRefusal.BACKING_OFF)
        if (outgoing.reserve?.invoke() == false) return refused(ClientRefusal.BUDGET_EXHAUSTED)

        val reply = attempt(domain, outgoing)
        when {
            // A tap that lost its connection starts no wait: every try of it is another tap.
            isLost(reply, outgoing) && outgoing.trigger in taps -> Unit
            reply.kind == HttpReplyKind.FILE_UNREADABLE || reply.kind == HttpReplyKind.STOPPED || reply.kind == HttpReplyKind.FILE_NOT_KEPT -> Unit
            // More time was given because the file is large: running out of it is the line, not trouble on SIKOLA.
            reply.kind == HttpReplyKind.TIMEOUT && outgoing.timeoutMs != null -> recordNetworkFailure(store, clock, random, domain.backoffKey, backoffMinutes)
            reply.kind == HttpReplyKind.TIMEOUT -> recordFailure(store, clock, null, random, domain.backoffKey, backoffMinutes)
            reply.kind == HttpReplyKind.NETWORK_ERROR -> recordNetworkFailure(store, clock, random, domain.backoffKey, backoffMinutes)
            isServerFailure(reply) -> {
                val wait = parseRetryAfter(reply.header("retry-after"), now)
                recordFailure(store, clock, wait, random, domain.backoffKey, backoffMinutes)
            }
            else -> recordSuccess(store, domain.backoffKey)
        }
        onRequest?.invoke(logEntry(domain, address, outgoing, reply, now))
        return NetResult(null, reply)
    }

    private fun isAllowedOn(domain: Domain, address: Address, outgoing: Outgoing): Boolean {
        if (address.origin !in domain.origins || outgoing.bearer != null && (outgoing.isSignIn || !domain.needsBearer)) return false
        if (outgoing.isSignIn) return outgoing.url == domain.signInUrl && outgoing.method == "POST" && outgoing.body != null && outgoing.upload == null
        if (address.origin + address.path == domain.signInUrl) return false
        val paths = domain.readOnlyPaths ?: return true
        return isAllowedReadOnly(address, outgoing.method, outgoing.body != null || outgoing.upload != null, paths)
    }

    /** Anything the platform throws counts as no answer; it must never leave the backoff unrecorded. */
    private suspend fun attempt(domain: Domain, outgoing: Outgoing): HttpReply = try {
        http.send(
            HttpRequest(
                url = outgoing.url,
                method = outgoing.method,
                contentType = outgoing.contentType,
                body = outgoing.body,
                sendsCookies = domain.sendsCookies && !outgoing.withoutCookies,
                followsRedirects = domain.followsRedirects,
                cache = if (outgoing.isSignIn) CachePolicy.NO_STORE else domain.cache,
                timeoutMs = outgoing.timeoutMs ?: Limits.REQUEST_TIMEOUT_MS,
                freshConnection = outgoing.freshConnection,
                upload = outgoing.upload,
                agent = outgoing.agent,
                accept = outgoing.accept,
                bearer = outgoing.bearer,
                save = outgoing.save,
            ),
        )
    } catch (_: Exception) {
        HttpReply(HttpReplyKind.NETWORK_ERROR)
    }

    private fun logEntry(domain: Domain, address: Address, outgoing: Outgoing, reply: HttpReply, now: Long): RequestLogEntry {
        val answered = reply.kind == HttpReplyKind.ANSWER
        return RequestLogEntry(
            at = now,
            domain = domain.id,
            path = address.path,
            trigger = outgoing.trigger,
            calls = outgoing.calls,
            bytes = if (answered) reply.body.length else null,
            outcome = if (answered) "http ${reply.status}" else reply.kind.name.lowercase(),
        )
    }

    private fun refused(reason: ClientRefusal) = NetResult(reason, null)
}

/** A download that stands still is the line too. */
private fun isLost(reply: HttpReply, outgoing: Outgoing): Boolean =
    reply.kind == HttpReplyKind.NETWORK_ERROR || reply.kind == HttpReplyKind.TIMEOUT && outgoing.save != null

/** The answers that mean "leave SIKOLA alone for a while". */
internal fun isServerFailure(reply: HttpReply): Boolean =
    reply.kind == HttpReplyKind.ANSWER && (reply.status == 429 || reply.status >= 500)
