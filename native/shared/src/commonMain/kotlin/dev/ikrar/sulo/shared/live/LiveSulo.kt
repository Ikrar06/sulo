package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.calendar.AcademicCalendar
import dev.ikrar.sulo.core.check.CheckCause
import dev.ikrar.sulo.core.check.CheckRound
import dev.ikrar.sulo.core.check.PhoneState
import dev.ikrar.sulo.core.check.RoundKind
import dev.ikrar.sulo.core.check.nextCheckSeconds
import dev.ikrar.sulo.core.feedback.noteStart
import dev.ikrar.sulo.core.materials.MaterialResult
import dev.ikrar.sulo.core.model.SkipReason
import dev.ikrar.sulo.core.model.SyncOutcome
import dev.ikrar.sulo.core.model.SyncResult
import dev.ikrar.sulo.core.net.readTechLog
import dev.ikrar.sulo.core.platform.DownloadProgress
import dev.ikrar.sulo.core.neosia.NeosiaPage
import dev.ikrar.sulo.core.neosia.isDone
import dev.ikrar.sulo.core.neosia.readNeosia
import dev.ikrar.sulo.core.prefs.readPrefs
import dev.ikrar.sulo.core.remote.areMaterialsAllowed
import dev.ikrar.sulo.core.remote.isAttendanceScanAllowed
import dev.ikrar.sulo.core.remote.readRemoteConfig
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.sync.SyncListener
import dev.ikrar.sulo.core.sync.SyncStage
import dev.ikrar.sulo.core.token.ArrivalKind
import dev.ikrar.sulo.core.watch.readLastOpened
import dev.ikrar.sulo.core.write.WriteFeature
import dev.ikrar.sulo.core.write.writeAllowed
import dev.ikrar.sulo.shared.Account
import dev.ikrar.sulo.shared.AccountStatus
import dev.ikrar.sulo.shared.AutoStore
import dev.ikrar.sulo.shared.CalendarFilter
import dev.ikrar.sulo.shared.CalendarStore
import dev.ikrar.sulo.shared.Course
import dev.ikrar.sulo.shared.CourseStore
import dev.ikrar.sulo.shared.CourseTab
import dev.ikrar.sulo.shared.EntryFlow
import dev.ikrar.sulo.shared.EntryStore
import dev.ikrar.sulo.shared.FirstRead
import dev.ikrar.sulo.shared.GradeCover
import dev.ikrar.sulo.shared.NewsStore
import dev.ikrar.sulo.shared.NoticeStore
import dev.ikrar.sulo.shared.PhoneKind
import dev.ikrar.sulo.shared.ReadPart
import dev.ikrar.sulo.shared.ScanStore
import dev.ikrar.sulo.shared.Settings
import dev.ikrar.sulo.shared.StudyFacts
import dev.ikrar.sulo.shared.StudyRecord
import dev.ikrar.sulo.shared.StudyStore
import dev.ikrar.sulo.shared.SubmitStore
import dev.ikrar.sulo.shared.SuloClock
import dev.ikrar.sulo.shared.SuloStores
import dev.ikrar.sulo.shared.TaskListStore
import dev.ikrar.sulo.shared.TodayStore
import dev.ikrar.sulo.shared.WelcomeEnd
import dev.ikrar.sulo.shared.WelcomeStore
import dev.ikrar.sulo.shared.YouStart
import dev.ikrar.sulo.shared.YouStore
import dev.ikrar.sulo.shared.localDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.TimeZone

/** How signing in on SIKOLA's own page ended. */
public enum class SignedIn {
    READY,

    /** Someone else than whose data is here. */
    OTHER_ACCOUNT,

    /** The page let nobody in. */
    AGAIN,

    /** Signed in, but SIKOLA could not be reached afterwards. */
    LATER,
}

/**
 * The real SIKOLA behind the screens' stores: it reads into them, and writes down what the student changes there. One
 * per app. Everything here is called on the main thread; the core does its own work elsewhere.
 */
