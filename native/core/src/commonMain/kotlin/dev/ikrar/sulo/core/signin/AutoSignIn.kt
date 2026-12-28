package dev.ikrar.sulo.core.signin

import dev.ikrar.sulo.core.account.isAccountPending
import dev.ikrar.sulo.core.model.RequestSource
import dev.ikrar.sulo.core.model.SessionState
import dev.ikrar.sulo.core.neosia.isNeosiaOn
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.net.SerialQueue
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.remote.mayAutoSignIn
import dev.ikrar.sulo.core.remote.readRemoteConfig
import dev.ikrar.sulo.core.request.NativeLimits
import dev.ikrar.sulo.core.request.readSession
import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.secret.SecretKeeper
import dev.ikrar.sulo.core.secret.SecretMark
import dev.ikrar.sulo.core.secret.SecretSlot
import dev.ikrar.sulo.core.secret.SecretVault
import dev.ikrar.sulo.core.sipakamase.ConnectionState
import dev.ikrar.sulo.core.sipakamase.SipakamaseReads
import dev.ikrar.sulo.core.sipakamase.isSipakamaseOn
import dev.ikrar.sulo.core.sipakamase.readConnection
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.time.Clock
import dev.ikrar.sulo.core.time.localDate
import dev.ikrar.sulo.core.token.SikolaToken
import dev.ikrar.sulo.core.token.WebSession
import dev.ikrar.sulo.core.token.WebSessionKind
import dev.ikrar.sulo.core.token.WebSessionNeed
import dev.ikrar.sulo.core.token.WebSessionResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

public class SignInResult internal constructor(public val kind: SignInKind, /** A code, never a word from the site. */ public val why: String? = null)

internal enum class NeosiaReadKind {
    /** NEOSIA answered; the reply says what. */
    ANSWERED,
    NOT_REACHED,

    /** "Masuk otomatis" is off or stopped, or has to wait. What was read before stays on screen. */
    CLOSED,
}

internal class NeosiaRead(val kind: NeosiaReadKind, val reply: HttpReply? = null)

/** The name and password of one attempt, and what must not have been deleted for its outcome to be kept. */
private class Entry(val username: String, val password: Secret, val isNeosias: Boolean, val mark: SecretMark)

/**
 * "Masuk otomatis". One attempt at a time over all three sites; one clear refusal deletes the password and ends it;
 * a lost line or a site in trouble deletes nothing. A typed password is stored only after the site took it.
 */
