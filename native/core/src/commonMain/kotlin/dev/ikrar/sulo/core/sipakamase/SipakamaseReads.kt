package dev.ikrar.sulo.core.sipakamase

import dev.ikrar.sulo.core.account.isAccountPending
import dev.ikrar.sulo.core.check.CheckCause
import dev.ikrar.sulo.core.check.isDaytime
import dev.ikrar.sulo.core.net.Address
import dev.ikrar.sulo.core.net.Domain
import dev.ikrar.sulo.core.net.Outgoing
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.remote.SipakamaseSwitches
import dev.ikrar.sulo.core.remote.readRemoteConfig
import dev.ikrar.sulo.core.remote.sourcesOf
import dev.ikrar.sulo.core.request.NativeLimits
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.time.Clock
import dev.ikrar.sulo.core.time.localDate
import dev.ikrar.sulo.core.time.localParts
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A page is a few kilobytes. */
private const val MAX_BODY = 512 * 1024

/** For a worker that only keeps the session: what an answer means. Its content is then dropped. */
public fun sipakamaseAnswer(fragment: Fragment, reply: HttpReply): ReadKind = readReply(fragment, reply).kind

internal fun readReply(fragment: Fragment, reply: HttpReply): PageRead = when {
    reply.kind != HttpReplyKind.ANSWER -> PageRead(ReadKind.FAILED)
    // Without an address it is taken for the sign-in page; one that leads off the site is not the site's answer.
    reply.isRedirect && leadsElsewhere(reply.header("location")) -> PageRead(ReadKind.FAILED)
    reply.isRedirect || reply.status == 401 || reply.status == 403 -> PageRead(ReadKind.LOGIN)
    reply.status != 200 -> PageRead(ReadKind.FAILED)
    reply.body.length > MAX_BODY -> PageRead(ReadKind.CHANGED)
    else -> readPage(fragment, reply.body)
}

private fun leadsElsewhere(location: String?): Boolean =
    location != null && (location.startsWith("//") || !location.startsWith('/')) && Address.parse(location)?.origin != SIPAKAMASE_ORIGIN

public class KeepResult internal constructor(/** Why nothing was sent; null when a page was asked for. */ public val wait: KeepWait?, public val answer: ReadKind? = null)

public enum class RefreshKind { OFF, PAUSED, WAIT, DONE }

public class RefreshResult internal constructor(
    public val kind: RefreshKind,
    /** WAIT: when it works again; null for tomorrow, when the day is used up. */
    public val retryAt: Long? = null,
    /** DONE: how many of the five pages were read. */
    public val pages: Int = 0,
    /** DONE: why it stopped early; null after all five. */
    public val stoppedBy: ReadKind? = null,
)

private class Ready(val userId: Long?, val connection: Connection, val switches: SipakamaseSwitches)

/**
 * The only way to SIPAKAMASE. Every read is one GET of one of the five pages, never two at once, never repeated: a
 * login page or a failure ends the run, and what was known stays.
 */
public class SipakamaseReads(private val scheduler: Scheduler, private val store: KeyValueStore, private val clock: Clock, private val turn: StoreTurn) {
    private val oneCheck = Mutex()

    /**
     * After each check of SIKOLA, with its cause, so the phone never wakes up for this alone. The activities in progress
     * come first; the other four follow when those changed, and once a day.
     */
    internal suspend fun check(cause: CheckCause): SipakamaseCheck = oneCheck.withLock {
        val user = currentUser(store)
        val asked = mutableListOf<Fragment>()
        var step = turn.run { nextStep(cause, asked) }
        while (step.fragment != null) {
            val fragment = step.fragment
            val answer = read(fragment, user, "sipakamase-${cause.name.lowercase()}") { count(limitFor(cause)) }
            if (answer == ReadKind.LOGIN) return@withLock SipakamaseCheck(SipakamaseCheckKind.NEEDS_LOGIN, asked)
            if (answer == ReadKind.FAILED) return@withLock SipakamaseCheck(SipakamaseCheckKind.NOT_REACHED, asked)
            asked += fragment
            step = turn.run { if (currentUser(store) == user) nextStep(cause, asked) else Step(SipakamaseCheckKind.OFF) }
        }
        SipakamaseCheck(if (asked.isEmpty()) step.kind else SipakamaseCheckKind.READ, asked)
    }

    private class Step(val kind: SipakamaseCheckKind, val fragment: Fragment? = null)

