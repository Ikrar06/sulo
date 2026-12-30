package dev.ikrar.sulo.shared

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/** How "Masuk otomatis" stands for one site. [REFUSED]: its password was deleted. [UNCLEAR]: stopped until a tap. [WAITS]: for NEOSIA's account. */
public enum class AutoStands { OFF, ON, REFUSED, UNCLEAR, WAITS }

public enum class AutoProblem { NONE, REFUSED, OTHER_ACCOUNT }

/** What lies over the pages. [WAY]: this once or always. [WHICH]: whose account SIPAKAMASE uses. [AWAY]: no connection. [ODD]: an answer nobody knows. */
public enum class AutoStep { NONE, OFFER, WAY, WHICH, FORM, TRYING, ON, AWAY, ODD }

/** What the phone holds for one site. Never the password. */
public data class AutoAccount(val stands: AutoStands = AutoStands.OFF, val username: String = "", val usesNeosia: Boolean = false, val isAllowed: Boolean = true)

public data class AutoRow(val account: Account, val line: String, val on: Boolean, val stands: AutoStands, val isAllowed: Boolean) {
    /** NEOSIA's account is changed at NEOSIA. */
    val canChange: Boolean get() = isAllowed && stands != AutoStands.OFF && line != AutoTexts.USES_NEOSIA

    /** The phone may still hold something for it, which can always be deleted. */
    val isKept: Boolean get() = stands != AutoStands.OFF && stands != AutoStands.REFUSED
    val isShown: Boolean get() = isAllowed || isKept
}

public data class AutoState(
    val step: AutoStep,
    /** Whose screen it is. The last one while it leaves. */
    val account: Account,
    /** To start the form with. */
    val username: String,
    val problem: AutoProblem,
    /** The form is there because SIPAKAMASE did not take NEOSIA's account. */
    val neosiaRefused: Boolean,
    val rows: List<AutoRow>,
    /** Turning NEOSIA off takes SIPAKAMASE along. */
    val takesSipakamase: Boolean,
    val notice: String,
) {
    public fun row(account: Account): AutoRow = rows.first { it.account == account }

    /** Turning on is there only while the public settings allow it, turning off as long as something is kept. */
    val isThere: Boolean get() = rows.any { it.isShown }
}

public enum class AutoAnswer { ON, REFUSED, OTHER_ACCOUNT, AWAY, ODD }

/** Where the passwords go. Only the core behind it knows how. */
public interface AutoDoor {
    public suspend fun accounts(): Map<Account, AutoAccount>
    public suspend fun turnOn(account: Account, username: String, password: String): AutoAnswer
    public suspend fun turnOnWithNeosia(): AutoAnswer
    public suspend fun turnOff(account: Account)
}

/**
 * "Masuk otomatis": the offer, the form and how it ended, over whatever page is open. A password passes through here on
 * its way to [door] and is held only to try again after a lost line; it is never part of the state. Main thread only.
 */
public class AutoStore(private val door: AutoDoor, private val scope: CoroutineScope, private val onSignedIn: (Account) -> Unit = {}) {
    private class Typed(val username: String, val password: String)

    private var step = AutoStep.NONE
    private var account = Account.NEOSIA
    private var problem = AutoProblem.NONE
    private var neosiaRefused = false
    private var accounts: Map<Account, AutoAccount> = emptyMap()
    private var notice = ""
    private var name = ""

    /** What is being tried, or waits for "Coba lagi". Null with [withNeosia]. */
    private var typed: Typed? = null
    private var withNeosia = false
    private var trying: Job? = null
    private var attempt = 0

    /** "Batal" still being made true. */
    private var undoing: Job? = null

    /** Told after "Selesai": the page under it may have something to ask next. */
    private var then: () -> Unit = {}

    private val mutable = MutableStateFlow(build())
    public val state: StateFlow<AutoState> = mutable.asStateFlow()

    public fun current(): AutoState = state.value

    /** For Swift, which cannot collect a flow by itself. */
    public fun observe(onState: (AutoState) -> Unit): Subscription {
        val job = state.onEach { onState(it) }.launchIn(scope)
        return Subscription { job.cancel() }
    }

    /** What the phone holds, whenever that may have changed. */
    public suspend fun refresh() {
        accounts = door.accounts()
        publish()
    }

    public fun look() {
        scope.launch { refresh() }
    }

    /** Right after NEOSIA was connected. [then] comes at the end, whatever the student chose. */
    public fun offer(then: () -> Unit) {
        if (of(Account.NEOSIA).let { !it.isAllowed || it.stands == AutoStands.ON }) return then()
        this.then = then
        go(AutoStep.OFFER, Account.NEOSIA)
    }

    /** [offer] with what the phone holds by now. For Swift, where a suspending call may come back on another thread. */
    public fun lookAndOffer(then: () -> Unit) {
        scope.launch {
            refresh()
            offer(then)
        }
    }

    /** The session of [account] ended and the student wants in. False: there is nothing to choose, so its own page opens. */
    public fun signInAgain(account: Account): Boolean {
        val now = of(account)
        if (account == Account.NEOSIA || !now.isAllowed || now.stands == AutoStands.ON) return false
        go(AutoStep.WAY, account)
        return true
    }

    /** The switch, "Isi password", "Ganti password", and "Nyalakan" on the offer. */
    public fun open(account: Account) {
        if (!of(account).isAllowed) return
        neosiaRefused = false
        val hasNeosia = of(Account.NEOSIA).stands == AutoStands.ON
        val isNew = of(account).stands == AutoStands.OFF || of(account).usesNeosia
        go(if (account == Account.SIPAKAMASE && hasNeosia && isNew) AutoStep.WHICH else AutoStep.FORM, account)
    }

