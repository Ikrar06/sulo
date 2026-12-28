package dev.ikrar.sulo.core.neosia

import dev.ikrar.sulo.core.account.isAccountPending
import dev.ikrar.sulo.core.calendar.AcademicEvent
import dev.ikrar.sulo.core.calendar.EventCategory
import dev.ikrar.sulo.core.check.CheckCause
import dev.ikrar.sulo.core.json.parseJson
import dev.ikrar.sulo.core.net.Domain
import dev.ikrar.sulo.core.net.Outgoing
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.remote.readRemoteConfig
import dev.ikrar.sulo.core.request.NativeLimits
import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.signin.AutoSignIn
import dev.ikrar.sulo.core.signin.NeosiaReadKind
import dev.ikrar.sulo.core.signin.SignInSite
import dev.ikrar.sulo.core.signin.SignInState
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.time.Clock
import dev.ikrar.sulo.core.time.localDate
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

private const val READS_KEY = "${NEOSIA_DATA_PREFIX}reads"
private const val HOUR = 3_600L
private const val DAY = 24 * HOUR

/** A phone wakes a little early at times. */
private const val SLACK = 300L

/** How long an answer that made no sense is left alone, unless the student asks. */
private const val ODD_GAP = HOUR

/** A whole transcript is far below this. */
private const val MAX_BODY = 4 * 1024 * 1024

/** How old an answer may get; [busy] while the KRS, the grades or the appeals are open. */
private enum class Reading(val endpoint: NeosiaEndpoint, val busy: Long, val calm: Long, /** What the student opens Sulo for. */ val isMain: Boolean) {
    TRANSCRIPT(NeosiaEndpoint.TRANSCRIPT, 3 * HOUR, DAY, isMain = true),
    KRS(NeosiaEndpoint.KRS, 3 * HOUR, DAY, isMain = true),
    KRS_WINDOWS(NeosiaEndpoint.KRS_WINDOWS, DAY, 7 * DAY, isMain = false),
    SEMESTERS(NeosiaEndpoint.SEMESTERS, DAY, 7 * DAY, isMain = false),
}

@Serializable
private data class ReadsState(
    /** The local day of [count]. */
    val day: String = "",
    val count: Int = 0,
    val pulledAt: Long = 0,
    /** By endpoint: the last answer that could be read, and the last answer at all. */
    val readAt: Map<String, Long> = emptyMap(),
    val answeredAt: Map<String, Long> = emptyMap(),
) {
    fun countOn(today: String): Int = if (day == today) count else 0
}

public enum class NeosiaCheckKind {
    /** "Masuk otomatis" is off for NEOSIA, or stopped: nothing was asked. */
    OFF,

    /** Everything is new enough, or it was pulled down again too soon. */
    FRESH,
    READ,

    /** No connection, or NEOSIA is in trouble. What was read before stays. */
    NOT_REACHED,

    /** NEOSIA stays closed although Sulo could sign in, or it has to wait. */
    CLOSED,
}

public class NeosiaCheck internal constructor(
    public val kind: NeosiaCheckKind,
    /** What was read, also when it stopped early. */
    public val read: List<NeosiaEndpoint> = emptyList(),
    /** How many pieces of news it brought. */
    public val news: Int = 0,
)

/**
 * Reads NEOSIA itself for a student who switched "Masuk otomatis" on: four addresses, one after the other, and only the
 * projected part of an answer is ever kept. Without it this never sends anything. One per app.
 */
