package dev.ikrar.sulo.shared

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
import kotlinx.datetime.number

/** Every page's data, for the one place that may empty all of them. */
public class SuloStores(
    internal val tasks: TaskListStore,
    internal val courses: CourseStore,
    internal val calendar: CalendarStore,
    internal val news: NewsStore,
    internal val today: TodayStore,
    internal val study: StudyStore,
    internal val cover: GradeCover,
    internal val submit: SubmitStore? = null,
    internal val share: ShareStore? = null,
    internal val notices: NoticeStore? = null,
)

/** What is known when the app opens. [name]: as SIKOLA writes it. */
public class YouStart(
    public val name: String,
    public val accounts: Map<Account, AccountStatus>,
    public val neosiaAt: Long? = null,
    public val sipakamaseAt: Long? = null,
    public val settings: Settings = Settings(),
    /** `write.completion.enabled` and `write.calendar.enabled` from Sulo's public data. */
    public val canTick: Boolean = false,
    public val canOwn: Boolean = false,
    /** The phone holds Sulo's checks back. */
    public val held: Boolean = false,
    public val noticesOff: Boolean = false,
)

/**
 * "Kamu": the accounts, and everything the student can set. The other stores follow it, and leaving empties them all.
 * Called from the main thread only.
 */
public class YouStore(
    private val stores: SuloStores,
    private val phone: PhoneKind,
    private val clock: SuloClock,
    private val zone: TimeZone,
    private val scope: CoroutineScope,
    start: YouStart,
    /** Writes down what was chosen. */
    private val keep: (before: Settings, now: Settings) -> Unit = { _, _ -> },
    /** Deletes what the phone holds of an account, its password too. */
    private val drop: (Account) -> Unit = {},
) {
    private var settings = start.settings
    private var accounts = start.accounts
    private var name = start.name
    private var neosiaAt = start.neosiaAt
    private var sipakamaseAt = start.sipakamaseAt
    private var noticesOff = start.noticesOff
    private var held = start.held
    private var canTick = start.canTick
    private var canOwn = start.canOwn
    private var signedOut = false
    private var failures: List<Failure> = emptyList()
    private var notice = ""
    private var noticeJob: Job? = null

    private val mutable = MutableStateFlow(build())
    public val state: StateFlow<YouState> = mutable.asStateFlow()

    init {
        stores.cover.set(settings.showsGrades && !settings.privacy)
        tellAll()
        stores.tasks.state.onEach { look() }.launchIn(scope)
        stores.courses.state.onEach { look() }.launchIn(scope)
        stores.news.state.onEach { look() }.launchIn(scope)
    }

    /** For Swift, which needs something to draw before the first [observe] call comes back. */
    public fun current(): YouState = state.value

    /** For Swift, which cannot collect a flow by itself. */
    public fun observe(onState: (YouState) -> Unit): Subscription {
        val job = state.onEach { onState(it) }.launchIn(scope)
        return Subscription { job.cancel() }
    }

    public fun look() {
        mutable.value = build()
    }

    /** What the phone itself allows, asked again whenever Sulo comes back into view. */
    public fun phoneAllows(notices: Boolean, checks: Boolean) {
        noticesOff = !notices
        held = !checks
        tellAll()
    }

    /** `write.completion.enabled` and `write.calendar.enabled` as they stand now. */
    internal fun allow(ticks: Boolean, own: Boolean) {
        if (ticks == canTick && own == canOwn) return
        canTick = ticks
        canOwn = own
        look()
    }

    // The profile

    public fun saveProfile(nickname: String, year: Int?): Unit = change { it.copy(nickname = nickname.trim().take(MOST_NAME), year = year) }

    /** The newest first. Someone older than that has other rules in any case. */
    public fun years(): List<Int> {
        val today = localDate(clock.now(), zone)
        val newest = if (today.month.number >= 8) today.year else today.year - 1
        return List(YEARS) { newest - it }
    }

    // How it looks

    public fun theme(choice: ThemeChoice): Unit = change { it.copy(theme = choice) }
    public fun language(choice: LanguageChoice): Unit = change { it.copy(language = choice) }
    public fun textSize(size: TextSize): Unit = change { it.copy(textSize = size) }
    public fun motion(choice: MotionChoice): Unit = change { it.copy(motion = choice) }
    public fun countdown(on: Boolean): Unit = change { it.copy(countdown = on) }
    public fun appSounds(on: Boolean): Unit = change { it.copy(appSounds = on) }

    // Reminders

    public fun remind(on: Boolean): Unit = reminders { it.copy(on = on) }

    /** At least one stays: without any, the switch above is what one is looking for. */
    public fun toggleStage(stage: ReminderStage): Unit = reminders {
        val next = if (stage in it.stages) it.stages - stage else it.stages + stage
        if (next.isEmpty()) it else it.copy(stages = next)
    }

    public fun quiet(on: Boolean): Unit = reminders { it.copy(quiet = on) }
    public fun quietTimes(from: Int, until: Int): Unit = reminders { if (from == until) it.copy(quiet = false) else it.copy(quietFrom = from, quietUntil = until) }
    public fun lastAtNight(on: Boolean): Unit = reminders { it.copy(lastAtNight = on) }
    public fun morningAt(minute: Int): Unit = reminders { it.copy(morning = minute) }
    public fun morningSummary(on: Boolean): Unit = change { it.copy(morningSummary = on) }
    public fun watch(on: Boolean): Unit = change { it.copy(watch = on) }
    public fun sound(sound: NoticeSound): Unit = change { it.copy(sound = sound) }
    public fun campus(group: CampusGroup, on: Boolean): Unit = change { it.copy(campus = if (on) it.campus + group else it.campus - group) }

    // Privacy, and what goes to SIKOLA

    public fun lock(on: Boolean): Unit = change { it.copy(lock = on) }

    /** Counts from now on, and at every start. */
    public fun showGrades(on: Boolean) {
        change { it.copy(showsGrades = on) }
        stores.cover.set(on && !settings.privacy)
    }

    /** Whoever wants a grade for a moment can still tap the eye. */
    public fun privacy(on: Boolean) {
        change { it.copy(privacy = on) }
        stores.cover.set(settings.showsGrades && !on)
    }

    public fun ticksOnSikola(on: Boolean): Unit = change { it.copy(ticksOnSikola = on) }
    public fun ownOnSikola(on: Boolean): Unit = change { it.copy(ownOnSikola = on) }

    // The accounts

    public fun neosiaAuto(on: Boolean): Unit = change { it.copy(neosiaAuto = on) }
    public fun mkpkReminders(on: Boolean): Unit = change { it.copy(mkpkReminders = on) }

    public fun targetReady(text: String): Boolean = text.trim().toIntOrNull() in TARGETS

    public fun target(text: String) {
        if (targetReady(text)) change { it.copy(creditsAll = text.trim().toInt()) }
    }

    /** Null: a curriculum without MKPK. */
    public fun mkpkLoad(load: Int?): Unit = change { it.copy(mkpkLoad = load) }

    public fun refresh() {
        stores.tasks.refresh()
        stores.courses.refresh()
    }

    /** Everything that came from there leaves the phone. SIKOLA is where all the rest hangs on, so that is leaving. */
    public fun disconnect(account: Account) {
        val before = settings
        when (account) {
            Account.SIKOLA -> return signOut()
            Account.NEOSIA -> {
                stores.calendar.forgetSchedule()
                stores.courses.forgetSchedule()
                stores.news.forget(FROM_NEOSIA)
                neosiaAt = null
                settings = settings.copy(neosiaAuto = false)
            }
            Account.SIPAKAMASE -> {
                stores.news.forget(FROM_SIPAKAMASE)
                sipakamaseAt = null
                settings = settings.copy(mkpkReminders = true)
            }
        }
        stores.study.forget(account)
        stores.today.forget(account)
        accounts = accounts + (account to AccountStatus.NOT_CONNECTED)
        drop(account)
        if (settings != before) keep(before, settings)
        tellAll()
        say(YouTexts.disconnected(account))
    }

    /** Signed in on its official page. [name]: as SIKOLA writes it. */
    internal fun connected(account: Account, name: String) {
        when (account) {
            Account.SIKOLA -> this.name = name
            Account.NEOSIA -> neosiaAt = clock.now()
            Account.SIPAKAMASE -> sipakamaseAt = clock.now()
        }
        accounts = accounts + (account to AccountStatus.CONNECTED)
        signedOut = false
        if (account == Account.SIKOLA) stores.notices?.session(ended = false)
        look()
    }

    /** SIKOLA's own name for the student, which came with signing in. Not in the report. */
    internal fun named(name: String) {
        if (name == this.name || accounts[Account.SIKOLA] == AccountStatus.NOT_CONNECTED) return
        this.name = name
        look()
    }

    /** What the phone holds of the two others. Without them they are simply not connected. */
    internal fun holds(neosiaAt: Long?, neosia: AccountStatus, sipakamaseAt: Long?, sipakamase: AccountStatus) {
        this.neosiaAt = neosiaAt
        this.sipakamaseAt = sipakamaseAt
        accounts = accounts + (Account.NEOSIA to neosia) + (Account.SIPAKAMASE to sipakamase)
        look()
    }

    /** The site wants the student to sign in again. What was read before stays. */
    internal fun isConnected(account: Account): Boolean = accounts[account] == AccountStatus.CONNECTED

    /** The site answers again, also after Sulo signed in by itself. */
    internal fun answers(account: Account) {
        if (accounts[account] != AccountStatus.ENDED) return
        accounts = accounts + (account to AccountStatus.CONNECTED)
        tellAll()
    }

    internal fun sessionEnded(account: Account) {
        if (accounts[account] != AccountStatus.CONNECTED) return
        accounts = accounts + (account to AccountStatus.ENDED)
        tellAll()
    }

    /** Another student takes the phone over: nothing of the one before stays but how the phone is set. */
    internal fun switchTo(name: String) {
        val kept = settings
        empty()
        settings = Settings(
            theme = kept.theme, language = kept.language, textSize = kept.textSize, motion = kept.motion, countdown = kept.countdown,
            reminders = kept.reminders, morningSummary = kept.morningSummary, watch = kept.watch, sound = kept.sound, appSounds = kept.appSounds, campus = kept.campus, lock = kept.lock,
        )
        if (settings != kept) keep(kept, settings)
        tellAll()
        connected(Account.SIKOLA, name)
    }

    /** The trial starts as on a phone that never had Sulo, in the letters it was asked to start with. */
    internal fun begin() {
        val letters = settings.textSize
        empty()
        settings = settings.copy(textSize = letters)
        tellAll()
    }

    /** Nothing of the student stays on the phone, their settings neither. */
    public fun signOut() {
        leave()
        left(isAllGone = true)
    }

    /** Off the screen at once; [left] says so once it is also off the phone. */
    public fun leave() {
        empty()
        signedOut = true
        tellAll()
    }

    public fun left(isAllGone: Boolean): Unit = say(if (isAllGone) YouTexts.LEFT else YouTexts.NOT_ALL_LEFT)

    private fun empty() {
        failures = emptyList()
        stores.submit?.close()
        stores.share?.close()
        stores.news.forget()
        stores.notices?.forget()
        stores.calendar.forgetSchedule()
        stores.courses.forget()
        stores.tasks.forget()
        stores.study.forget(Account.SIKOLA)
        stores.today.forget(Account.SIKOLA)
        stores.cover.set(false)
        settings = Settings()
        accounts = Account.entries.associateWith { AccountStatus.NOT_CONNECTED }
        name = ""
        neosiaAt = null
        sipakamaseAt = null
    }

    public fun forgetSaved(): Unit = stores.courses.forgetSaved()

    /** What goes on the clipboard, line by line, after the student has read it. [system]: "Android 16". Never a name or a number of theirs. */
    public fun report(system: String): List<String> {
        val connected = accounts.filterValues { it != AccountStatus.NOT_CONNECTED }.keys.map { it.title }
        return listOf(
            "Sulo ${YouTexts.VERSION}, $system",
            stores.tasks.current().updated.ifEmpty { "Belum pernah diperbarui" },
            if (connected.isEmpty()) "Belum ada akun terhubung" else "${listed(connected)} terhubung",
            if (failures.isEmpty()) "Tidak ada galat tercatat" else "${failures.size} galat tercatat, yang terakhir:",
        ) + failures.distinctBy { it.what to it.how }.take(FAILURES_TOLD).map { "${dateLabel(it.at, zone)} ${clockLabel(it.at, zone)}, ${it.what}, ${it.how}" }
    }

    /** What the technical log holds of requests that went wrong, newest first. */
    internal fun failed(all: List<Failure>) {
        failures = all
    }

    private fun listed(words: List<String>) =
        if (words.size < 3) words.joinToString(" dan ") else words.dropLast(1).joinToString(", ") + ", dan ${words.last()}"

    private fun reminders(how: (ReminderSettings) -> ReminderSettings): Unit = change { it.copy(reminders = how(it.reminders)) }

    private fun change(how: (Settings) -> Settings) {
        val before = settings
        settings = how(before)
        if (settings == before) return
        keep(before, settings)
        tellAll()
    }

    private fun tellAll() {
        stores.tasks.follow(settings)
        stores.courses.follow(settings)
        stores.study.follow(settings)
        stores.today.follow(settings, held)
        stores.notices?.session(ended = accounts[Account.SIKOLA] == AccountStatus.ENDED)
        look()
    }

    private fun say(words: String) {
        noticeJob?.cancel()
        notice = words
        look()
        noticeJob = scope.launch {
            delay(TaskListStore.UNDO_MS)
            notice = ""
            look()
        }
    }

    private fun rowOf(account: Account): AccountRow {
        val status = accounts[account] ?: AccountStatus.NOT_CONNECTED
        val read = when (account) {
            Account.SIKOLA -> null
            Account.NEOSIA -> neosiaAt
            Account.SIPAKAMASE -> sipakamaseAt
        }
        val dated = if (account == Account.SIKOLA) stores.tasks.current().updated else read?.let { "Data ${dayOf(it)}" }.orEmpty()
        return when (status) {
            AccountStatus.CONNECTED -> AccountRow(
                account, status,
                line = if (account == Account.SIKOLA) YouTexts.whatFor(account) else dated,
                // NEOSIA is only ever read while its page is open, so this one has to be asked for.
                button = if (account == Account.NEOSIA) YouTexts.REFRESH else "",
                head = YouTexts.CONNECTED, headLine = dated, headButton = YouTexts.REFRESH,
            )
            AccountStatus.ENDED -> AccountRow(account, status, YouTexts.ENDED, YouTexts.SIGN_IN_AGAIN, YouTexts.ENDED, dated, YouTexts.SIGN_IN_AGAIN)
            AccountStatus.NOT_CONNECTED ->
                AccountRow(account, status, YouTexts.NOT_CONNECTED, YouTexts.CONNECT, YouTexts.NOT_CONNECTED, YouTexts.whatFor(account), YouTexts.CONNECT)
        }
    }

    private fun dayOf(at: Long): String {
        val now = clock.now()
        return if (isToday(at, now, zone)) "hari ini" else dateLabel(localDate(at, zone), localDate(now, zone))
    }

    private fun build(): YouState {
        val by = settings.reminders
        val saved = stores.courses.saved()
        val notices = stores.news.current().notices
        val shown = settings.nickname.ifEmpty { name }.takeIf { !settings.privacy }.orEmpty().ifEmpty { YouTexts.YOU }
        return YouState(
            settings = settings,
            name = shown,
            initial = shown.take(1).uppercase(),
            updated = stores.tasks.current().updated,
            accounts = Account.entries.map(::rowOf),
            remindersLine = if (by.on) "Mulai ${by.stages.maxBy { it.seconds }.label} sebelum tenggat" else Texts.REMINDERS_OFF,
            lockLine = when {
                settings.privacy -> "Mode privasi menyala"
                settings.showsGrades -> "Nilai dan IPK ditampilkan"
                else -> "Nilai dan IPK disembunyikan"
            },
            watchLine = YouTexts.watchLine(phone),
            kindsLine = notices.count { it.on }.let { on ->
                when (on) {
                    notices.size -> "Semua jenis"
                    0 -> "Tidak ada yang dipilih"
                    else -> "$on dari ${notices.size} jenis"
                }
            },
            morningLine = "Setiap hari pukul ${clockLabel(by.morning)}",
            quietLine = "${clockLabel(by.quietFrom)} sampai ${clockLabel(by.quietUntil)}",
            savedLine = if (saved.isEmpty()) YouTexts.NONE_SAVED else "${saved.size} berkas, ${sizeLabel(saved.sumOf { it.bytes ?: 0 })} di perangkat ini",
            hasSaved = saved.isNotEmpty(),
            canTick = canTick,
            canOwn = canOwn,
            noticesOff = noticesOff,
            refreshing = stores.tasks.current().refreshing || stores.courses.current().refreshing,
            signedOut = signedOut,
            notice = notice,
        )
    }

    public companion object {
        public const val MOST_NAME: Int = 24
        private const val YEARS = 8
        private const val FAILURES_TOLD = 3
        private val TARGETS = 100..200

        /** The trial's page: a made-up student, and nothing is asked anywhere. */
        public fun sample(stores: SuloStores, phone: PhoneKind, clock: SuloClock, start: SampleStart): YouStore {
            val bare = start == SampleStart.UNCONNECTED || start == SampleStart.NONE_YET || start == SampleStart.NOTHING
            val now = clock.now()
            return YouStore(
                stores, phone, clock, TimeZone.currentSystemDefault(), MainScope(),
                YouStart(
                    name = "Ikrar",
                    accounts = mapOf(
                        Account.SIKOLA to if (start == SampleStart.SIKOLA_ENDED) AccountStatus.ENDED else AccountStatus.CONNECTED,
                        Account.NEOSIA to if (bare) AccountStatus.NOT_CONNECTED else AccountStatus.CONNECTED,
                        Account.SIPAKAMASE to when {
                            bare -> AccountStatus.NOT_CONNECTED
                            start == SampleStart.ENDED -> AccountStatus.ENDED
                            else -> AccountStatus.CONNECTED
                        },
                    ),
                    neosiaAt = (now - 2 * 86_400L).takeIf { !bare },
                    sipakamaseAt = now.takeIf { !bare },
                    settings = Settings(watch = start == SampleStart.HELD),
                    canTick = true,
                    canOwn = true,
                    held = start == SampleStart.HELD,
                    noticesOff = start == SampleStart.HELD,
                ),
            )
        }
    }
}