    private suspend fun nextStep(cause: CheckCause, asked: List<Fragment>): Step {
        val ready = ready() ?: return Step(SipakamaseCheckKind.OFF)
        val isPulled = cause == CheckCause.PULLED
        if (!ready.switches.enabled || !ready.switches.keep && !isPulled) return Step(SipakamaseCheckKind.OFF)
        if (ready.connection.state == ConnectionState.NEEDS_LOGIN) return Step(SipakamaseCheckKind.NEEDS_LOGIN)
        if (!ready.connection.mayCheck) return Step(SipakamaseCheckKind.OFF)
        val now = clock.nowSeconds()
        val state = readChecks(store)
        if (state.countOn(clock.localDate()) >= limitFor(cause)) return Step(SipakamaseCheckKind.FRESH)
        if (!isPulled && state.failedAt != null && now - state.failedAt in 0 until FAILED_GAP) return Step(SipakamaseCheckKind.NOT_REACHED)
        if (isPulled && asked.isEmpty()) {
            if (now - (state.pulledAt ?: 0) in 0 until NativeLimits.PULL_REFRESH_GAP_SEC) return Step(SipakamaseCheckKind.FRESH)
            writeChecks(store, state.copy(pulledAt = now))
        }
        val minute = localParts(now, clock.timeZone()).minuteOfDay
        val due = duePages(readSipakamaseData(store), state, Pace(cause, isDaytime(minute), ready.switches.keepIntervalMinutes, safeGap(readSipakamaseSessionLog(store), now)), now)
        return Step(SipakamaseCheckKind.FRESH, due.firstOrNull { it !in asked })
    }

    private suspend fun count(limit: Int): Boolean = turn.run {
        val state = readChecks(store)
        val today = clock.localDate()
        val used = state.countOn(today)
        if (used < limit) writeChecks(store, state.copy(day = today, count = used + 1))
        used < limit
    }

    /** The app of 1.2.0, on opening: the next page in turn, when one is due. */
    public suspend fun keep(): KeepResult {
        var user: Long? = null
        var fragment = Fragment.RUNNING
        val wait = turn.run {
            val ready = ready() ?: return@run KeepWait.OFF
            val keeper = readKeeper(store)
            val pace = keepPace(readSipakamaseSessionLog(store), ready.switches.keepIntervalMinutes)
            val today = clock.localDate()
            keepWait(keeper, ready.connection, ready.switches.copy(keepIntervalMinutes = pace.intervalMin), clock.nowSeconds(), today)?.let { return@run it }
            user = ready.userId
            fragment = keeper.fragment()
            // Counted before the answer: a read that fails has used its turn too.
            writeKeeper(store, keeper.afterRead(clock.nowSeconds(), today))
            null
        }
        return if (wait != null) KeepResult(wait) else KeepResult(null, read(fragment, user, "sipakamase-keep"))
    }

    /** "Perbarui sekarang", and once after signing in: all five pages. */
    public suspend fun refresh(): RefreshResult {
        var user: Long? = null
        val refused = turn.run {
            val ready = ready() ?: return@run RefreshResult(RefreshKind.OFF)
            if (!ready.switches.enabled) return@run RefreshResult(RefreshKind.PAUSED)
            val now = clock.nowSeconds()
            // The user asks, so a week without Sulo ends here.
            if (ready.connection.state == ConnectionState.PAUSED_IDLE) move(ready.connection, ConnectionEvent.CONNECT)
            if (readChecks(store).countOn(clock.localDate()) >= NativeLimits.CAMPUS_DAILY_READS) return@run RefreshResult(RefreshKind.WAIT)
            val keeper = readKeeper(store)
            keeper.refreshWait(now)?.let { return@run RefreshResult(RefreshKind.WAIT, retryAt = it) }
            writeKeeper(store, keeper.copy(lastRefreshAt = now, lastAutoAt = now))
            user = ready.userId
            null
        }
        return refused ?: oneCheck.withLock { readAll(user) }
    }

    /** Right after a sign-in: whether SIPAKAMASE now shows a page of the student. */
    internal suspend fun confirmSession(): ReadKind = read(Fragment.RUNNING, currentUser(store), "sipakamase-sign-in")

    /** The student signed in on SIPAKAMASE's own page: the first page tells whether that worked, then come all five. */
    public suspend fun signedIn(): ReadKind = confirmSession().also { if (it == ReadKind.OK) refresh() }

    private suspend fun readAll(user: Long?): RefreshResult {
        for ((done, fragment) in Fragment.entries.withIndex()) {
            val answer = read(fragment, user, "sipakamase-refresh") { count(NativeLimits.CAMPUS_DAILY_READS) }
            if (answer != ReadKind.OK) return RefreshResult(RefreshKind.DONE, pages = done, stoppedBy = answer)
        }
        return RefreshResult(RefreshKind.DONE, pages = Fragment.entries.size)
    }

    /** The app was closed for a week: nothing is read until the user asks. */
    public suspend fun pauseAfterIdle(): Unit = turn.run {
        if (isSipakamaseOn(store)) move(readConnection(store), ConnectionEvent.IDLE_DAYS)
    }

