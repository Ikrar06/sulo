package dev.ikrar.sulo.core.check

import dev.ikrar.sulo.core.account.isAccountPending
import dev.ikrar.sulo.core.model.SkipReason
import dev.ikrar.sulo.core.model.SyncOutcome
import dev.ikrar.sulo.core.model.SyncResult
import dev.ikrar.sulo.core.neosia.NeosiaCheck
import dev.ikrar.sulo.core.neosia.NeosiaReads
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.remote.PublicData
import dev.ikrar.sulo.core.remote.SkyPictures
import dev.ikrar.sulo.core.signin.AutoSignIn
import dev.ikrar.sulo.core.signin.SignInKind
import dev.ikrar.sulo.core.signin.SignInSite
import dev.ikrar.sulo.core.sipakamase.SipakamaseCheck
import dev.ikrar.sulo.core.sipakamase.SipakamaseCheckKind
import dev.ikrar.sulo.core.sipakamase.SipakamaseReads
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.sync.SikolaReads
import dev.ikrar.sulo.core.sync.SyncListener
import dev.ikrar.sulo.core.time.Clock
import dev.ikrar.sulo.core.watch.HoldReason
import dev.ikrar.sulo.core.watch.RemoteState
import dev.ikrar.sulo.core.watch.holdReason
import dev.ikrar.sulo.core.watch.markOpened
import dev.ikrar.sulo.core.watch.pauseIfIdle
import dev.ikrar.sulo.core.watch.readIdlePause
import dev.ikrar.sulo.core.watch.workerConfig

public enum class RoundKind {
    CHECKED,

    /** Nobody is signed in, or another account waits for the user's answer. */
    NO_ACCOUNT,

    /** Sulo was not opened for two weeks: nothing is asked of any site until it is. */
    PAUSED,

    /** "Pantau tugas baru" is off. */
    NOT_WATCHING,

    /** The public config does not allow it now; [CheckRound.hold] says why. Only the config is read. */
    HELD,
}

public class CheckRound internal constructor(
    public val kind: RoundKind,
    public val hold: HoldReason? = null,
    /** PAUSED: only the first time, and then the one notification is due. */
    public val isPauseNews: Boolean = false,
    /** CHECKED: the answer of each site. They stand alone: trouble at one leaves the others as they are. */
    public val sikola: SyncOutcome? = null,
    public val neosia: NeosiaCheck? = null,
    public val sipakamase: SipakamaseCheck? = null,
)

/** The three sites and the public files, each with the same store, clock and turn as this. */
public class PhoneSites(
    internal val sikola: SikolaReads,
    internal val neosia: NeosiaReads,
    internal val sipakamase: SipakamaseReads,
    internal val signIn: AutoSignIn,
    internal val public: PublicData,
    /** Null: this app shows no other skies. */
    internal val skies: SkyPictures? = null,
)

/**
 * The one way in which the phone looks for something new, so that Android and iPhone cannot differ in what is allowed or
 * in what order it happens. One per app. nextCheckSeconds says when the next round comes.
 */
public class PhoneChecks(
    private val sites: PhoneSites,
    private val store: KeyValueStore,
    private val clock: Clock,
    private val turn: StoreTurn,
    /** "Pantau tugas baru". */
    private val isWatching: suspend () -> Boolean,
    /** This version of the app, for a required update; null: not compared. */
    private val installedCode: Int? = null,
) {
    /** When the app comes to the screen, before its first [check]. Gives the opening before, for "Kembali ke Sulo"; null for the first. */
    public suspend fun opened(): Long? = turn.run {
        sites.sipakamase.wakeUp()
        markOpened(store, clock.nowSeconds())
    }

    public suspend fun check(cause: CheckCause, wantsCourseList: Boolean = false, listener: SyncListener? = null): CheckRound {
        if (cause == CheckCause.BACKGROUND) {
            stopInBackground()?.let { return it }
            return round(cause, wantsCourseList, listener)
        }
        opened()
        return round(cause, wantsCourseList, listener).also {
            // After the student's own data, which must not wait for it.
            if (cause == CheckCause.OPENED) sites.public.refreshConfig(isOpened = true) else sites.public.refreshWatchConfig()
            sites.public.refreshCalendar(isOpened = cause == CheckCause.OPENED)
            if (cause == CheckCause.OPENED) sites.skies?.refresh()
        }
    }

    private suspend fun stopInBackground(): CheckRound? {
        if (currentUser(store) == null || isAccountPending(store)) return CheckRound(RoundKind.NO_ACCOUNT)
        // In one turn with the marker of an opening: a pause must not be written over someone who just came back.
        val pause = turn.run {
            val isNews = pauseIfIdle(store, clock.nowSeconds())
            if (readIdlePause(store) != null) CheckRound(RoundKind.PAUSED, isPauseNews = isNews) else null
        }
        if (pause != null) return pause
        if (!isWatching()) return CheckRound(RoundKind.NOT_WATCHING)
        val config = sites.public.refreshWatchConfig()
        val now = clock.nowSeconds()
        val hold = holdReason(RemoteState(now, lastAppAt = now, configOkAt = config.okAt ?: 0, config = workerConfig(config), installedCode = installedCode))
        if (hold != null) return CheckRound(RoundKind.HELD, hold)
        sites.public.refreshCalendar(isOpened = false)
        return null
    }

    private suspend fun round(cause: CheckCause, wantsCourseList: Boolean, listener: SyncListener?): CheckRound {
        sites.signIn.renewEnded()
        var sikola = sites.sikola.check(cause, wantsCourseList, listener)
        val neosia = sites.neosia.check(cause)
        var sipakamase = sites.sipakamase.check(cause)
        // A session that turned out to be over just now: sign in where that is switched on, and look once more.
        if (sikola.isSignedOut || sipakamase.kind == SipakamaseCheckKind.NEEDS_LOGIN) {
            val again = sites.signIn.renewEnded().filterValues { it.kind == SignInKind.SIGNED_IN }.keys
            if (SignInSite.SIKOLA in again) sikola = sites.sikola.check(cause, wantsCourseList, listener)
            if (SignInSite.SIPAKAMASE in again) sipakamase = sites.sipakamase.check(cause)
        }
        return CheckRound(RoundKind.CHECKED, sikola = sikola, neosia = neosia, sipakamase = sipakamase)
    }

    private val SyncOutcome.isSignedOut: Boolean
        get() = status == SyncResult.SESSION_EXPIRED || reason == SkipReason.SESSION_EXPIRED
}
