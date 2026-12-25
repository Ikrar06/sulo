package dev.ikrar.sulo.shared

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/** [COVERED]: out of sight, so that the phone's list of apps shows nothing of it. [NO_LOCK]: the phone's own lock was taken off. */
public enum class LockShows { OPEN, COVERED, LOCKED, NO_LOCK }

/** [asks] goes up each time the phone should put its question. */
public data class LockState(val shows: LockShows, val asks: Int)

/** Sulo behind the phone's own lock. The phone asks and answers; no code or finger ever comes here. Main thread only. */
public class LockStore(private val you: YouStore, private val clock: SuloClock, private val scope: CoroutineScope) {
    /** Swift knows no scopes, and has no default values either. */
    public constructor(you: YouStore, clock: SuloClock) : this(you, clock, MainScope())

    private var leftAt: Long? = null
    private var asks = 0
    private val mutable = MutableStateFlow(LockState(if (on) LockShows.LOCKED else LockShows.OPEN, 0))
    public val state: StateFlow<LockState> = mutable.asStateFlow()

    private val on get() = you.current().settings.lock

    init {
        // Switched off, or everything erased: there is nothing left to guard.
        you.state.onEach { if (!on && state.value.shows != LockShows.OPEN) show(LockShows.OPEN) }.launchIn(scope)
    }

    /** For Swift, which needs something to draw before the first [observe] call comes back. */
    public fun current(): LockState = state.value

    /** For Swift, which cannot collect a flow by itself. */
    public fun observe(onState: (LockState) -> Unit): Subscription {
        val job = state.onEach { onState(it) }.launchIn(scope)
        return Subscription { job.cancel() }
    }

    /** Out of sight, also behind the phone's own question. */
    public fun away() {
        if (!on || state.value.shows != LockShows.OPEN) return
        leftAt = clock.now()
        show(LockShows.COVERED)
    }

    /** In view again. A file picker or the camera of another app takes a moment too: that is no reason to ask. */
    public fun back() {
        if (state.value.shows != LockShows.COVERED) return
        val gone = clock.now() - (leftAt ?: 0)
        // A clock that was set back proves nothing.
        if (gone in 0 until GRACE_S) show(LockShows.OPEN) else ask()
    }

    public fun ask() {
        if (!on) return
        asks++
        show(LockShows.LOCKED)
    }

    /** What the phone answered. [hasLock] false: there is nothing on it any more to ask with. */
    public fun answered(right: Boolean, hasLock: Boolean) {
        if (state.value.shows == LockShows.OPEN) return
        show(if (!hasLock) LockShows.NO_LOCK else if (right) LockShows.OPEN else LockShows.LOCKED)
    }

    private fun show(shows: LockShows) {
        mutable.value = LockState(shows, asks)
    }

    public companion object {
        /** Seconds. */
        public const val GRACE_S: Long = 30
    }
}