public class AutoSignIn(
    private val scheduler: Scheduler,
    private val tokens: SikolaToken,
    private val sipakamase: SipakamaseReads,
    private val neosia: NeosiaClient,
    private val store: KeyValueStore,
    private val clock: Clock,
    private val secrets: SecretKeeper,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val queue = SerialQueue(dispatcher)

    public suspend fun state(site: SignInSite): SignInState = readSignInState(secrets, store, site)

    /** False: this version was built without what NEOSIA asks of an app, so it is not offered there. */
    public fun isBuiltFor(site: SignInSite): Boolean = site != SignInSite.NEOSIA || neosia.isKnown

    /** For the account page, and to fill the name in again after a refusal. */
    public suspend fun username(site: SignInSite): String? = accountOf(site)?.username?.ifEmpty { null }

    public suspend fun usesNeosiasAccount(): Boolean = storedAccount(secrets, SignInSite.SIPAKAMASE)?.isNeosias == true

    /** When Sulo last signed in there. */
    public suspend fun signedInAt(site: SignInSite): Long? = readSignInNote(store, site).signedInAt

    /** "Simpan dan masuk". What was stored before stays until the site takes the new one. */
    public suspend fun turnOn(site: SignInSite, username: String, password: Secret): SignInResult = queue.run {
        val name = username.trim()
        if (name.isEmpty() || password.reveal().isEmpty()) return@run SignInResult(SignInKind.CLOSED, "empty")
        val entry = Entry(name, password, isNeosias = false, secrets.mark(slotsOf(site, isNeosias = false)))
        tap(site, entry) { StoredAccount(name, password) }
    }

    /** SIPAKAMASE with "Pakai akun NEOSIA yang sama". NEOSIA's password goes to SIPAKAMASE only from here on. */
    public suspend fun turnOnWithNeosia(): SignInResult = queue.run {
        val mark = secrets.mark(slotsOf(SignInSite.SIPAKAMASE, isNeosias = true))
        val account = storedAccount(secrets, SignInSite.NEOSIA)
        val password = account?.password ?: return@run SignInResult(SignInKind.CLOSED, "no NEOSIA account")
        tap(SignInSite.SIPAKAMASE, Entry(account.username, password, isNeosias = true, mark)) { StoredAccount.NEOSIAS }
    }

    /** "Coba lagi" for what is stored, also after an unclear answer. */
    public suspend fun tryAgain(site: SignInSite): SignInResult = queue.run { withStored(site, RequestSource.SIGN_IN) }

    /** Deletes the password at once, also while an attempt runs. SIKOLA's token and SIPAKAMASE's session stay as they are. */
    public suspend fun turnOff(site: SignInSite): Unit = forgetSignIn(secrets, site)

    /**
     * Before a check, in the background and on opening the app: signs in where the session ended. NEOSIA after four
     * days, SIPAKAMASE only after it asked for a sign-in, SIKOLA only when neither the token nor the web session is left.
     */
    internal suspend fun renewEnded(): Map<SignInSite, SignInResult> = queue.run {
        SignInSite.entries.filter { state(it) == SignInState.ON && hasEnded(it) }.associateWith { withStored(it, RequestSource.RELOGIN) }
    }

    /** A web session for a tap. Without a token left, SIKOLA is signed in to first; then one single try more. */
    public suspend fun openWebSession(web: WebSession, need: WebSessionNeed): WebSessionResult {
        val first = web.open(need)
        if (first.kind != WebSessionKind.SIGN_IN) return first
        val result = queue.run { if (hasEnded(SignInSite.SIKOLA)) withStored(SignInSite.SIKOLA, RequestSource.SIGN_IN) else null }
        return when (result?.kind) {
            SignInKind.SIGNED_IN -> web.open(need)
            SignInKind.NOT_REACHED -> WebSessionResult(WebSessionKind.LATER, result.why)
            else -> first
        }
    }

    /**
     * One read of NEOSIA with its token. A 401 means that the session is over: sign in once and read once more. Closed
     * even then: nothing for six hours, because signing in does not help. [ask] sends the request; null is no answer.
     */
    internal suspend fun readNeosia(ask: suspend (Secret) -> HttpReply?): NeosiaRead {
        if (state(SignInSite.NEOSIA) != SignInState.ON || closedReason(SignInSite.NEOSIA) != null) return NeosiaRead(NeosiaReadKind.CLOSED)
        if (readSignInNote(store, SignInSite.NEOSIA).let { it.isDataClosed && it.isWaiting(clock.nowSeconds()) }) return NeosiaRead(NeosiaReadKind.CLOSED)
        val old = neosiaToken()
        val (token, isFresh) = if (old == null || isOld(old)) {
            val result = renewNeosia(old)
            val next = neosiaToken()?.takeIf { clock.nowSeconds() in it.givenAt until it.endsAt } ?: return missing(result)
            next to (result.kind == SignInKind.SIGNED_IN)
        } else {
            old to false
        }
        val reply = ask(token.value)
        if (reply?.status != 401) return answered(reply)
        if (isFresh) return staysClosed()
        val result = renewNeosia(token)
        val next = neosiaToken().takeIf { result.kind == SignInKind.SIGNED_IN } ?: return missing(result)
        val again = ask(next.value)
        return if (again?.status == 401) staysClosed() else answered(again)
    }

    private fun answered(reply: HttpReply?) =
        if (reply?.kind == HttpReplyKind.ANSWER) NeosiaRead(NeosiaReadKind.ANSWERED, reply) else NeosiaRead(NeosiaReadKind.NOT_REACHED)

    private fun missing(result: SignInResult) =
        NeosiaRead(if (result.kind == SignInKind.NOT_REACHED) NeosiaReadKind.NOT_REACHED else NeosiaReadKind.CLOSED)

    private suspend fun staysClosed(): NeosiaRead {
        queue.run { changeSignInNote(store, SignInSite.NEOSIA) { it.copy(retryAt = nextTry(), isDataClosed = true) } }
        return NeosiaRead(NeosiaReadKind.CLOSED)
    }

    private suspend fun neosiaToken(): NeosiaToken? = NeosiaToken.unpack(secrets.read(SecretSlot.NEOSIA_TOKEN))

    /** Also when the phone's clock went back before the day it was given. */
    private fun isOld(token: NeosiaToken): Boolean = clock.nowSeconds() !in token.givenAt until minOf(token.givenAt + NativeLimits.NEOSIA_RENEW_SEC, token.endsAt)

    /** Whoever waited in line behind another sign-in uses the token that one brought. */
    private suspend fun renewNeosia(seen: NeosiaToken?): SignInResult = queue.run {
        val current = neosiaToken()
        val isNewer = current != null && !isOld(current) && !current.value.isSameAs(seen?.value)
        if (isNewer) SignInResult(SignInKind.SIGNED_IN) else withStored(SignInSite.NEOSIA, RequestSource.RELOGIN)
    }

    private suspend fun hasEnded(site: SignInSite): Boolean = when (site) {
        SignInSite.NEOSIA -> neosiaToken().let { it == null || isOld(it) }
        SignInSite.SIPAKAMASE -> readConnection(store).state == ConnectionState.NEEDS_LOGIN
        SignInSite.SIKOLA -> readSession(store).state == SessionState.EXPIRED && !tokens.hasToken()
    }

    /** What stops every sign-in there, also one the student asked for. */
    private suspend fun closedReason(site: SignInSite): String? = when {
        isAccountPending(store) -> "another account"
        currentUser(store) == null -> "nobody"
        !mayAutoSignIn(readRemoteConfig(store), site.id) -> "switched off"
        site == SignInSite.NEOSIA && !isNeosiaOn(store) || site == SignInSite.SIPAKAMASE && !isSipakamaseOn(store) -> "not connected"
        else -> null
    }

    private suspend fun accountOf(site: SignInSite): StoredAccount? =
        storedAccount(secrets, site)?.let { if (it.isNeosias) storedAccount(secrets, SignInSite.NEOSIA) else it }

    private fun slotsOf(site: SignInSite, isNeosias: Boolean): List<SecretSlot> =
        listOfNotNull(site.slot, SecretSlot.NEOSIA_ACCOUNT.takeIf { isNeosias })

    private suspend fun tap(site: SignInSite, entry: Entry, account: () -> StoredAccount): SignInResult {
        closedReason(site)?.let { return SignInResult(SignInKind.CLOSED, it) }
        val attempt = knock(site, entry, RequestSource.SIGN_IN)
        if (attempt.kind != SignInKind.SIGNED_IN) return SignInResult(attempt.kind, attempt.why)
        val isKept = whileOurs(entry) { vault ->
            attempt.token?.let { vault.write(SecretSlot.NEOSIA_TOKEN, it.packed()) }
            vault.write(site.slot, account().packed())
            noteSuccess(site)
        }
        return if (isKept) SignInResult(SignInKind.SIGNED_IN) else SignInResult(SignInKind.CLOSED, "not stored")
    }

    private suspend fun withStored(site: SignInSite, source: RequestSource): SignInResult {
        val isNeosias = storedAccount(secrets, site)?.isNeosias == true
        val mark = secrets.mark(slotsOf(site, isNeosias))
        val account = accountOf(site)
        val password = account?.password ?: return SignInResult(SignInKind.CLOSED, "no password")
        closedReason(site)?.let { return SignInResult(SignInKind.CLOSED, it) }
        if (source == RequestSource.RELOGIN) {
            val note = readSignInNote(store, site)
            val today = clock.localDate()
            if (note.isUnclear || note.isWaiting(clock.nowSeconds())) return SignInResult(SignInKind.CLOSED, "waiting")
            if (note.countOn(today) >= NativeLimits.SIGN_INS_PER_DAY) return SignInResult(SignInKind.CLOSED, "enough today")
            changeSignInNote(store, site) { it.copy(day = today, count = it.countOn(today) + 1) }
        }
        val entry = Entry(account.username, password, isNeosias, mark)
        val attempt = knock(site, entry, source)
        return SignInResult(attempt.kind, attempt.why).also { settle(site, entry, attempt) }
    }

    private suspend fun knock(site: SignInSite, entry: Entry, source: RequestSource): Attempt = when (site) {
        SignInSite.NEOSIA -> signInToNeosia(scheduler, neosia, entry.username, entry.password, source, clock::nowSeconds)
        SignInSite.SIPAKAMASE -> signInToSipakamase(scheduler, sipakamase, entry.username, entry.password, source)
        SignInSite.SIKOLA -> signInToSikola(tokens, entry.username, entry.password, source)
    }

    private suspend fun settle(site: SignInSite, entry: Entry, attempt: Attempt) {
        whileOurs(entry) { vault ->
            when (attempt.kind) {
                SignInKind.SIGNED_IN -> {
                    attempt.token?.let { vault.write(SecretSlot.NEOSIA_TOKEN, it.packed()) }
                    noteSuccess(site)
                }
                // The name stays, to be filled in again. NEOSIA's own entry is not touched by what SIPAKAMASE says.
                SignInKind.REFUSED -> {
                    vault.write(site.slot, StoredAccount(entry.username, null).packed())
                    if (site == SignInSite.NEOSIA) vault.remove(listOf(SecretSlot.NEOSIA_TOKEN))
                }
                SignInKind.UNCLEAR, SignInKind.OTHER_ACCOUNT -> changeSignInNote(store, site) { it.copy(isUnclear = true) }
                SignInKind.NOT_REACHED -> if (attempt.isOdd) changeSignInNote(store, site) { it.copy(retryAt = nextTry()) }
                SignInKind.CLOSED -> Unit
            }
        }
    }

    private fun nextTry(): Long = clock.nowSeconds() + NativeLimits.SIGN_IN_RETRY_GAP_SEC

    private suspend fun noteSuccess(site: SignInSite): Unit =
        changeSignInNote(store, site) { SignInNote(signedInAt = clock.nowSeconds(), day = it.day, count = it.count) }

    /** Runs [task] only while nothing of this was deleted and no other account came; a deletion waits for it. */
    private suspend fun whileOurs(entry: Entry, task: suspend (SecretVault) -> Unit): Boolean = secrets.ifKept(entry.mark) { vault ->
        if (isAccountPending(store)) false else true.also { task(vault) }
    } == true
}