    public fun which(withNeosia: Boolean) {
        if (step != AutoStep.WHICH) return
        if (withNeosia) attempt(null) else go(AutoStep.FORM, account)
    }

    /** "Simpan dan masuk". */
    public fun save(username: String, password: String) {
        if (step != AutoStep.FORM || username.isBlank() || password.isEmpty()) return
        attempt(Typed(username.trim(), password))
    }

    /** "Coba lagi", with what was typed before. */
    public fun again() {
        if (step == AutoStep.AWAY || step == AutoStep.ODD) attempt(typed)
    }

    /** "Batal", "Nanti saja", "Selesai" and the way back. What was typed is gone with it. */
    public fun close() {
        val left = trying?.takeIf { it.isActive }
        typed = null
        trying = null
        attempt += 1
        val before = then
        then = {}
        step = AutoStep.NONE
        publish()
        // The site may still say yes. What was not on before must not be on after "Batal".
        if (left != null && of(account).stands == AutoStands.OFF) {
            val site = account
            undoing = scope.launch {
                quietly { door.turnOff(site) }
                left.join()
                quietly { door.turnOff(site) }
                refresh()
            }
        }
        before()
    }

    /** Signed out, or another student: nothing typed, named or still being tried stays, and nothing is asked next. */
    public fun forget() {
        attempt += 1
        trying?.cancel()
        trying = null
        typed = null
        withNeosia = false
        then = {}
        step = AutoStep.NONE
        problem = AutoProblem.NONE
        neosiaRefused = false
        name = ""
        notice = ""
        accounts = emptyMap()
        publish()
    }

    /** After it was asked. */
    public fun turnOff(account: Account): Unit = erase(listOf(account))

    /** SIPAKAMASE first: it may use NEOSIA's. */
    public fun turnOffAll(): Unit = erase(listOf(Account.SIPAKAMASE, Account.NEOSIA, Account.SIKOLA))

    public fun noticeRead() {
        notice = ""
        publish()
    }

    private fun erase(all: List<Account>) {
        scope.launch {
            // One that fails does not keep the others.
            val isGone = all.map { quietly { door.turnOff(it) } }.all { it }
            notice = if (isGone) "" else AutoTexts.NOT_ERASED
            refresh()
        }
    }

    private suspend fun quietly(task: suspend () -> Unit): Boolean = try {
        task()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    private fun attempt(what: Typed?) {
        val site = account
        typed = what
        withNeosia = what == null
        name = what?.username ?: ""
        go(AutoStep.TRYING, site)
        attempt += 1
        val now = attempt
        val before = undoing
        trying = scope.launch {
            before?.join()
            val answer = try {
                if (what == null) door.turnOnWithNeosia() else door.turnOn(site, what.username, what.password)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                AutoAnswer.ODD
            }
            if (now == attempt) ended(site, answer, now)
        }
    }

    private suspend fun ended(site: Account, answer: AutoAnswer, now: Int) {
        val isRefused = answer == AutoAnswer.REFUSED || answer == AutoAnswer.OTHER_ACCOUNT
        if (isRefused || answer == AutoAnswer.ON) typed = null
        accounts = door.accounts()
        // Closed while that was read.
        if (now != attempt) return publish()
        trying = null
        when {
            isRefused -> {
                // Its own form is not marked wrong: nothing was typed into it yet.
                neosiaRefused = withNeosia
                step = AutoStep.FORM
                problem = when {
                    withNeosia -> AutoProblem.NONE
                    answer == AutoAnswer.REFUSED -> AutoProblem.REFUSED
                    else -> AutoProblem.OTHER_ACCOUNT
                }
                publish()
            }
            answer == AutoAnswer.ON -> {
                go(AutoStep.ON, site)
                onSignedIn(site)
            }
            else -> go(if (answer == AutoAnswer.AWAY) AutoStep.AWAY else AutoStep.ODD, site)
        }
    }

    private fun go(next: AutoStep, site: Account) {
        if (next == AutoStep.FORM && step != AutoStep.TRYING) name = of(site).takeIf { !it.usesNeosia }?.username.orEmpty()
        step = next
        account = site
        problem = AutoProblem.NONE
        publish()
    }

    private fun of(account: Account) = accounts[account] ?: AutoAccount(isAllowed = false)

    private fun publish() {
        mutable.value = build()
    }

    private fun build(): AutoState = AutoState(
        step = step,
        account = account,
        username = name,
        problem = problem,
        neosiaRefused = neosiaRefused,
        rows = Account.entries.map { site ->
            val now = of(site)
            AutoRow(site, lineOf(now), on = now.stands == AutoStands.ON, stands = now.stands, isAllowed = now.isAllowed)
        },
        takesSipakamase = of(Account.SIPAKAMASE).let { it.usesNeosia && it.stands != AutoStands.OFF },
        notice = notice,
    )

    private fun lineOf(now: AutoAccount) = when (now.stands) {
        AutoStands.OFF -> AutoTexts.OFF_LINE
        AutoStands.ON -> if (now.usesNeosia) AutoTexts.USES_NEOSIA else AutoTexts.asUser(now.username)
        AutoStands.REFUSED -> AutoTexts.NEEDS_PASSWORD
        AutoStands.UNCLEAR -> AutoTexts.NEEDS_LOOK
        AutoStands.WAITS -> AutoTexts.NEEDS_NEOSIA
    }

    public companion object {
        /** The trial's: the password "salah" is refused, "putus" loses the line, "aneh" is answered oddly. */
        public fun sample(connected: () -> Set<Account>, scope: CoroutineScope): AutoStore = AutoStore(SampleAutoDoor(connected), scope).also { it.look() }

        public fun sample(connected: () -> Set<Account>): AutoStore = sample(connected, MainScope())
    }
}
