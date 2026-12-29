package dev.ikrar.sulo.core.token

import dev.ikrar.sulo.core.account.isAccountPending
import dev.ikrar.sulo.core.account.studentName
import dev.ikrar.sulo.core.json.asInteger
import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.model.ClientRefusal
import dev.ikrar.sulo.core.materials.isLecturersFile
import dev.ikrar.sulo.core.model.RequestSource
import dev.ikrar.sulo.core.net.Domain
import dev.ikrar.sulo.core.net.Outgoing
import dev.ikrar.sulo.core.net.formBody
import dev.ikrar.sulo.core.platform.FileSave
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
import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.secret.SecretSlot
import dev.ikrar.sulo.core.secret.SecretKeeper
import dev.ikrar.sulo.core.secret.SecureRandomSource
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.writeUser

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

private const val APP_SERVICE = "moodle_mobile_app"
private const val LAUNCH_PATH = "/admin/tool/mobile/launch.php?service=$APP_SERVICE&urlscheme=sulo&passport="
private const val REST_PATH = "/webservice/rest/server.php"
internal const val FORM_TYPE: String = "application/x-www-form-urlencoded"
private const val PASSPORT_BYTES = 16

/** SIKOLA's door to its files for the token. */
private const val FILE_DOOR = "/webservice"

/** Nothing moved for this long. */
private const val DOWNLOAD_STILL_MS = 60_000

/**
 * Reading SIKOLA with the token of its app service, which outlives the web session. It shares the gate's queue, budget,
 * backoff and switches, so a token request waits its turn like any other. The token goes only in the body of a POST.
 */
