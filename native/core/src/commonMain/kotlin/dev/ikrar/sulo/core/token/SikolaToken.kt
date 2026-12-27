package dev.ikrar.sulo.core.token

import dev.ikrar.sulo.core.account.isAccountPending
import dev.ikrar.sulo.core.json.asInteger
import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.model.ClientRefusal
import dev.ikrar.sulo.core.model.RequestSource
import dev.ikrar.sulo.core.net.Outgoing
import dev.ikrar.sulo.core.net.formBody
import dev.ikrar.sulo.core.platform.FormField
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.UserAgent
import dev.ikrar.sulo.core.request.GateOutcome
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.request.MoodleCall
import dev.ikrar.sulo.core.request.MoodleCalls
import dev.ikrar.sulo.core.request.NativeLimits
import dev.ikrar.sulo.core.request.OutcomeKind
import dev.ikrar.sulo.core.request.RequestOptions
import dev.ikrar.sulo.core.request.SikolaGate
import dev.ikrar.sulo.core.request.badResponse
import dev.ikrar.sulo.core.request.httpError
import dev.ikrar.sulo.core.request.loginRequired
import dev.ikrar.sulo.core.request.quietly
import dev.ikrar.sulo.core.request.refused
import dev.ikrar.sulo.core.secret.SecretSlot
import dev.ikrar.sulo.core.secret.SecretVault
import dev.ikrar.sulo.core.secret.SecureRandomSource
import dev.ikrar.sulo.core.storage.currentUser

public enum class TokenResultKind {
    SAVED,

    /** The web session is over as well: the user has to sign in. */
    SIGN_IN,

    /** SIKOLA names another account than the one in use. The token was thrown away. */
    OTHER_ACCOUNT,
    FAILED,
}

/** [why] is a code, never a word from SIKOLA. */
public class TokenResult internal constructor(
    public val kind: TokenResultKind,
    public val userId: Long? = null,
    /** With it, a web session can be made later without signing in (WebSession.kt). */
    public val makesWebSessions: Boolean = false,
    public val why: String? = null,
)

private const val LAUNCH_PATH = "/admin/tool/mobile/launch.php?service=moodle_mobile_app&urlscheme=sulo&passport="
private const val REST_PATH = "/webservice/rest/server.php"
internal const val FORM_TYPE: String = "application/x-www-form-urlencoded"
private const val PASSPORT_BYTES = 16

/**
 * Reading SIKOLA with the token of its app service, which outlives the web session. It shares the gate's queue, budget,
 * backoff and switches, so a token request waits its turn like any other. The token goes only in the body of a POST.
 */