    /** On opening: a pause left by 1.2.0 ends without a tap. The first read tells whether the session still lives. */
    internal suspend fun wakeUp() {
        val connection = readConnection(store)
        if (connection.state == ConnectionState.PAUSED_IDLE) {
            writeConnection(store, Connection(ConnectionState.RESTING, clock.nowSeconds(), ConnectionEvent.CONNECT))
        }
    }

    /** On opening the app, before [keep]. */
    public suspend fun addWorker(worker: WorkerKeep): Unit = turn.run {
        if (!isSipakamaseOn(store)) return@run
        writeKeeper(store, readKeeper(store).withWorker(worker, clock.localDate()))
        changeSessionLog(store) { log ->
            val signedIn = { it: SipakamaseSessionLog -> if (worker.okAt > 0) it.signedIn(worker.okAt) else it }
            val ended = { it: SipakamaseSessionLog -> if (worker.loginAt > 0) it.loginPage(worker.loginAt) else it }
            if (worker.okAt <= worker.loginAt) ended(signedIn(log)) else signedIn(ended(log))
        }
        val connection = readConnection(store)
        if (worker.loginAt > connection.since) move(connection, ConnectionEvent.LOGIN_PAGE, worker.loginAt)
    }

    public suspend fun noteCookie(life: CookieLife): Unit = turn.run {
        if (isSipakamaseOn(store)) changeSessionLog(store) { it.copy(cookie = life) }
    }

    /** Null while nothing may be read. The remote switch is brought into the connection here. */
    private suspend fun ready(): Ready? {
        if (!isSipakamaseOn(store) || isAccountPending(store)) return null
        val switches = sourcesOf(readRemoteConfig(store)).sipakamase
        val connection = move(readConnection(store), if (switches.enabled) ConnectionEvent.REMOTE_ON else ConnectionEvent.REMOTE_OFF)
        return Ready(currentUser(store), connection, switches)
    }

    private suspend fun move(connection: Connection, event: ConnectionEvent, now: Long = clock.nowSeconds(), isWaiting: Boolean = false): Connection {
        val next = connection.after(event, now, isWaiting)
        if (next !== connection) writeConnection(store, next)
        return next
    }

    private suspend fun read(fragment: Fragment, user: Long?, trigger: String, reserve: suspend () -> Boolean = { true }): ReadKind {
        val reply = scheduler.request(Domain.SIPAKAMASE, Outgoing(fragment.url, "GET", trigger = trigger, reserve = reserve)).reply
        val page = reply?.let { readReply(fragment, it) } ?: PageRead(ReadKind.FAILED)
        turn.run {
            // Disconnected, or another account came, while the page was on its way: nothing of it is kept.
            if (isSipakamaseOn(store) && !isAccountPending(store) && currentUser(store) == user) settle(fragment, page)
        }
        return page.kind
    }

    private suspend fun noteAnswer(fragment: Fragment, answer: ReadKind, now: Long) {
        val state = readChecks(store)
        val next = when (answer) {
            ReadKind.OK, ReadKind.CHANGED -> state.copy(answeredAt = state.answeredAt + (fragment to now), failedAt = null)
            ReadKind.LOGIN -> state.copy(failedAt = null)
            ReadKind.FAILED -> state.copy(failedAt = now)
        }
        writeChecks(store, next)
    }

    private suspend fun settle(fragment: Fragment, page: PageRead) {
        val now = clock.nowSeconds()
        val connection = readConnection(store)
        noteAnswer(fragment, page.kind, now)
        when (page.kind) {
            ReadKind.OK -> {
                val before = readSipakamaseData(store)
                val after = withFragment(before, fragment, page.parts, now)
                store.writeJson(SIPAKAMASE_DATA_KEY, after)
                tellNews(store, before, after, now)
                changeSessionLog(store) { it.signedIn(now) }
                move(connection, ConnectionEvent.READ_OK, now, after.isWaiting)
            }
            ReadKind.LOGIN -> {
                changeSessionLog(store) { it.loginPage(now) }
                move(connection, ConnectionEvent.LOGIN_PAGE, now)
            }
            ReadKind.CHANGED -> move(connection, ConnectionEvent.READ_CHANGED, now)
            ReadKind.FAILED -> Unit
        }
    }
}

/** For the watch plan: null while there is nothing to keep, so the worker sends nothing. */
public suspend fun readKeepPlan(store: KeyValueStore, clock: Clock): KeepPlan? {
    val connection = readConnection(store)
    val switches = sourcesOf(readRemoteConfig(store)).sipakamase
    if (!switches.enabled || !switches.keep || !connection.isKept || isAccountPending(store)) return null
    val keeper = readKeeper(store)
    val today = clock.localDate()
    val pace = keepPace(readSipakamaseSessionLog(store), switches.keepIntervalMinutes)
    return KeepPlan(pace.intervalMin, keeper.next, keeper.ownOn(today), today, keeper.lastAutoAt ?: 0)
}