public class NeosiaReads(
    private val scheduler: Scheduler,
    private val signIn: AutoSignIn,
    private val store: KeyValueStore,
    private val clock: Clock,
    private val turn: StoreTurn,
    /** The academic calendar's events. */
    private val events: suspend () -> List<AcademicEvent>,
) {
    private val inbox = NeosiaInbox(store, clock, turn)
    private val oneCheck = Mutex()

    /** After each check of SIKOLA, with its cause, so the phone never wakes up for this alone. */
    internal suspend fun check(cause: CheckCause): NeosiaCheck = oneCheck.withLock {
        val user = currentUser(store)
        if (user == null || !mayRead()) return@withLock NeosiaCheck(NeosiaCheckKind.OFF)
        val due = due(cause)
        if (due.isEmpty()) return@withLock NeosiaCheck(NeosiaCheckKind.FRESH)
        if (cause == CheckCause.PULLED) change { it.copy(pulledAt = clock.nowSeconds()) }

        val stored = mutableListOf<TakenRead>()
        var stopped: NeosiaCheckKind? = null
        for (endpoint in due) {
            val answer = signIn.readNeosia { token -> ask(endpoint, token, cause) }
            stopped = when (answer.kind) {
                NeosiaReadKind.ANSWERED -> null
                NeosiaReadKind.NOT_REACHED -> NeosiaCheckKind.NOT_REACHED
                NeosiaReadKind.CLOSED -> NeosiaCheckKind.CLOSED
            }
            if (stopped != null) break
            keep(endpoint, checkNotNull(answer.reply), user)?.let { stored += it }
        }
        NeosiaCheck(stopped ?: NeosiaCheckKind.READ, stored.map { it.stored.endpoint }, stored.sumOf { it.news })
    }

    private suspend fun mayRead(): Boolean =
        signIn.state(SignInSite.NEOSIA) == SignInState.ON && isNeosiaOn(store) && readRemoteConfig(store).enabled && !isAccountPending(store)

    private suspend fun due(cause: CheckCause): List<NeosiaEndpoint> {
        val now = clock.nowSeconds()
        val today = clock.localDate()
        val state = readState()
        val isPulled = cause == CheckCause.PULLED
        if (state.countOn(today) >= limitFor(cause)) return emptyList()
        if (isPulled && now - state.pulledAt in 0 until NativeLimits.PULL_REFRESH_GAP_SEC) return emptyList()
        val isBusy = isBusyNow(today)
        return Reading.entries.filter { reading ->
            val slot = if (isBusy) reading.busy else reading.calm
            // A clock that was set back must not keep anything waiting for months.
            fun isOlder(at: Long?, gap: Long) = at == null || now - at !in 0 until gap
            when {
                isPulled && reading.isMain -> true
                !isPulled && !isOlder(state.answeredAt[reading.endpoint.id], ODD_GAP - SLACK) -> false
                cause == CheckCause.OPENED && reading.isMain && isBusy -> isOlder(state.readAt[reading.endpoint.id], HOUR)
                else -> isOlder(state.readAt[reading.endpoint.id], slot - SLACK)
            }
        }.map { it.endpoint }
    }

    /** The calendar's word or NEOSIA's own: a faculty may open the KRS on days of its own. */
    private suspend fun isBusyNow(today: String): Boolean {
        val events = events()
        return isBusyPeriod(events, today) || events.any { it.category == EventCategory.APPEAL && today in it.start..it.lastDay } ||
            krsWindows(readNeosia(store)).any { today in it.start..it.end }
    }

    private fun limitFor(cause: CheckCause): Int =
        if (cause == CheckCause.PULLED) NativeLimits.CAMPUS_DAILY_READS else NativeLimits.CAMPUS_AUTO_READS

    private suspend fun ask(endpoint: NeosiaEndpoint, token: Secret, cause: CheckCause): HttpReply? = scheduler.request(
        Domain.NEOSIA,
        Outgoing(
            endpoint.url, "GET", trigger = "neosia-${cause.name.lowercase()}", reserve = { count(limitFor(cause)) }, accept = "application/json", bearer = token,
        ),
    ).reply

    /** Every request counts, also one that is asked again after signing in. */
    private suspend fun count(limit: Int): Boolean {
        val today = clock.localDate()
        val used = readState().countOn(today)
        if (used < limit) change { it.copy(day = today, count = used + 1) }
        return used < limit
    }

    /** The raw answer ends here: only its projection goes on. */
    private suspend fun keep(endpoint: NeosiaEndpoint, reply: HttpReply, user: Long): TakenRead? {
        val now = clock.nowSeconds()
        val answer = reply.body.takeIf { reply.status == 200 && it.length <= MAX_BODY }?.let(::parseJson) as? JsonObject
        val stored = answer?.let { inbox.takeRead(endpoint, projectNeosia(endpoint, it), user) }
        if (isNeosiaOn(store)) {
            change { state ->
                val readAt = if (stored != null) state.readAt + (endpoint.id to now) else state.readAt
                state.copy(readAt = readAt, answeredAt = state.answeredAt + (endpoint.id to now))
            }
        }
        return stored
    }

    private suspend fun readState(): ReadsState = store.readJson<ReadsState>(READS_KEY) ?: ReadsState()

    private suspend fun change(change: (ReadsState) -> ReadsState): Unit = turn.run { store.writeJson(READS_KEY, change(readState())) }
}
