package dev.ikrar.sulo.core.token

import dev.ikrar.sulo.core.account.isAccountPending
import dev.ikrar.sulo.core.html.pageUserId
import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.model.RequestSource
import dev.ikrar.sulo.core.model.SessionState
import dev.ikrar.sulo.core.net.Address
import dev.ikrar.sulo.core.net.Outgoing
import dev.ikrar.sulo.core.net.formBody
import dev.ikrar.sulo.core.platform.FormField
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.UserAgent
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.request.GateOutcome
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.request.MY_PAGE
import dev.ikrar.sulo.core.request.NativeLimits
import dev.ikrar.sulo.core.request.OutcomeKind
import dev.ikrar.sulo.core.request.RequestOptions
import dev.ikrar.sulo.core.request.SESSION_KEY
import dev.ikrar.sulo.core.request.badResponse
import dev.ikrar.sulo.core.request.httpError
import dev.ikrar.sulo.core.request.quietly
import dev.ikrar.sulo.core.request.readSession
import dev.ikrar.sulo.core.request.refused
import dev.ikrar.sulo.core.request.sesskeyInHtml
import dev.ikrar.sulo.core.request.writeSession
import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.storage.currentUser

/** The only two taps that may make a web session. Nothing in the background has a name here. */
public enum class WebSessionNeed(internal val source: RequestSource) {
    ATTENDANCE(RequestSource.ATTENDANCE),
    HAND_IN(RequestSource.SUBMIT),
}

public enum class WebSessionKind {
    /** The session that was there still counts; nothing was asked. */
    ALIVE,

    /** A new one, without signing in. */
    OPENED,

    /** It cannot be made: open the ordinary sign-in page. */
    SIGN_IN,

    /** No connection, SIKOLA struggles, or Sulo is switched off. Signing in would not help either. */
    LATER,
}

public class WebSessionResult internal constructor(public val kind: WebSessionKind, public val why: String? = null)

/** The cookies of the new session are already with the platform's network; it stores them as after signing in. */
public interface WebSessionHost {
    /** Must not delete data or change the account: a deletion waits until this is done. */
    public suspend fun onSessionOpened(sesskey: Secret)

    /** The session SIKOLA just opened is not to be used: its cookies go. */
    public suspend fun onSessionDiscarded()
}

private const val KEY_FUNCTION = "tool_mobile_get_autologin_key"
private const val AUTOLOGIN_PATH = "/admin/tool/mobile/autologin.php"
private const val INVALID_PRIVATE_TOKEN = "invalidprivatetoken"

/**
 * A web session made from the token, for attendance and handing in, which have no function of their own. At most one
 * try per tap; whatever goes wrong leads to the sign-in page, never to a second key.
 */
public class WebSession(private val token: SikolaToken, private val host: WebSessionHost) {
    private val gate = token.gate
    private val store = gate.store

    public suspend fun open(need: WebSessionNeed): WebSessionResult {
        var result = WebSessionResult(WebSessionKind.SIGN_IN)
        gate.logged("web-session:${need.source.key}", tellsSession = false) {
            val (outcome, got) = attempt(RequestOptions(need.source))
            result = got
            outcome
        }
        return result
    }

    private suspend fun attempt(options: RequestOptions): Pair<GateOutcome, WebSessionResult> {
        gate.closedReason(options.source, needsSession = false)?.let { return refused(it) to later(it.name) }
        if (readSession(store).state != SessionState.EXPIRED && !gate.host.sesskey().isNullOrEmpty()) {
            return GateOutcome(OutcomeKind.OK) to WebSessionResult(WebSessionKind.ALIVE)
        }
        val since = token.secrets.generation()
        val keys = token.keys()
        val privateToken = keys?.privateToken ?: return nothingAsked("no key")
        val now = gate.clock.nowSeconds()
        val last = readTokenNote(store).webKeyAt
        if (last != null && now - last in 0 until NativeLimits.WEB_KEY_GAP_SEC) return nothingAsked("too soon")

        // Written before the request: SIKOLA starts its wait even when the answer never arrives.
        noteToken(store) { it.copy(webKeyAt = now) }
        val asked = token.ask(keys, KEY_FUNCTION, listOf(FormField("privatetoken", privateToken.reveal())), options, agent = UserAgent.MOODLE_COMPATIBLE)
        if (asked.kind == OutcomeKind.NETWORK_ERROR) noteToken(store) { it.copy(webKeyAt = last) }
        if (asked.kind != OutcomeKind.OK) return keyRefused(asked, keys, since, options, last)
        val key = asked.data.asObject()?.get("key").asText()?.takeIf(::isTokenText)
            ?: return badResponse("no sign-in key").let { it to signIn(it) }
        return enter(keys.user, Secret(key), since, options)
    }

