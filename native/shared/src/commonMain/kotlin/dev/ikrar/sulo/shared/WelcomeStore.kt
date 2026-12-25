package dev.ikrar.sulo.shared

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone

public object WelcomeTexts {
    public const val TITLE: String = "Selamat datang kembali"
    public const val CLOSE: String = "Tutup"
    public const val READING: String = "Memperbarui"
    internal const val NOTHING = "Tidak ada yang terlewat."
    internal const val SIGN_IN = "Masuk lagi untuk melihat yang baru."
    internal const val UNREACHABLE = "Yang baru menyusul saat tersambung."
    internal fun stopped(day: String) = "Sulo istirahat sejak $day."
    internal fun late(tasks: Int) = "$tasks tugas terlambat"

    /** Never which grades, only how many. */
    internal fun fresh(tasks: Int, grades: Int, all: Int): String = when {
        tasks > 0 && grades > 0 -> "$tasks tugas dan $grades nilai baru"
        tasks > 0 -> "$tasks tugas baru"
        grades > 0 -> "$grades nilai baru"
        else -> "$all kabar baru"
    }
}

/** How the first read after the pause ended. */
public enum class WelcomeEnd { READ, SIGN_IN, UNREACHABLE }

public fun interface WelcomeRead {
    public suspend fun read(): WelcomeEnd
}

public enum class WelcomeLook { READING, GLAD, CALM }

public enum class WelcomeAct(public val label: String) {
    NEWS("Lihat kabar"), TASKS("Lihat tugas"), START("Mulai"), SIGN_IN("Masuk ke SIKOLA")
}

/** [late]: a second line, for deadlines that went by meanwhile. [act] null: still reading, so nothing to press yet. */
public data class WelcomeState(val look: WelcomeLook, val line: String, val late: String = "", val act: WelcomeAct? = null) {
    val button: String get() = act?.label.orEmpty()
}

/**
 * "Selamat datang kembali", once after every pause. Sulo stops all its checks when it was not opened for [PAUSE_DAYS];
 * this says so, and what came meanwhile. Called from the main thread only.
 */
public class WelcomeStore(
    private val tasks: TaskListStore,
    private val news: NewsStore,
    private val clock: SuloClock,
    private val zone: TimeZone,
    private val scope: CoroutineScope,
    /** When Sulo was last on the screen. Null: never before. */
    private var openedAt: Long?,
    private val signedIn: () -> Boolean,
    private val reader: WelcomeRead,
) {
    private var since: Long? = null
    private var end: WelcomeEnd? = null
    private var awake = false
    private var waking: Job? = null
    private val mutable = MutableStateFlow<WelcomeState?>(null)
    public val state: StateFlow<WelcomeState?> = mutable.asStateFlow()

    init {
        back()
    }

    /** For Swift, which needs something to draw before the first [observe] call comes back. */
    public fun current(): WelcomeState? = state.value

    /** For Swift, which cannot collect a flow by itself. */
    public fun observe(onState: (WelcomeState?) -> Unit): Subscription {
        val job = state.onEach { onState(it) }.launchIn(scope)
        return Subscription { job.cancel() }
    }

    public fun away() {
        openedAt = clock.now()
    }

    /** On the screen, at the start and every time after. */
    public fun back() {
        val now = clock.now()
        val last = openedAt
        openedAt = now
        if (last == null || now - last < PAUSE_S || !signedIn()) return
        since = last
        end = null
        awake = false
        waking?.cancel()
        waking = null
        publish()
        scope.launch {
            end = try {
                reader.read()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                WelcomeEnd.UNREACHABLE
            }
            publish()
        }
    }

    /** Nothing covers it any more. Only from here on Sulo wakes, and what was found waits for that. */
    public fun seen() {
        if (since == null || waking != null) return
        waking = scope.launch {
            delay(WelcomeMotion.AWAKE_MS.toLong())
            awake = true
            publish()
        }
    }

    /** Closed, or never wanted: a notification or a shared file led somewhere else. The read goes on. */
    public fun leave() {
        since = null
        publish()
    }

    private fun publish() {
        mutable.value = since?.let(::build)
    }

    private fun build(since: Long): WelcomeState = when (end.takeIf { awake }) {
        null -> WelcomeState(WelcomeLook.READING, WelcomeTexts.stopped(dateLabel(localDate(since + PAUSE_S, zone), localDate(clock.now(), zone))))
        WelcomeEnd.SIGN_IN -> WelcomeState(WelcomeLook.CALM, WelcomeTexts.SIGN_IN, act = WelcomeAct.SIGN_IN)
        WelcomeEnd.UNREACHABLE -> WelcomeState(WelcomeLook.CALM, WelcomeTexts.UNREACHABLE, act = WelcomeAct.START)
        WelcomeEnd.READ -> found(since)
    }

    /** Since Sulo was last opened, and not since it stopped: what came in the days between was not seen either. */
    private fun found(since: Long): WelcomeState {
        val now = clock.now()
        val late = tasks.open().count { task -> task.due?.let { it in since until now } == true }.let { if (it > 0) WelcomeTexts.late(it) else "" }
        // A new task that is over already is late or done, and not new.
        val fresh = news.unseenSince(since).filterNot { it.kind == NewsKind.TASK && isOver(it, now) }
        if (fresh.isEmpty()) {
            return if (late.isEmpty()) WelcomeState(WelcomeLook.CALM, WelcomeTexts.NOTHING, act = WelcomeAct.START)
            else WelcomeState(WelcomeLook.CALM, late, act = WelcomeAct.TASKS)
        }
        val line = WelcomeTexts.fresh(fresh.count { it.kind == NewsKind.TASK }, fresh.count { it.kind == NewsKind.GRADE || it.kind == NewsKind.FINAL_GRADE }, fresh.size)
        return WelcomeState(WelcomeLook.GLAD, line, late, WelcomeAct.NEWS)
    }

    private fun isOver(news: News, now: Long): Boolean {
        val task = news.taskId?.let(tasks::find)
        val due = if (task != null) task.due else news.due
        return task?.done == true || (due != null && due < now)
    }

    public companion object {
        public const val PAUSE_DAYS: Int = 14
        private const val PAUSE_S = PAUSE_DAYS * 86_400L

        /** The trial: away for 17 days, and nothing is asked anywhere. */
        public fun sample(tasks: TaskListStore, news: NewsStore, notices: NoticeStore, entry: EntryStore, clock: SuloClock, start: SampleWelcome): WelcomeStore {
            val zone = TimeZone.currentSystemDefault()
            val last = (clock.now() - 17 * 86_400L).takeIf { start != SampleWelcome.NONE }
            return WelcomeStore(tasks, news, clock, zone, MainScope(), last, { entry.current().open }) { start.read(tasks, news, notices, clock.now(), zone) }
        }
    }
}
