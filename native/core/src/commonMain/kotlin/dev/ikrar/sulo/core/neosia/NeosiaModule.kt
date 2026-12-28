package dev.ikrar.sulo.core.neosia

import dev.ikrar.sulo.core.calendar.AcademicEvent
import dev.ikrar.sulo.core.calendar.EventCategory
import dev.ikrar.sulo.core.net.roundHalfUp
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.radar.dropNews
import dev.ikrar.sulo.core.secret.SecretKeeper
import dev.ikrar.sulo.core.signin.SignInSite
import dev.ikrar.sulo.core.signin.forgetSignIn
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.time.Clock
import dev.ikrar.sulo.core.time.addDays
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

internal const val NEOSIA_MODULE_KEY = "global:neosia"
private const val INVITE_KEY = "global:neosiaInvite"
private const val VISIT_KEY = "${NEOSIA_DATA_PREFIX}lastVisitAt"
private const val SIGNED_IN_KEY = "${NEOSIA_DATA_PREFIX}signedIn"
private const val SESSION_LOG_KEY = "${NEOSIA_DATA_PREFIX}sessionLog"
private const val SESSION_LOG_MAX = 60
private const val DAY = 86_400L
private const val HOUR = 3_600L

@Serializable
private data class ModuleState(val enabled: Boolean, val changedAt: Long?)

/** Off until the student connects NEOSIA. */
public suspend fun isNeosiaOn(store: KeyValueStore): Boolean = store.readJson<ModuleState>(NEOSIA_MODULE_KEY)?.enabled == true

/** What opening one of NEOSIA's pages showed. */
public enum class PageResult {
    /** Data came in, or the login was left. */
    SIGNED_IN,

    /** The page landed on NEOSIA's login. */
    NEEDS_LOGIN,

    /** Closed by hand: that says nothing about the session. */
    CLOSED,
}

@Serializable
public enum class NeosiaSessionEvent {
    @SerialName("signed_in") SIGNED_IN,
    @SerialName("needs_login") NEEDS_LOGIN,
}

@Serializable
public enum class SeenBy {
    @SerialName("tap") TAP,
    @SerialName("visit") VISIT,
}

@Serializable
public data class NeosiaSessionEntry(val at: Long, val event: NeosiaSessionEvent, val via: SeenBy)

/** The switch of the NEOSIA module and what it remembers about the session. Times and events only. */
public class NeosiaModule(private val store: KeyValueStore, private val clock: Clock, private val turn: StoreTurn) {
    public suspend fun connect(): Unit = turn.run { store.writeJson(NEOSIA_MODULE_KEY, ModuleState(enabled = true, changedAt = clock.nowSeconds())) }

    /** Deletes everything from NEOSIA, its password too. The app clears the cookies of its web view itself. */
    public suspend fun disconnect(secrets: SecretKeeper) {
        try {
            forgetSignIn(secrets, SignInSite.NEOSIA)
        } finally {
            forgetData()
        }
    }

    private suspend fun forgetData(): Unit = turn.run {
        val keys = store.keys(NEOSIA_DATA_PREFIX)
        if (keys.isNotEmpty()) store.remove(keys)
        dropNews(store, NEOSIA_NEWS)
        store.writeJson(NEOSIA_MODULE_KEY, ModuleState(enabled = false, changedAt = clock.nowSeconds()))
    }

    public suspend fun note(result: PageResult, via: SeenBy): Unit = turn.run {
        if (result == PageResult.CLOSED) return@run
        val isSignedIn = result == PageResult.SIGNED_IN
        val event = if (isSignedIn) NeosiaSessionEvent.SIGNED_IN else NeosiaSessionEvent.NEEDS_LOGIN
        store.writeJson(SESSION_LOG_KEY, (sessionLog() + NeosiaSessionEntry(clock.nowSeconds(), event, via)).takeLast(SESSION_LOG_MAX))
        if (isSignedIn) store.writeJson(SIGNED_IN_KEY, true) else store.remove(listOf(SIGNED_IN_KEY))
    }

    public suspend fun wasSignedIn(): Boolean = store.readJson<Boolean>(SIGNED_IN_KEY) == true

    public suspend fun sessionLog(): List<NeosiaSessionEntry> = store.readJson<List<NeosiaSessionEntry>>(SESSION_LOG_KEY).orEmpty()

    public suspend fun lastVisitAt(): Long? = store.readJson<Long>(VISIT_KEY)

    /** Before the visit, so one that fails is not tried again at once. */
    public suspend fun noteVisit(): Unit = turn.run { store.writeJson(VISIT_KEY, clock.nowSeconds()) }
}

/** Each session in hours, from the first time it was seen alive to the next login page. */
public fun neosiaSessionHours(log: List<NeosiaSessionEntry>): List<Double> {
    var start: Long? = null
    return log.mapNotNull { entry ->
        val began = start
        when {
            entry.event == NeosiaSessionEvent.SIGNED_IN -> null.also { start = began ?: entry.at }
            began == null -> null
            else -> (roundHalfUp((entry.at - began) / 3600.0 * 10) / 10.0).also { start = null }
        }
    }
}

/** NEOSIA's data changes daily while the KRS is open and grades are entered, hardly at other times. */
internal fun isBusyPeriod(events: List<AcademicEvent>, today: String): Boolean =
    events.any { (it.category == EventCategory.KRS || it.category == EventCategory.GRADES) && today in it.start..it.lastDay }

/** An app is opened at a slightly different time each day. */
private const val VISIT_SLACK = 2 * HOUR

/**
 * Whether opening the app may open NEOSIA's home once in a hidden web view. [isAllowed] is the student's own choice,
 * the remote switch and the module together.
 */
public fun isNeosiaVisitDue(isAllowed: Boolean, lastVisitAt: Long?, now: Long, today: String, events: List<AcademicEvent>): Boolean {
    if (!isAllowed) return false
    val gap = if (isBusyPeriod(events, today)) DAY else 7 * DAY
    return lastVisitAt == null || now - lastVisitAt >= gap - VISIT_SLACK
}

/** "Nanti saja" on the card that offers NEOSIA. */
@Serializable
public data class InviteDismissal(@SerialName("dismissedAt") val at: Long?, /** The local day. */ @SerialName("dismissedDay") val day: String?)

public suspend fun readInviteDismissal(store: KeyValueStore): InviteDismissal? = store.readJson<InviteDismissal>(INVITE_KEY)

public suspend fun dismissInvite(store: KeyValueStore, now: Long, today: String): Unit = store.writeJson(INVITE_KEY, InviteDismissal(now, today))

private const val INVITE_PAUSE = 30 * DAY
private const val INVITE_KRS_DAYS = 14

/** While NEOSIA is not connected: again after 30 days, or once when a KRS window comes within 14 days. */
public fun showsInvite(dismissal: InviteDismissal?, now: Long, today: String, events: List<AcademicEvent>): Boolean {
    if (dismissal?.at == null || now - dismissal.at >= INVITE_PAUSE) return true
    return events.filter { it.category == EventCategory.KRS }.any { window ->
        val from = addDays(window.start, -INVITE_KRS_DAYS)
        today in from..window.lastDay && (dismissal.day == null || dismissal.day < from)
    }
}