public class LiveSulo internal constructor(
    parts: PhoneParts,
    private val scope: CoroutineScope,
    private val zone: TimeZone = TimeZone.currentSystemDefault(),
) : FirstRead {
    private val core = LiveCore(parts)
    private val store = core.store
    public val clock: SuloClock = SuloClock { core.clock.nowSeconds() }

    private val taskKeeper = TaskKeeper(core.edits, courses = { courseRecords() }, now = clock::now)
    private val courseKeeper = CourseKeeper(core.edits)

    /** One after the other, in the order they were tapped. */
    private val writing = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private var unwritten = 0

    /** What is read while a tap is not written yet would undo it on the screen. */
    private var isStale = false

    public val tasks: TaskListStore = TaskListStore(clock, zone, initial = null, scope, fetch = {
        look(CheckCause.PULLED)
        false
    }, keep = { before, after ->
        write { taskKeeper.keep(before, after).forEach { edit -> scope.launch { core.writes.updateCalendar(edit) } } }
        if (before != null && after != null && !after.own && isTicked(before, after)) tellTick(after.id, after.done)
    })
    public val courses: CourseStore =
        CourseStore(tasks, { _, file -> save(file) }, clock, zone, initial = null, scope, fetch = { look(CheckCause.PULLED) }, keep = { before, after ->
            write { courseKeeper.keep(before, after) }
            if (after.followed && !before.followed) readFollowed()
        }, read = ::readPart)

    public val calendar: CalendarStore = CalendarStore(tasks, courses, clock, zone, academic = null, scope = scope, keep = { key, course ->
        write { core.linkClass(key, course?.toLongOrNull()) }
    }, keepFilter = { filter -> write { store.set(FILTER_KEY, filter.name) } })

    /** "Pindai presensi". */
    public val scan: ScanStore = ScanStore(
        courses, LiveDoor(core) { clearing?.isActive != true }, clock, zone, scope,
        signedIn = { account?.isConnected(Account.SIKOLA) != false },
        isHoliday = { calendar.facts().let { it.holiday(it.today) != null } },
        keepIntroduced = { write { store.set(SCAN_INTRODUCED, "true") } },
    )

    /** Handing in. What SIKOLA said of it is in the storage before the answer comes. */
    public val submit: SubmitStore = SubmitStore(
        tasks, LiveSubmission(core, makeRoom = { courses.cancelSave() }) { clearing?.isActive != true }, clock, zone, scope,
        onAnswered = { scope.launch { show() } },
        onSessionEnded = { onSessionEnded() },
    )

    /** "Masuk otomatis". */
    public val auto: AutoStore = AutoStore(LiveAutoDoor(core), scope) { scope.launch { look(CheckCause.AFTER_ACTION) } }

    /** One cover over every grade, here and in "Hari ini". */
    public val cover: GradeCover = GradeCover()
    public val study: StudyStore = StudyStore(clock, zone, initial = null, scope, cover)
    private var facts = StudyFacts()

    /** The pages that also tell of NEOSIA and SIPAKAMASE, from when they are there. */
    private var today: TodayStore? = null
    private var account: YouStore? = null

    public val news: NewsStore = NewsStore(tasks, courses, clock, zone, initial = null, scope = scope, gate = { id -> scope.launch { core.writes.markNewsRead(id) } }, keep = { ids, seen ->
        write { core.edits.news { log -> log.map { if (it.id in ids) it.copy(seen = seen) else it } } }
    }, keepSilent = { categories -> write { core.silence(categories) } })

    private var settling: Job? = null

    /** Goes up whenever the account on this phone changes or leaves: what was asked for before is not shown after. */
    private var era = 0

    /** A deletion runs to its end whatever happens to the screen that asked for it, and one at a time. */
    private var clearing: Deferred<Boolean>? = null

    /** The question about another account is on the screen. Open but not there, it is answered with "Batal". */
    private var isAsked = false

    /** SIKOLA wants the student to sign in again. */
    private var onSessionEnded: () -> Unit = {}

    init {
        scope.launch {
            for (task in writing) {
                try {
                    task()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // The phone could not store it. The screen goes back to what is stored.
                    isStale = true
                }
                unwritten -= 1
                if (unwritten == 0 && isStale) show()
                // A task done or a reminder moved: what the phone waits for may be another one now.
                if (unwritten == 0) scope.launch { remind() }
            }
        }
    }

    /** The phone's notifications. Set once, before anything else. */
    internal var board: NoticeBoard? = null

    /** Says what is due and sets the phone's next alarm. Asks nothing of any site. */
    internal suspend fun remind() {
        val board = board ?: return
        if (clearing?.isActive == true || core.isWiping()) return
        try {
            core.reminding.run(board)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The storage did not answer. The next look, tap or opening does it over.
        }
    }

    /** "Tunda 1 jam" on a notification. */
    internal suspend fun snoozeTask(id: Long): Unit = fromNotice { core.reminding.snooze(core.edits, id) }

    /** "Selesai" on a notification: in Sulo alone. */
    internal suspend fun tickTask(id: Long): Unit = fromNotice { core.reminding.tick(core.edits, id) }

    private suspend fun fromNotice(edit: suspend () -> Unit) {
        if (clearing?.isActive == true || core.isWiping()) return
        edit()
        show()
        remind()
    }

    /** On its way to SIKOLA, once it can no longer be undone here. */
    private val ticks = mutableMapOf<String, Job>()

    /** The core sends it only when the student switched that on, and asks nothing otherwise. */
    private fun tellTick(id: String, isDone: Boolean) {
        val event = id.toLongOrNull() ?: return
        // Taken back in time: SIKOLA never heard of it.
        ticks.remove(id)?.let { return it.cancel() }
        val at = era
        ticks[id] = scope.launch {
            delay(TaskListStore.UNDO_MS)
            ticks -= id
            // On its own, so that a later tick never cuts the request short.
            if (at == era) scope.launch { core.writes.markCompletion(event, isDone) }
        }
    }

    /** What the student chose, before anything is drawn. */
    public suspend fun settings(): Settings = core.settings()

    /** Another sky put into Sulo's public data: its pictures by name, once all of them are here. Empty: the ordinary sky. */
    public suspend fun skies(): Map<String, String> = core.skies.today()

    /** Somebody signed in here before. */
    public suspend fun isKnown(): Boolean = currentUser(store) != null && !core.isWiping()

    /** What is on the phone already, before anything is asked. What was cut short the last time is finished first. */
    public suspend fun start() {
        if (hasStarted) return
        showCalendar()
        val filter = store.get(FILTER_KEY)
        calendar.restore(CalendarFilter.entries.firstOrNull { it.name == filter } ?: CalendarFilter.ALL)
        scan.introduce(store.get(SCAN_INTRODUCED) != null)
        if (!isSettled()) return
        hasStarted = true
        // After "Keluar" nothing is written until someone signs in.
        if (currentUser(store) != null) noteStart(store, clock.now())
        try {
            core.finishDrops()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The next start does it over.
        }
        show()
        remind()
    }

    /** A look in the background fills the pages too, but is no start. */
    private var hasStarted = false

    /** One account and no other's session: before anything is shown or asked. What could not be cleared is tried again the next time. */
    private suspend fun isSettled(): Boolean = isReady() && (!core.isAsking() || !isAsked && keepEarlier())

    /** Nothing is being deleted any more. False: it could not be, so nobody may sign in on top of it. */
    public suspend fun isReady(): Boolean {
        clearing?.await()
        return !core.isWiping() || wipe(stopSchedules = {}, clearNotifications = {})
    }

    /** "Kamu" with who is signed in, before the pages are drawn. */
    public fun you(stores: SuloStores, phone: PhoneKind, isKnown: Boolean, settings: Settings): YouStore {
        val accounts = Account.entries.associateWith { AccountStatus.NOT_CONNECTED } + (Account.SIKOLA to if (isKnown) AccountStatus.CONNECTED else AccountStatus.NOT_CONNECTED)
        return YouStore(stores, phone, clock, zone, scope, YouStart(name = "", accounts = accounts, settings = settings), keep = { before, now ->
            write { core.keepSettings(before, now) }
        }, drop = { site -> scope.launch { drop(site) } }).also { you ->
            onSessionEnded = { you.sessionEnded(Account.SIKOLA) }
            account = you
        }
    }

    /** What could not be deleted now is shown as connected again, so that it can be tapped once more. */
    private suspend fun drop(site: Account) {
        val isGone = clear {
            core.drop(site)
            true
        }
        show()
        if (!isGone) account?.left(isAllGone = false)
    }

    /** Only who is connected may come back to the session NEOSIA's page still holds. */
    internal suspend fun neosiaBegins(forget: suspend () -> Unit) {
        if (!core.isNeosiaConnected()) forget()
    }

    internal fun neosiaLeft(forget: suspend () -> Unit) {
        scope.launch { neosiaBegins(forget) }
    }

    /** NEOSIA's own page let the student in. */
    internal suspend fun neosiaSignedIn(): Unit = core.connectNeosia()

    internal suspend fun neosiaWantsSignIn(): Unit = core.neosiaWantsSignIn()

    /** The next of NEOSIA's pages that still holds something Sulo lacks; [opened] are not opened twice. */
    internal suspend fun neosiaPage(opened: Set<NeosiaPage>): NeosiaPage? {
        val data = readNeosia(store)
        return NeosiaPage.CHECKLIST.firstOrNull { it !in opened && !data.isDone(it) }
    }

    /** True: that was the last thing [page] was opened for. */
    internal suspend fun neosiaTold(page: NeosiaPage, message: String): Boolean {
        core.takeNeosia(message)
        return readNeosia(store).isDone(page)
    }

    /** What was read of NEOSIA or SIPAKAMASE goes onto the pages. */
    internal suspend fun showRead(): Unit = show()

    /** The phone's network holds SIPAKAMASE's cookies now. */
    internal suspend fun sipakamaseSignedIn(): SignedIn {
        val isIn = core.connectSipakamase()
        show()
        return when (isIn) {
            true -> SignedIn.READY
            false -> SignedIn.AGAIN
            null -> SignedIn.LATER
        }
    }

    private var notices: NoticeStore? = null
    private var told: LiveNotices? = null

    /** Trouble, messages, versions and what else stands on "Hari ini", as the phone last heard of it. */
    public suspend fun notices(phone: PhoneKind, isKnown: Boolean): NoticeStore {
        val live = core.notices(phone.android)
        told = live
        return NoticeStore(tasks, news, phone, clock, zone, scope, live.facts(), live.memory(isKnown)) { before, now ->
            write {
                live.keep(before, now)
                if (now.coursesSeen && !before.coursesSeen) core.confirmCourses()
            }
        }.also { notices = it }
    }

    private suspend fun tellNotices() {
        val at = era
        val facts = told?.facts() ?: return
        if (at == era) notices?.load(facts)
    }

    /** "Hari ini", out of what the other pages know. */
    public fun today(notices: NoticeStore?): TodayStore =
        TodayStore(tasks, courses, calendar, clock, zone, facts, scope, news, cover, notices).also { today = it }

    /** The way in: only for who was never here. */
    public fun entry(stores: SuloStores, you: YouStore, isKnown: Boolean): EntryStore =
        EntryStore(stores, you, clock, zone, scope, this, connect = {}, EntryFlow.resume(saved = null, signedIn = isKnown, courses = 0)).also { isAsked = false }

    /** How each look at an opening ended, for "Selamat datang kembali". */
    private val openings = MutableSharedFlow<WelcomeEnd>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** "Selamat datang kembali" asks for nothing itself: it waits for the look that every opening brings. */
    public fun welcome(entry: EntryStore, lastOpened: Long?): WelcomeStore =
        WelcomeStore(tasks, news, clock, zone, scope, lastOpened, { entry.current().open }) {
            withTimeoutOrNull(WELCOME_MS) { openings.first() } ?: WelcomeEnd.UNREACHABLE
        }

    /** When Sulo was last opened. To be read before [opened], which moves it. */
    public suspend fun lastOpened(): Long? = readLastOpened(store)

    /** Whenever Sulo comes to the screen. */
    public suspend fun opened() {
        var end = WelcomeEnd.UNREACHABLE
        try {
            if (!isSettled()) return
            core.checks.opened()
            val sikola = look(CheckCause.OPENED)
            if (sikola?.isGood == true) core.confirmFirstCourses()
            end = welcomeEndOf(sikola)
        } finally {
            openings.tryEmit(end)
        }
    }

    /** Only after [isReady]. The phone's network holds the cookies of the official page now. */
    public suspend fun signedIn(): SignedIn = when (core.arrival.signedIn()) {
        ArrivalKind.READY -> SignedIn.READY
        ArrivalKind.OTHER_ACCOUNT -> {
            isAsked = true
            // What the first account was told is hidden with the rest, until the question is answered.
            remind()
            SignedIn.OTHER_ACCOUNT
        }
        ArrivalKind.SIGN_IN -> SignedIn.AGAIN
        ArrivalKind.LATER -> SignedIn.LATER
    }

    /** "Pakai akun ini": the data of the one before is deleted. */
    public suspend fun useOther(): Boolean = clear {
        isAsked = false
        core.useOther().also { isOther ->
            if (isOther) {
                forgetShown()
                board?.let { core.reminding.silence(it) }
            }
        }
    }

    /** "Batal": the one before stays, and signs in again. */
    public suspend fun keepEarlier(): Boolean {
        isAsked = false
        val isDone = clear {
            core.keepEarlier()
            true
        }
        onSessionEnded()
        return isDone
    }

    /** "Keluar dan hapus data". False: not all of it could be deleted, which the next start does over. */
    public suspend fun wipe(stopSchedules: suspend () -> Unit, clearNotifications: suspend () -> Unit): Boolean = clear {
        auto.forget()
        core.wipe(stopSchedules, clearNotifications)
        forgetShown()
        true
    }

    private fun forgetShown() {
        submit.forget()
        tasks.forget()
        courses.forget()
        news.forget()
        calendar.forgetSchedule()
        calendar.restore(CalendarFilter.ALL)
        study.load(StudyRecord())
        scan.close()
        scan.introduce(false)
        tellToday(StudyFacts())
        auto.forget()
        auto.look()
    }

    private fun tellToday(next: StudyFacts) {
        facts = next
        today?.load(next)
    }

    private suspend fun clear(task: suspend () -> Boolean): Boolean {
        era += 1
        val before = clearing
        val now = scope.async {
            before?.await()
            try {
                task()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
        }
        clearing = now
        return now.await().also { scope.launch { remind() } }
    }

    /** The first reading, part by part. */
    override suspend fun read(done: (ReadPart, String) -> Unit): Boolean {
        if (clearing?.isActive == true) return false
        noteStart(store, clock.now())
        val at = era
        val stages = Channel<Pair<SyncStage, Boolean>>(Channel.UNLIMITED)
        val telling = scope.launch {
            for ((stage, isOk) in stages) if (isOk) tell(stage, done)
        }
        val round = try {
            core.checks.check(CheckCause.OPENED, wantsCourseList = true, SyncListener { stage, isOk -> stages.trySend(stage to isOk) })
        } finally {
            stages.close()
        }
        telling.join()
        showCalendar()
        if (at != era) return false
        show()
        remind()
        val worked = round.sikola?.isGood == true
        if (worked) {
            tell(SyncStage.TASKS, done)
            tell(SyncStage.COURSES, done)
            done(ReadPart.CALENDAR, READY)
            // Read when it is there, and never a reason to hold the student up.
            done(ReadPart.ATTENDANCE, READY)
        }
        return worked
    }

    private suspend fun tell(stage: SyncStage, done: (ReadPart, String) -> Unit) {
        val user = currentUser(store) ?: return
        when (stage) {
            SyncStage.TASKS -> done(ReadPart.TASKS, "${tasksOf(readTasks(store, user)).size} tugas")
            SyncStage.COURSES -> done(ReadPart.COURSES, "${coursesOf(courseRecords()).count(Course::followed)} mata kuliah")
            SyncStage.ATTENDANCE -> done(ReadPart.ATTENDANCE, READY)
        }
    }

    private suspend fun look(cause: CheckCause): SyncOutcome? = round(cause)?.sikola

    private suspend fun round(cause: CheckCause): CheckRound? {
        if (clearing?.isActive == true) return null
        val at = era
        val round = core.checks.check(cause)
        showCalendar()
        if (at != era) return null
        if (round.isPauseNews) board?.show(Reminding.PAUSED)
        if (round.kind != RoundKind.CHECKED) return round
        // The session turned out to be someone else's.
        if (round.sikola?.status == SyncResult.ACCOUNT_MISMATCH) keepEarlier()
        show()
        if (round.sikola?.isGood == true) account?.answers(Account.SIKOLA)
        if (round.sikola?.isSignedOut == true) onSessionEnded()
        remind()
        return round
    }

    /**
     * While Sulo is on the screen: another look every few minutes, less often when the battery is low. Runs until it is
     * cancelled, which never cuts a look short that has begun.
     */
    internal suspend fun whileOpen(isIn: () -> Boolean, phone: () -> PhoneState) {
        isOnScreen = true
        try {
            while (true) {
                delay((nextCheckSeconds(phone()) ?: NO_NETWORK_SEC) * 1_000L)
                if (isIn()) scope.launch { look(CheckCause.ON_SCREEN) }.join()
            }
        } finally {
            isOnScreen = false
        }
    }

    private var isOnScreen = false

    /**
     * Sulo left the screen. [plan] is told in how many seconds to look for the first time; null: not at all, because
     * "Pantau tugas baru" is off or nobody is here. Comes after every tap that is still being written.
     */
    internal fun left(phone: () -> PhoneState, plan: (Int?) -> Unit): Unit = write {
        val isWatching = isKnown() && !core.isAsking() && core.settings().watch
        plan(if (isWatching) nextCheckSeconds(phone()) ?: NO_NETWORK_SEC else null)
    }

    /**
     * One look while Sulo is closed. Gives the seconds until the next one; null when there is nothing to look for until
     * Sulo is opened again. Whoever waits for it may be stopped by the phone, but a request on its way is never cut
     * short: SIKOLA would end the session.
     */
    internal suspend fun inBackground(phone: () -> PhoneState): Int? {
        if (clearing?.isActive == true || core.isWiping()) return null
        val wait = nextCheckSeconds(phone()) ?: NO_NETWORK_SEC
        if (isOnScreen) return wait
        val round = try {
            scope.async { round(CheckCause.BACKGROUND) }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The storage did not answer. An hour later it may.
            return NOTHING_TO_ASK_SEC
        }
        return when (round?.kind) {
            RoundKind.CHECKED -> if (round.sikola?.isSignedOut == true) maxOf(wait, NOTHING_TO_ASK_SEC) else wait
            RoundKind.HELD -> HELD_SEC
            // Someone left or came meanwhile: that happens with Sulo open, and leaving it plans anew.
            RoundKind.NO_ACCOUNT, RoundKind.PAUSED, RoundKind.NOT_WATCHING, null -> null
        }
    }

    private fun welcomeEndOf(sikola: SyncOutcome?): WelcomeEnd = when {
        sikola == null -> WelcomeEnd.UNREACHABLE
        sikola.isGood || sikola.reason == SkipReason.FRESH -> WelcomeEnd.READ
        sikola.isSignedOut || sikola.status == SyncResult.ACCOUNT_MISMATCH -> WelcomeEnd.SIGN_IN
        else -> WelcomeEnd.UNREACHABLE
    }

    /** What a course holds is only read once it is followed: after the last of a few ticks, all of them in one check. */
    private fun readFollowed() {
        settling?.cancel()
        settling = scope.launch {
            delay(TICKS_SETTLE_MS)
            // On its own, so that a later tick never cuts a request short.
            scope.launch { look(CheckCause.AFTER_ACTION) }
        }
    }

    /** One tab of a course page, when the student looks at it. The core asks only for what is not known yet. */
    private suspend fun readPart(courseId: String, tab: CourseTab) {
        val course = courseId.toLongOrNull() ?: return
        if (clearing?.isActive == true) return
        val at = era
        when (tab) {
            CourseTab.TASKS -> return
            CourseTab.MATERIALS -> core.materials.open(course)
            CourseTab.GRADES -> core.reads.courseGrades(course, isAgain = false)
            CourseTab.ATTENDANCE -> {
                // The list of all courses says which page is this one's.
                if (currentUser(store)?.let { readUser(store, it, UserKeys.attendance).recap } == null) core.reads.refreshAttendance(isForced = false)
                core.reads.refreshAttendance(course, isForced = false)
            }
        }
        if (at == era) show()
    }

    /**
     * "Masukkan kode" for one course: [visit] opens SIKOLA's own page and comes back when it is closed, with false when it
     * asked to sign in. Then the course's list is read again, where a new "hadir" would stand.
     */
    internal suspend fun typeCode(courseId: String, visit: suspend (path: String) -> Boolean) {
        val course = courseId.toLongOrNull() ?: return
        if (clearing?.isActive == true) return
        courses.cancelSave()
        val at = era
        val wrong = doorAnswerOf(core.visit.open(course, visit))
        if (at != era) return
        if (wrong != null) return scan.pageFailed(wrong)
        core.reads.attendanceAroundScan(course)
        if (at == era) show()
    }

    /** One file onto the phone, after a tap. "Batal" also stops what is on its way. */
    private suspend fun save(path: String): Boolean {
        val user = currentUser(store) ?: return false
        val file = readUser(store, user, UserKeys.materials).values.firstNotNullOfOrNull { course ->
            course.items.values.firstNotNullOfOrNull { material -> material.files.firstOrNull { it.path == path } }
        } ?: return false
        val progress = DownloadProgress()
        return try {
            core.materials.download(file, progress).result == MaterialResult.OK
        } catch (e: CancellationException) {
            progress.stop()
            throw e
        }
    }

    /** The name in the folder of a file that is on this phone. */
    public suspend fun savedName(fileId: String): String? = core.materials.saved().entries.firstOrNull { it.value.path == fileId }?.key

    /** The campus's dates are the same for everyone: they need no account and stay when one leaves. */
    private suspend fun showCalendar(): Unit = calendar.load(core.calendar().forScreen())

    /** Puts what the phone holds on the screen, once every tap before it is written down. */
    private suspend fun show() {
        if (unwritten > 0) {
            isStale = true
            return
        }
        tellNotices()
        val at = era
        val user = currentUser(store)?.takeIf { !core.isAsking() } ?: return
        val kept = readTasks(store, user)
        val parts = readParts(store, user, core.materials.saved())
        val log = readUser(store, user, UserKeys.changes)
        val study = readStudyQuietly()
        val dates = core.calendar()
        val config = readRemoteConfig(store)
        val failures = failuresIn(readTechLog(store))
        val name = readUser(store, user, UserKeys.studentName)
        val silent = silentIn(readPrefs(store).news)
        // Someone left, or another came, while this was read.
        if (currentUser(store) != user || at != era) return
        // A tap may have come while this was read.
        if (unwritten > 0) {
            isStale = true
            return
        }
        isStale = false
        courses.allowMaterials(areMaterialsAllowed(config))
        courses.allowScan(isAttendanceScanAllowed(config) && writeAllowed(config, WriteFeature.ATTENDANCE))
        account?.allow(ticks = writeAllowed(config, WriteFeature.COMPLETION), own = writeAllowed(config, WriteFeature.CALENDAR))
        account?.named(name)
        account?.failed(failures)
        news.silence(silent)
        news.allowMark(writeAllowed(config, WriteFeature.NOTIFICATIONS_READ))
        tasks.allowSubmit(writeAllowed(config, WriteFeature.SUBMIT))
        val timetable = study?.let { timetableOf(it, kept.courses) }
        val shown = coursesOf(kept.courses).map { it.withParts(parts, kept) }
        courses.load(if (timetable == null) shown else shown.map(timetable::on))
        tasks.load(tasksOf(kept), kept.readAt)
        news.load(newsOf(log, kept, zone))
        if (study != null && timetable != null) show(study, timetable, dates)
        auto.look()
    }

    private fun show(kept: KeptStudy, timetable: Timetable, dates: AcademicCalendar) {
        val readAt = kept.neosia?.lastSeenAt
        if (readAt == null) calendar.forgetSchedule() else calendar.load(timetable.loose, readAt)
        study.load(recordOf(kept))
        tellToday(factsOf(kept, dates, localDate(clock.now(), zone).toString()))
        account?.holds(readAt, kept.neosiaStatus, kept.sipakamase.readAt, kept.sipakamaseStatus)
    }

    /** Null while the phone cannot open what is encrypted: the pages stay as they are, and SIKOLA's go on. */
    private suspend fun readStudyQuietly(): KeptStudy? = try {
        readStudy(store)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private fun write(task: suspend () -> Unit) {
        unwritten += 1
        writing.trySend(task)
    }

    private suspend fun courseRecords() = currentUser(store)?.let { readUser(store, it, UserKeys.courses) }.orEmpty()

    private val SyncOutcome.isGood: Boolean get() = status == SyncResult.OK

    /** Just now, or already before: a look in the background may have been the one that found out. */
    private val SyncOutcome.isSignedOut: Boolean get() = status == SyncResult.SESSION_EXPIRED || reason == SkipReason.SESSION_EXPIRED

    private companion object {
        const val TICKS_SETTLE_MS = 2_500L

        const val NO_NETWORK_SEC = 120

        /** SIKOLA wants to be signed in to first. NEOSIA and SIPAKAMASE are never due sooner than this. */
        const val NOTHING_TO_ASK_SEC = 3_600

        /** Watching is switched off from afar. The public settings are not read more often than this. */
        const val HELD_SEC = 6 * 3_600
        const val FILTER_KEY = "global:calendarFilter"

        /** Longer than a slow campus needs, and short enough not to seem stuck. */
        const val WELCOME_MS = 45_000L
        const val READY = "Sudah siap"

        /** Goes with everything else in "Keluar dan hapus data". */
        const val SCAN_INTRODUCED = "global:scanIntroduced"
    }
}
