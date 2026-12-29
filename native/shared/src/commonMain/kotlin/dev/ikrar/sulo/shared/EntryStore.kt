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

/** The first reading after a sign-in: it fills the stores and tells each part as it is done. False: nothing came. */
public fun interface FirstRead {
    public suspend fun read(done: (ReadPart, String) -> Unit): Boolean
}

/**
 * From the opening to "Semua siap", and signing in again later. The official pages are the phone's to show: this only says
 * whose page is open, and is told how it ended. Called from the main thread only.
 */
public class EntryStore(
    private val stores: SuloStores,
    private val you: YouStore,
    private val clock: SuloClock,
    private val zone: TimeZone,
    private val scope: CoroutineScope,
    private val reader: FirstRead,
    /** NEOSIA or SIPAKAMASE was just connected: what its page told goes into the stores. */
    private val connect: (Account) -> Unit,
    private var flow: EntryFlow,
) {
    private var signIn: Account? = null
    private var other = false
    private var done: Map<ReadPart, String> = emptyMap()
    private var job: Job? = null

    /** The ones that were not running when they were first read; a tick must not move a row to another group. */
    private var olderIds: Set<String> = emptySet()

    private val mutable = MutableStateFlow(build())
    public val state: StateFlow<EntryState> = mutable.asStateFlow()

    init {
        if (flow.step == EntryStep.PREPARING) read()
        group()
        you.state.onEach { left() }.launchIn(scope)
        stores.courses.state.onEach { publish() }.launchIn(scope)
    }

    /** For Swift, which needs something to draw before the first [observe] call comes back. */
    public fun current(): EntryState = state.value

    /** For Swift, which cannot collect a flow by itself. */
    public fun observe(onState: (EntryState) -> Unit): Subscription {
        val job = state.onEach { onState(it) }.launchIn(scope)
        return Subscription { job.cancel() }
    }

    public fun saved(): SavedEntry = SavedEntry(flow.step, flow.mode)

    public fun next() {
        if (flow.step == EntryStep.ACCOUNTS) {
            if (signedIn()) prepare()
            return
        }
        if (state.value.canGoOn) go(flow.next())
    }

    public fun skip(): Unit = go(flow.skip())

    /** False: this is where back leaves the app. */
    public fun back(): Boolean {
        go(flow.back() ?: return false)
        return true
    }

    public fun page(index: Int): Unit = go(flow.page(index))

    // The official pages

    /** Also from "Kamu", long after. */
    public fun openSignIn(account: Account) {
        signIn = account
        go(flow.told(EntryNote.NONE))
    }

    public fun closeSignIn(note: EntryNote = EntryNote.CANCELLED) {
        val sikola = signIn == Account.SIKOLA
        signIn = null
        go(if (sikola) flow.told(note) else flow)
    }

    /** [sameStudent] false: SIKOLA's page let in someone else than whose data is here. */
    public fun signedIn(name: String, sameStudent: Boolean) {
        val account = signIn ?: return
        signIn = null
        if (account == Account.SIKOLA && !sameStudent && flow.step == EntryStep.FINISHED) {
            other = true
            return publish()
        }
        you.connected(account, name)
        if (account != Account.SIKOLA) connect(account)
        go(flow.told(EntryNote.NONE))
    }

    /** The data of the one before goes first, and only then the new one's is read. */
    public fun useOther(name: String) {
        if (!other) return
        other = false
        flow = EntryFlow.start(EntryMode.SWITCHED)
        you.switchTo(name)
        read()
        publish()
    }

    public fun keepOld() {
        other = false
        publish()
    }

    // The first reading

    public fun again(): Unit = prepare()

    public fun withoutData(): Unit = go(flow.withoutData())

    public fun toggleCourse(id: String) {
        val course = stores.courses.all().firstOrNull { it.id == id } ?: return
        stores.courses.follow(id, !course.followed)
    }

    private fun prepare() {
        go(flow.prepare())
        read()
    }

    private fun read() {
        job?.cancel()
        done = emptyMap()
        job = scope.launch {
            val worked = try {
                reader.read { part, line ->
                    done = done + (part to line)
                    publish()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            // Long enough to see the last tick.
            if (worked) delay(LAST_TICK_MS)
            group()
            go(flow.read(worked, stores.courses.all().size))
        }
    }

    private fun group() {
        olderIds = stores.courses.all().filter { !it.followed }.map { it.id }.toSet()
    }

    /** "Keluar dan hapus data" ends here, at the sign-in. */
    private fun left() {
        if (you.current().signedOut && flow.step == EntryStep.FINISHED) {
            job?.cancel()
            signIn = null
            other = false
            flow = EntryFlow.start(EntryMode.AGAIN)
        }
        publish()
    }

    private fun signedIn() = you.current().row(Account.SIKOLA).status == AccountStatus.CONNECTED

    private fun go(next: EntryFlow) {
        flow = next
        publish()
    }

    private fun publish() {
        mutable.value = build()
    }

    private fun build(): EntryState {
        val asks = flow.asks
        val (older, now) = stores.courses.all().byName().partition { it.id in olderIds }
        val chosen = stores.courses.followed().size
        val open = stores.tasks.open()
        val nearest = open.mapNotNull { it.due }.filter { it >= clock.now() }.minOrNull()
        val failed = flow.reading == FirstReading.FAILED
        val settings = you.current().settings
        return EntryState(
            step = flow.step,
            open = flow.step == EntryStep.FINISHED,
            page = EntryFlow.INTRODUCTION.indexOf(flow.step),
            canBack = flow.back() != null,
            canSkip = flow.canSkip,
            at = asks.indexOf(flow.step).coerceAtLeast(0),
            of = if (flow.step in asks) asks.size else 0,
            accounts = Account.entries.map { account ->
                val connected = you.current().row(account).status == AccountStatus.CONNECTED
                val sikola = account == Account.SIKOLA
                EntryAccount(
                    account, EntryTexts.gives(account),
                    // There is nothing to connect them to before SIKOLA.
                    optional = !sikola && !signedIn(),
                    button = if (connected) "" else EntryTexts.SIGN_IN,
                )
            },
            signedIn = signedIn(),
            note = EntryTexts.note(flow.note),
            signIn = signIn,
            other = other,
            parts = partsOf(failed),
            failed = failed,
            courses = now.map(::rowOf),
            older = older.map(::rowOf),
            coursesLine = EntryTexts.coursesLine(isAnyRunning = now.isNotEmpty()),
            coursesButton = EntryTexts.withCourses(chosen),
            canGoOn = flow.step != EntryStep.COURSES || chosen > 0,
            readyTitle = EntryTexts.ready(settings.nickname.ifEmpty { you.current().name.takeIf { it != YouTexts.YOU }.orEmpty().substringBefore(' ') }),
            readyHead = when {
                failed -> EntryTexts.NO_DATA
                open.isEmpty() -> EntryTexts.NOTHING_OPEN
                else -> "${open.size} tugas belum selesai"
            },
            readyLine = if (failed) EntryTexts.NO_DATA_LINE else nearest?.let(::nearestLine).orEmpty(),
        )
    }

    private fun partsOf(failed: Boolean): List<EntryPart> {
        val now = ReadPart.entries.firstOrNull { it !in done }.takeIf { !failed }
        return ReadPart.entries.map {
            val line = done[it]
            when {
                line != null -> EntryPart(it, it.title, line, PartStands.DONE)
                it == now -> EntryPart(it, it.title, EntryTexts.PART_NOW, PartStands.NOW)
                else -> EntryPart(it, it.title, EntryTexts.PART_LATER, PartStands.LATER)
            }
        }
    }

    private fun rowOf(course: Course): EntryCourse {
        val row = stores.courses.lookOf(course, isRunning = course.id !in olderIds)
        return EntryCourse(course.id, course.shownName, initialsOf(course.shownName), row.first, row.second, course.followed)
    }

    private fun nearestLine(at: Long): String {
        val now = clock.now()
        val day = if (isToday(at, now, zone)) "hari ini" else dateLabel(localDate(at, zone), localDate(now, zone))
        return "Terdekat $day pukul ${clockLabel(at, zone)}"
    }

    public companion object {
        private const val LAST_TICK_MS = 650L

        /** The trial: nothing is asked anywhere, the made-up student simply comes back. */
        public fun sample(stores: SuloStores, you: YouStore, clock: SuloClock, start: SampleStart, at: EntryStep? = null): EntryStore {
            val first = start == SampleStart.NEW || start == SampleStart.NEW_FAILS || at != null
            val home = SampleHome(stores, you, clock, if (first && start != SampleStart.LONG) SampleStart.FULL else start, fails = start == SampleStart.NEW_FAILS)
            if (first) you.begin()
            // A step from the middle has everything before it behind it.
            if (at != null && at > EntryStep.ACCOUNTS) {
                you.connected(Account.SIKOLA, SAMPLE_NAME)
                if (at > EntryStep.PREPARING) home.fill()
            }
            val flow = when {
                at != null -> EntryFlow(at, courses = stores.courses.all().size)
                first -> EntryFlow.start(EntryMode.FIRST)
                else -> EntryFlow(EntryStep.FINISHED)
            }
            return EntryStore(stores, you, clock, TimeZone.currentSystemDefault(), MainScope(), home::read, home::connect, flow)
        }

        public const val SAMPLE_NAME: String = "Ikrar"
    }
}