public class SikolaToken internal constructor(
    internal val gate: SikolaGate,
    private val vault: SecretVault,
    private val random: SecureRandomSource,
    /** Part of SIKOLA's signature. Another value exists only in the tests against the practice server. */
    private val site: String,
) {
    public constructor(gate: SikolaGate, vault: SecretVault, random: SecureRandomSource) : this(gate, vault, random, Limits.SIKOLA_ORIGIN)

    private val store get() = gate.store

    /**
     * Gets the token with the web session. Right after signing in, call this before any other page is opened: only then
     * does SIKOLA add the private token to a token that already existed.
     */
    public suspend fun obtain(source: RequestSource = RequestSource.MANUAL): TokenResult {
        var result = TokenResult(TokenResultKind.FAILED)
        gate.logged("token") {
            val (outcome, got) = fetch(RequestOptions(source))
            result = got
            outcome
        }
        return result
    }

    /**
     * Several functions in one request. When the token turns out to be over and the web session still lives, a new
     * token is fetched and the calls go once more; they only read.
     */
    public suspend fun callBatch(calls: List<MoodleCall>, options: RequestOptions = RequestOptions()): GateOutcome =
        gate.logged("token:" + calls.joinToString("+") { it.methodname }, tellsSession = false) {
            if (calls.isEmpty() || !calls.all { MoodleCalls.isAllowedByToken(it.methodname) }) return@logged refused(ClientRefusal.NOT_ALLOWLISTED)
            gate.closedReason(options.source, needsSession = false)?.let { return@logged refused(it) }
            val first = keys()?.let { batch(it, calls, options) } ?: refused(ClientRefusal.NO_TOKEN)
            val isGone = first.kind == OutcomeKind.TOKEN_ENDED || first.refusal == ClientRefusal.NO_TOKEN
            if (!isGone || !mayRenew(options.source)) return@logged first
            val (outcome, _) = fetch(options)
            gate.tellSession(outcome)
            if (outcome.kind != OutcomeKind.OK) return@logged if (outcome.kind == OutcomeKind.LOGIN_REQUIRED) outcome else first
            keys()?.let { batch(it, calls, options) } ?: first
        }

    /** The stored keys when they are the active account's. With another account waiting, nothing is asked. */
    internal suspend fun keys(): TokenKeys? {
        if (isAccountPending(store)) return null
        val keys = stored() ?: return null
        return keys.takeIf { currentUser(store).let { user -> user == null || user == keys.user } }
    }

    private suspend fun stored(): TokenKeys? = try {
        TokenKeys.unpack(vault.read(SecretSlot.SIKOLA_TOKEN))
    } catch (_: Exception) {
        // A vault that cannot be opened is one without a token: the user signs in again.
        null
    }

    internal suspend fun save(keys: TokenKeys): Unit = vault.write(SecretSlot.SIKOLA_TOKEN, keys.packed())

    private suspend fun mayRenew(source: RequestSource): Boolean {
        if (isAccountPending(store)) return false
        val failedAt = readTokenNote(store).failedAt ?: return true
        return source == RequestSource.MANUAL || gate.clock.nowSeconds() - failedAt >= NativeLimits.TOKEN_RETRY_GAP_SEC
    }

    private suspend fun batch(keys: TokenKeys, calls: List<MoodleCall>, options: RequestOptions): GateOutcome {
        val outcome = ask(keys, BATCH_FUNCTION, batchFields(calls), options, calls.size) { interpretTokenBatch(it, calls) }
        return if (outcome.doubtsToken) settle(outcome, keys, options) else outcome
    }

    /** One request with the token: no cookies, nothing secret in the address. */
    internal suspend fun ask(
        keys: TokenKeys,
        function: String,
        fields: List<FormField>,
        options: RequestOptions,
        calls: Int = 1,
        agent: UserAgent = UserAgent.SULO,
        freshConnection: Boolean = false,
        read: (HttpReply) -> GateOutcome = ::interpretToken,
    ): GateOutcome {
        val head = listOf(FormField("wstoken", keys.token.reveal()), FormField("wsfunction", function), FormField("moodlewsrestformat", "json"))
        val outgoing = Outgoing(
            url = Limits.SIKOLA_ORIGIN + REST_PATH, method = "POST", contentType = FORM_TYPE, body = formBody(head + fields),
            freshConnection = freshConnection, trigger = options.source.key, calls = calls, withoutCookies = true, agent = agent,
        )
        return gate.send(outgoing, options, read)
    }

    /**
     * SIKOLA refused the token. Asked once more, a few seconds later: "invalidtoken" then means it is over, while
     * "accessexception" again means the whole service is off and the token must stay.
     */
    internal suspend fun settle(first: GateOutcome, keys: TokenKeys, options: RequestOptions): GateOutcome {
        gate.host.waitBeforeConfirming()
        val again = ask(keys, MoodleCalls.SITE_INFO, emptyList(), options, freshConnection = true)
        gate.writeDown("confirm:token", again)
        val why = "${first.errorcode}>${again.errorcode ?: again.kind.key}"
        return when (again.errorcode) {
            INVALID_TOKEN -> {
                quietly { vault.remove(listOf(SecretSlot.SIKOLA_TOKEN)) }
                val now = gate.clock.nowSeconds()
                noteToken(store) { it.copy(endedAt = now) }
                GateOutcome(OutcomeKind.TOKEN_ENDED, detail = why)
            }
            ACCESS_EXCEPTION -> GateOutcome(OutcomeKind.SERVICE_OFF, detail = why)
            else -> GateOutcome(OutcomeKind.TOKEN_UNCONFIRMED, detail = why)
        }
    }

    private suspend fun fetch(options: RequestOptions): Pair<GateOutcome, TokenResult> {
        gate.closedReason(options.source)?.let {
            val kind = if (it == ClientRefusal.SESSION_EXPIRED) TokenResultKind.SIGN_IN else TokenResultKind.FAILED
            return refused(it) to TokenResult(kind, why = it.name)
        }
        if (isAccountPending(store)) return GateOutcome(OutcomeKind.ACCOUNT_MISMATCH) to TokenResult(TokenResultKind.OTHER_ACCOUNT)
        val expected = currentUser(store)
        val passport = random.bytes(PASSPORT_BYTES).joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
        var given: GivenToken? = null
        val launch = Outgoing(Limits.SIKOLA_ORIGIN + LAUNCH_PATH + passport, "GET", trigger = options.source.key)
        val answer = gate.send(launch, options) { reply ->
            given = if (reply.isRedirect) readGivenToken(reply.header("location").orEmpty(), isPage = false, site, passport) else null
            if (reply.isSuccess) given = readGivenToken(reply.body, isPage = true, site, passport)
            when {
                given != null -> GateOutcome(OutcomeKind.OK)
                reply.isRedirect && "://token=" in reply.header("location").orEmpty() -> badResponse("token not for this request")
                reply.isRedirect -> loginRequired("launch_redirect")
                reply.isSuccess -> badResponse("no token")
                else -> httpError(reply.status)
            }
        }
        val got = given
        if (got == null) {
            val outcome = if (answer.kind == OutcomeKind.LOGIN_REQUIRED) gate.settleLogin(answer, options) else answer
            return outcome to if (outcome.kind == OutcomeKind.LOGIN_REQUIRED) TokenResult(TokenResultKind.SIGN_IN) else failed(outcome)
        }
        return keep(got, expected, options)
    }

    /** Asks whose token it is, and stores it only when that is the account in use. */
    private suspend fun keep(got: GivenToken, expected: Long?, options: RequestOptions): Pair<GateOutcome, TokenResult> {
        val who = ask(TokenKeys(0, got.token, null), MoodleCalls.SITE_INFO, emptyList(), options)
        if (who.kind != OutcomeKind.OK) return who to failed(who)
        val user = who.data.asObject()?.get("userid").asInteger()?.takeIf { it > 0 }
            ?: return badResponse("site info").let { it to failed(it) }
        // The account can have changed while SIKOLA was answering.
        val isOther = (expected != null && user != expected) || currentUser(store) != expected || isAccountPending(store)
        if (isOther) return GateOutcome(OutcomeKind.ACCOUNT_MISMATCH) to TokenResult(TokenResultKind.OTHER_ACCOUNT)
        val before = stored()?.takeIf { it.user == user && it.token.isSameAs(got.token) }
        val keys = TokenKeys(user, got.token, got.privateToken ?: before?.privateToken)
        try {
            save(keys)
        } catch (_: Exception) {
            return badResponse("vault").let { it to failed(it) }
        }
        val now = gate.clock.nowSeconds()
        noteToken(store) { TokenNote(since = if (before != null) it.since ?: now else now, webKeyAt = it.webKeyAt) }
        return GateOutcome(OutcomeKind.OK) to TokenResult(TokenResultKind.SAVED, user, keys.privateToken != null)
    }

    private suspend fun failed(outcome: GateOutcome): TokenResult {
        val now = gate.clock.nowSeconds()
        noteToken(store) { it.copy(failedAt = now) }
        return TokenResult(TokenResultKind.FAILED, why = outcome.logLine)
    }
}