    private suspend fun keyRefused(asked: GateOutcome, keys: TokenKeys, since: Long, options: RequestOptions, last: Long?): Pair<GateOutcome, WebSessionResult> {
        if (asked.errorcode == INVALID_PRIVATE_TOKEN) token.dropPrivateToken(keys, since)
        val outcome = if (asked.doubtsToken) token.settle(asked, keys, options) else asked
        // A dead token never reached the part of SIKOLA that counts keys, so a token from a new sign-in need not wait.
        if (outcome.kind == OutcomeKind.TOKEN_ENDED) noteToken(store) { it.copy(webKeyAt = last) }
        return outcome to if (isTrouble(outcome)) later(outcome.logLine) else signIn(outcome)
    }

    /** The key lives 60 seconds and works once. It goes in the body, so no address ever carries it. */
    private suspend fun enter(user: Long, key: Secret, since: Long, options: RequestOptions): Pair<GateOutcome, WebSessionResult> {
        if (!isStillOurs(user, since)) return nothingAsked("account changed")
        val body = formBody(listOf(FormField("userid", "$user"), FormField("key", key.reveal())))
        val entered = gate.send(Outgoing(Limits.SIKOLA_ORIGIN + AUTOLOGIN_PATH, "POST", FORM_TYPE, body, trigger = options.source.key), options, ::readEntry)
        if (entered.kind != OutcomeKind.REDIRECTED) return discarded(entered)

        val before = readSession(store)
        whileOurs(user, since) { writeSession(store, gate.clock, SessionState.UNKNOWN) } ?: return discarded(changed())
        val page = gate.page(MY_PAGE, options)
        val html = page.html.orEmpty()
        val sesskey = sesskeyInHtml(html)
        if (page.kind != OutcomeKind.OK || sesskey == null || pageUserId(html) != user) {
            // The same ended session as before, so it gives no second notification.
            whileOurs(user, since) { store.writeJson(SESSION_KEY, before.copy(state = SessionState.EXPIRED)) }
            return discarded(if (page.kind == OutcomeKind.OK) badResponse("page of the new session") else page)
        }
        whileOurs(user, since) {
            host.onSessionOpened(Secret(sesskey))
            writeSession(store, gate.clock, SessionState.OK, user)
        } ?: return discarded(changed())
        quietly { gate.sessionAge?.newSession() }
        return GateOutcome(OutcomeKind.OK) to WebSessionResult(WebSessionKind.OPENED)
    }

    private suspend fun isStillOurs(user: Long, since: Long): Boolean = whileOurs(user, since) { } != null

    /** Runs [task] only while nothing was deleted and the account is the same; a deletion waits for it. */
    private suspend fun <T : Any> whileOurs(user: Long, since: Long, task: suspend () -> T): T? {
        var result: T? = null
        token.secrets.ifKept(since) {
            val current = currentUser(store)
            if ((current == null || current == user) && !isAccountPending(store)) result = task()
        }
        return result
    }

    private fun changed() = GateOutcome(OutcomeKind.ACCOUNT_MISMATCH)

    private suspend fun discarded(outcome: GateOutcome): Pair<GateOutcome, WebSessionResult> {
        quietly { host.onSessionDiscarded() }
        return outcome to if (isTrouble(outcome)) later(outcome.logLine) else signIn(outcome)
    }

    private fun nothingAsked(why: String): Pair<GateOutcome, WebSessionResult> =
        GateOutcome(OutcomeKind.REFUSED, detail = why) to WebSessionResult(WebSessionKind.SIGN_IN, why)

    private fun signIn(outcome: GateOutcome) = WebSessionResult(WebSessionKind.SIGN_IN, outcome.logLine)
    private fun later(why: String) = WebSessionResult(WebSessionKind.LATER, why)
}

/** Nothing wrong with the keys; the way to SIKOLA is. A 404 is not trouble: Moodle shows its own refusals with it. */
private fun isTrouble(outcome: GateOutcome): Boolean = when (outcome.kind) {
    OutcomeKind.NETWORK_ERROR, OutcomeKind.TIMEOUT, OutcomeKind.REFUSED -> true
    OutcomeKind.HTTP_ERROR -> outcome.status.let { it == null || it == 429 || it >= 500 }
    else -> false
}

/** A good key ends in a redirect into SIKOLA itself. */
private fun readEntry(reply: HttpReply): GateOutcome {
    if (!reply.isRedirect) return if (reply.isSuccess) badResponse("sign-in key not taken") else httpError(reply.status)
    val target = Address.parse(reply.header("location").orEmpty())
    val isInside = target != null && target.origin == Limits.SIKOLA_ORIGIN && !target.path.startsWith("/login/")
    return if (isInside) GateOutcome(OutcomeKind.REDIRECTED) else badResponse("sign-in key sent elsewhere")
}