public class SikolaToken @PracticeOnly constructor(
    internal val gate: SikolaGate,
    internal val secrets: SecretKeeper,
    private val random: SecureRandomSource,
    /** Part of SIKOLA's signature. Another value exists only for the practice server. */
    private val site: String,
) {
    @OptIn(PracticeOnly::class)
    public constructor(gate: SikolaGate, secrets: SecretKeeper, random: SecureRandomSource) : this(gate, secrets, random, Limits.SIKOLA_ORIGIN)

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
            withKeys(options) { batch(it, calls, options) }
        }

    /** One of the files lecturers put up ([isLecturersFile]), kept as [save]. */
    internal suspend fun download(path: String, save: FileSave): GateOutcome = gate.logged("token:file", tellsSession = false) {
        if (!isLecturersFile(path)) return@logged refused(ClientRefusal.NOT_ALLOWLISTED)
        val options = RequestOptions(RequestSource.MATERIAL)
        withKeys(options) { keys ->
            val outgoing = Outgoing(
                url = Limits.SIKOLA_ORIGIN + FILE_DOOR + path, method = "POST", contentType = FORM_TYPE, body = formBody(listOf(FormField("token", keys.token.reveal()))),
                timeoutMs = DOWNLOAD_STILL_MS, trigger = options.source.key, calls = 1, withoutCookies = true, save = save,
            )
            val outcome = gate.send(outgoing, options, ::interpretFile)
            if (outcome.doubtsToken) settle(outcome, keys, options) else outcome
        }
    }

    private suspend fun withKeys(options: RequestOptions, ask: suspend (TokenKeys) -> GateOutcome): GateOutcome {
        gate.closedReason(options.source, needsSession = false)?.let { return refused(it) }
        val first = keys()?.let { ask(it) } ?: refused(ClientRefusal.NO_TOKEN)
        val isGone = first.kind == OutcomeKind.TOKEN_ENDED || first.refusal == ClientRefusal.NO_TOKEN
        if (!isGone || !mayRenew(options.source)) return first
        val (outcome, _) = fetch(options)
        gate.tellSession(outcome)
        if (outcome.kind != OutcomeKind.OK) return if (outcome.kind == OutcomeKind.LOGIN_REQUIRED) outcome else first
        return keys()?.let { ask(it) } ?: first
    }

    /** The stored keys when they are the active account's. With another account waiting, nothing is asked. */
    internal suspend fun keys(): TokenKeys? {
        if (isAccountPending(store)) return null
        val keys = stored() ?: return null
        return keys.takeIf { currentUser(store).let { user -> user == null || user == keys.user } }
    }

    /** Whether a token of the active account is stored; it may still turn out to be over. */
    internal suspend fun hasToken(): Boolean = keys() != null

    private suspend fun stored(): TokenKeys? = TokenKeys.unpack(secrets.read(SecretSlot.SIKOLA_TOKEN))

    /** SIKOLA no longer takes the private token. The token itself still reads. */
    internal suspend fun dropPrivateToken(keys: TokenKeys, since: Long): Unit = quietly {
        secrets.ifKept(since) { vault ->
            if (stored()?.token?.isSameAs(keys.token) == true) vault.write(SecretSlot.SIKOLA_TOKEN, TokenKeys(keys.user, keys.token, null).packed())
        }
    }

    private suspend fun mayRenew(source: RequestSource): Boolean {
        if (isAccountPending(store)) return false
        val failedAt = readTokenNote(store).failedAt ?: return true
        return source == RequestSource.MANUAL || source == RequestSource.MATERIAL || gate.clock.nowSeconds() - failedAt >= NativeLimits.TOKEN_RETRY_GAP_SEC
    }

    private suspend fun batch(keys: TokenKeys, calls: List<MoodleCall>, options: RequestOptions): GateOutcome {
        val outcome = ask(keys, BATCH_FUNCTION, batchFields(calls), options, calls.size) { interpretTokenBatch(it, calls) }
        if (outcome.kind == OutcomeKind.OK && readTokenNote(store).serviceOffAt != null) noteToken(store) { it.copy(serviceOffAt = null) }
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
        val since = secrets.generation()
        gate.host.waitBeforeConfirming()
        val again = ask(keys, MoodleCalls.SITE_INFO, emptyList(), options, freshConnection = true)
        gate.writeDown("confirm:token", again)
        val why = "${first.errorcode}>${again.errorcode ?: again.kind.key}"
        return when (again.errorcode) {
            INVALID_TOKEN -> {
                quietly {
                    // Only this one: a newer token is not the one SIKOLA refused.
                    if (stored()?.token?.isSameAs(keys.token) == true) secrets.ifKept(since) { it.remove(listOf(SecretSlot.SIKOLA_TOKEN)) }
                }
                val now = gate.clock.nowSeconds()
                noteToken(store) { it.copy(endedAt = now) }
                GateOutcome(OutcomeKind.TOKEN_ENDED, detail = why)
            }
            ACCESS_EXCEPTION -> {
                val now = gate.clock.nowSeconds()
                noteToken(store) { it.copy(serviceOffAt = now) }
                GateOutcome(OutcomeKind.SERVICE_OFF, detail = why)
            }
            else -> GateOutcome(OutcomeKind.TOKEN_UNCONFIRMED, detail = why)
        }
    }

    /**
     * "Masuk otomatis": a token for a name and a password, from the address Moodle has for that. The password goes only
     * in the body, and the token is kept only when it is the active account's.
     */
    internal suspend fun signIn(username: String, password: Secret, source: RequestSource): Pair<GateOutcome, TokenResult> {
        val options = RequestOptions(source)
        var result = TokenResult(TokenResultKind.FAILED)
        val outcome = gate.logged("sign-in", tellsSession = false) {
            val (outcome, got) = tokenFor(username, password, options)
            result = got
            outcome
        }
        return outcome to result
    }

    private suspend fun tokenFor(username: String, password: Secret, options: RequestOptions): Pair<GateOutcome, TokenResult> {
        gate.closedReason(options.source, needsSession = false)?.let { return refused(it) to TokenResult(TokenResultKind.FAILED, why = it.name) }
        if (isAccountPending(store)) return GateOutcome(OutcomeKind.ACCOUNT_MISMATCH) to TokenResult(TokenResultKind.OTHER_ACCOUNT)
        val since = secrets.generation()
        val expected = currentUser(store)
        val fields = listOf(FormField("username", username), FormField("password", password.reveal()), FormField("service", APP_SERVICE))
        val outgoing = Outgoing(
            url = checkNotNull(Domain.SIKOLA.signInUrl), method = "POST", contentType = FORM_TYPE, body = formBody(fields),
            trigger = options.source.key, withoutCookies = true, isSignIn = true,
        )
        var given: GivenToken? = null
        val answer = gate.send(outgoing, options) { reply ->
            val read = interpretToken(reply)
            given = read.data.asObject()?.let(::tokenInAnswer)
            if (read.kind == OutcomeKind.OK && given == null) badResponse("no token") else GateOutcome(read.kind, status = read.status, detail = read.detail, errorcode = read.errorcode)
        }
        val got = given ?: return answer to failed(answer)
        return keep(got, expected, since, options)
    }

    private suspend fun fetch(options: RequestOptions): Pair<GateOutcome, TokenResult> {
        gate.closedReason(options.source)?.let {
            val kind = if (it == ClientRefusal.SESSION_EXPIRED) TokenResultKind.SIGN_IN else TokenResultKind.FAILED
            return refused(it) to TokenResult(kind, why = it.name)
        }
        if (isAccountPending(store)) return GateOutcome(OutcomeKind.ACCOUNT_MISMATCH) to TokenResult(TokenResultKind.OTHER_ACCOUNT)
        val since = secrets.generation()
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
        return keep(got, expected, since, options)
    }

    /** Asks whose token it is, and stores it only when that is the account in use. */
    private suspend fun keep(got: GivenToken, expected: Long?, since: Long, options: RequestOptions): Pair<GateOutcome, TokenResult> {
        val who = ask(TokenKeys(0, got.token, null), MoodleCalls.SITE_INFO, emptyList(), options)
        if (who.kind != OutcomeKind.OK) return who to failed(who)
        val user = who.data.asObject()?.get("userid").asInteger()?.takeIf { it > 0 }
            ?: return badResponse("site info").let { it to failed(it) }
        val name = studentName(who.data.asObject()?.get("fullname").asText().orEmpty())
        val before = stored()?.takeIf { it.user == user && it.token.isSameAs(got.token) }
        val keys = TokenKeys(user, got.token, got.privateToken ?: before?.privateToken)
        val isSaved = try {
            secrets.ifKept(since) { vault ->
                // The account can have changed while SIKOLA was answering.
                val isOurs = (expected == null || user == expected) && currentUser(store) == expected && !isAccountPending(store)
                if (isOurs) {
                    vault.write(SecretSlot.SIKOLA_TOKEN, keys.packed())
                    // In here, so that a deletion that begins now takes the name along.
                    if (name.isNotEmpty()) writeUser(store, user, UserKeys.studentName, name)
                }
                isOurs
            }
        } catch (_: Exception) {
            return badResponse("vault").let { it to failed(it) }
        }
        if (isSaved != true) return GateOutcome(OutcomeKind.ACCOUNT_MISMATCH) to TokenResult(TokenResultKind.OTHER_ACCOUNT)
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
