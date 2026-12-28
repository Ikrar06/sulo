package dev.ikrar.sulo.core.sipakamase

import dev.ikrar.sulo.core.account.isAccountPending
import dev.ikrar.sulo.core.model.Change
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.net.Domain
import dev.ikrar.sulo.core.net.Outgoing
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.radar.logNews
import dev.ikrar.sulo.core.remote.SipakamaseSwitches
import dev.ikrar.sulo.core.remote.readRemoteConfig
import dev.ikrar.sulo.core.remote.sourcesOf
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.time.Clock
import dev.ikrar.sulo.core.time.localDate

/** A page is a few kilobytes. */
private const val MAX_BODY = 512 * 1024

/** For a worker that only keeps the session: what an answer means. Its content is then dropped. */
public fun sipakamaseAnswer(fragment: Fragment, reply: HttpReply): ReadKind = readReply(fragment, reply).kind

internal fun readReply(fragment: Fragment, reply: HttpReply): PageRead = when {
    reply.kind != HttpReplyKind.ANSWER -> PageRead(ReadKind.FAILED)
    reply.isRedirect || reply.status == 401 || reply.status == 403 -> PageRead(ReadKind.LOGIN)
    reply.status != 200 -> PageRead(ReadKind.FAILED)
    reply.body.length > MAX_BODY -> PageRead(ReadKind.CHANGED)
    else -> readPage(fragment, reply.body)
}

public class KeepResult internal constructor(/** Why nothing was sent; null when a page was asked for. */ public val wait: KeepWait?, public val answer: ReadKind? = null)

public enum class RefreshKind { OFF, PAUSED, WAIT, DONE }

public class RefreshResult internal constructor(
    public val kind: RefreshKind,
    /** WAIT: when it works again. */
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
    /** On opening the app: the next page in turn, when one is due. */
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
            val keeper = readKeeper(store)
            keeper.refreshWait(now)?.let { return@run RefreshResult(RefreshKind.WAIT, retryAt = it) }
            writeKeeper(store, keeper.copy(lastRefreshAt = now, lastAutoAt = now))
            user = ready.userId
            null
        }
        return refused ?: readAll(user)
    }

    /** Right after a sign-in: whether SIPAKAMASE now shows a page of the student. */
    internal suspend fun confirmSession(): ReadKind = read(Fragment.RUNNING, currentUser(store), "sipakamase-sign-in")

    private suspend fun readAll(user: Long?): RefreshResult {
        for ((done, fragment) in Fragment.entries.withIndex()) {
            val answer = read(fragment, user, "sipakamase-refresh")
            if (answer != ReadKind.OK) return RefreshResult(RefreshKind.DONE, pages = done, stoppedBy = answer)
        }
        return RefreshResult(RefreshKind.DONE, pages = Fragment.entries.size)
    }

    /** The app was closed for a week: nothing is read until the user asks. */
    public suspend fun pauseAfterIdle(): Unit = turn.run {
        if (isSipakamaseOn(store)) move(readConnection(store), ConnectionEvent.IDLE_DAYS)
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

    private suspend fun read(fragment: Fragment, user: Long?, trigger: String): ReadKind {
        val reply = scheduler.request(Domain.SIPAKAMASE, Outgoing(fragment.url, "GET", trigger = trigger)).reply
        val page = reply?.let { readReply(fragment, it) } ?: PageRead(ReadKind.FAILED)
        turn.run {
            // Disconnected, or another account came, while the page was on its way: nothing of it is kept.
            if (isSipakamaseOn(store) && !isAccountPending(store) && currentUser(store) == user) settle(fragment, page)
        }
        return page.kind
    }

    private suspend fun settle(fragment: Fragment, page: PageRead) {
        val now = clock.nowSeconds()
        val connection = readConnection(store)
        when (page.kind) {
            ReadKind.OK -> {
                val before = readSipakamaseData(store)
                val after = withFragment(before, fragment, page.parts, now)
                store.writeJson(SIPAKAMASE_DATA_KEY, after)
                val news = statusNews(before, after, now)
                if (news.isNotEmpty()) writeNews(store, readNews(store) + news)
                logNews(store, news.map { Change(ChangeKind.ACTIVITY_STATUS, name = it.name, toName = it.to, key = "${it.at}:${it.name}") }, now)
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
