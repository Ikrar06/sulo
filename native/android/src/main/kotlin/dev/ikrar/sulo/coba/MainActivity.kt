package dev.ikrar.sulo.coba

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.ikrar.sulo.shared.OpeningFilm
import dev.ikrar.sulo.shared.PhoneKind
import dev.ikrar.sulo.shared.SuloStores
import dev.ikrar.sulo.shared.TextSize
import dev.ikrar.sulo.shared.YouStore
import androidx.compose.runtime.collectAsState
import dev.ikrar.sulo.shared.Account
import dev.ikrar.sulo.shared.AccountStatus
import dev.ikrar.sulo.shared.AutoStore
import dev.ikrar.sulo.shared.CalendarStore
import dev.ikrar.sulo.shared.CalendarView
import dev.ikrar.sulo.shared.CourseStore
import dev.ikrar.sulo.shared.CourseTab
import dev.ikrar.sulo.shared.EntryStep
import dev.ikrar.sulo.shared.EntryNote
import dev.ikrar.sulo.shared.EntryStore
import dev.ikrar.sulo.shared.GradeCover
import dev.ikrar.sulo.shared.LockStore
import dev.ikrar.sulo.shared.NewsOpens
import dev.ikrar.sulo.shared.NewsStore
import dev.ikrar.sulo.shared.NoticeStore
import dev.ikrar.sulo.shared.SampleClock
import dev.ikrar.sulo.shared.SampleNotice
import dev.ikrar.sulo.shared.SampleScan
import dev.ikrar.sulo.shared.SampleSend
import dev.ikrar.sulo.shared.SampleStart
import dev.ikrar.sulo.shared.SampleWelcome
import dev.ikrar.sulo.shared.WelcomeStore
import dev.ikrar.sulo.shared.ScanStore
import dev.ikrar.sulo.shared.ShareStore
import dev.ikrar.sulo.shared.StudyStore
import dev.ikrar.sulo.shared.SubmitStore
import dev.ikrar.sulo.shared.TaskListStore
import dev.ikrar.sulo.shared.TodayStore
import dev.ikrar.sulo.shared.live.AndroidSulo
import dev.ikrar.sulo.shared.live.NeosiaWeb
import dev.ikrar.sulo.shared.live.NoticePlace
import dev.ikrar.sulo.shared.live.NoticeTap
import dev.ikrar.sulo.shared.live.OfficialPage
import dev.ikrar.sulo.shared.live.SignedIn
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data object ListPlace

data class DetailPlace(val id: String)

/** [tab]: what it opens on, when something led straight there. */
data class CoursePlace(val id: String, val tab: CourseTab = CourseTab.MATERIALS)

/** "Tidak dipantau". */
data object OthersPlace

/** "Kabar", over whichever tab the bell was on. */
data object NewsPlace

/** "Studi dan nilai", and the simulation over it on a phone. */
data object StudyPlace

data object SimulationPlace

/** "Kamu", and one of the pages behind it. */
data object YouPlace

data class YouPagePlace(val page: YouPage)

/** Outlives a rotation or a fold, so the place and the list stay as they were. */
class TrialModel(start: SampleStart, play: SampleSend, firstTab: Tab, moment: String?, look: SampleScan, notice: SampleNotice, pause: SampleWelcome, entryAt: EntryStep?, started: OpeningHour?, phone: PhoneKind, private val sulo: AndroidSulo?, private val stopWatching: () -> Unit) : ViewModel() {
    val clock = sulo?.live?.clock ?: SampleClock.of(moment) { System.currentTimeMillis() / 1_000 }
    val store = sulo?.live?.tasks ?: TaskListStore.sample(clock, start)
    val submit = sulo?.live?.submit ?: SubmitStore.sample(store, clock, play)
    val share = ShareStore.sample(store, submit, clock)
    val courses = sulo?.live?.courses ?: CourseStore.sample(store, clock, start)
    val calendar = sulo?.live?.calendar ?: CalendarStore.sample(store, courses, clock, start)
    val news = sulo?.live?.news ?: NewsStore.sample(store, courses, clock, start)
    val notices = sulo?.notices(phone) ?: NoticeStore.sample(store, news, phone, clock, notice)
    private val cover = sulo?.live?.cover ?: GradeCover()
    val today = sulo?.live?.today(notices) ?: TodayStore.sample(store, courses, calendar, news, clock, start, cover, notices)
    val study = sulo?.live?.study ?: StudyStore.sample(clock, start, cover)
    private val stores = SuloStores(store, courses, calendar, news, today, study, cover, submit, share, notices)
    private val isKnown = sulo?.isKnown() == true
    val you = sulo?.live?.you(stores, phone, isKnown, sulo.settings()) ?: YouStore.sample(stores, phone, clock, start)
    val entry = sulo?.live?.entry(stores, you, isKnown) ?: EntryStore.sample(stores, you, clock, start, entryAt)

    /** "Masuk otomatis". */
    val auto: AutoStore = sulo?.live?.auto ?: AutoStore.sample({ Account.entries.filter(::hasConnected).toSet() }, viewModelScope)

    /** Whose password "Matikan masuk otomatis?" is about. */
    var turningOff by mutableStateOf<Account?>(null)

    fun switchAuto(account: Account, on: Boolean) {
        // Switched off from afar it can only be deleted.
        if (on && auto.current().row(account).isAllowed) auto.open(account) else turningOff = account
    }

    /** "Masuk lagi": once on the site's own page, or from now on by Sulo. The first time it is always the page. */
    fun signIn(account: Account) {
        val isBack = entry.state.value.open && hasConnected(account)
        if (!isBack || !auto.signInAgain(account)) entry.openSignIn(account)
    }

    /** NEOSIA was just connected. Then comes "Mau kunci Sulo juga?", but not after "Nanti saja". */
    fun offerAuto() {
        viewModelScope.launch {
            auto.refresh()
            auto.offer {
                val row = auto.current().row(Account.NEOSIA)
                if ((row.on || !row.isAllowed) && !you.state.value.settings.lock) offersLock = true
            }
        }
    }

    /** The site's own page; null in the trial, which opens none, and for NEOSIA, which has [neosiaWeb]. */
    fun officialPage(account: Account): OfficialPage? = when (account) {
        Account.SIKOLA -> sulo?.page
        Account.NEOSIA -> null
        Account.SIPAKAMASE -> sulo?.sipakamase
    }

    val neosiaWeb: NeosiaWeb? get() = sulo?.neosia

    fun hasConnected(account: Account): Boolean = you.state.value.accounts.first { it.account == account }.status != AccountStatus.NOT_CONNECTED

    /** A material on this phone; null in the trial, which has none. */
    val savedFile: (suspend (String) -> File?)? = sulo?.let { it::savedFile }

    /** After the official page, while Sulo looks who it let in. */
    var arriving by mutableStateOf(false)
        private set

    /** "Selamat datang kembali", after a long time away. */
    val welcome = sulo?.let { it.live.welcome(entry, it.lastOpened()) } ?: WelcomeStore.sample(store, news, notices, entry, clock, pause)
    /** Null in the trial, which fetches none. */
    fun skies(): Map<String, File>? = sulo?.skies()

    val lock = LockStore(you) { SystemClock.elapsedRealtime() / 1_000 }

    /** The whole film only at the very first start; after that the short one. */
    val opening = OpeningClock(OpeningFilm(brief = entry.state.value.step != EntryStep.OPENING), started)

    /** "Mau kunci Sulo juga?" waits for the pages. */
    var offersLock by mutableStateOf(false)
    val scan = sulo?.live?.scan ?: ScanStore.sample(courses, calendar, clock, look, slowness = 1)

    /** SIKOLA's page for a typed code, while it is open. */
    var codeVisit by mutableStateOf<CodeVisit?>(null)
        private set

    /** False in the trial, which opens no page of SIKOLA. */
    fun typeCode(courseId: String): Boolean {
        val sulo = sulo ?: return false
        if (codeVisit != null) return true
        val visit = CodeVisit()
        codeVisit = visit
        viewModelScope.launch {
            try {
                sulo.typeCode(courseId, visit::show)
            } finally {
                visit.close(isStillIn = true)
                if (codeVisit == visit) codeVisit = null
            }
        }
        return true
    }

    fun closeCode(isStillIn: Boolean) {
        codeVisit?.close(isStillIn)
        codeVisit = null
    }

    /** SIKOLA is not kept waiting for a page nobody sees any more. */
    override fun onCleared() = closeCode(isStillIn = true)

    var tab by mutableStateOf(firstTab)
    val places = mutableStateListOf<Any>(ListPlace)

    /** What a tablet shows beside the list of news. Null: the first that can be opened. */
    var chosenNews by mutableStateOf<String?>(null)
    private var reading: Job? = null

    fun open(id: String) = go(DetailPlace(id))

    fun openCourse(id: String, tab: CourseTab = CourseTab.MATERIALS) {
        courses.opened(id)
        go(CoursePlace(id, tab))
    }

    fun openNews(row: String? = null) {
        chosenNews = row
        closeYou()
        go(NewsPlace)
    }

    fun openYou() {
        closeNews()
        go(YouPlace)
    }

    fun openYouPage(page: YouPage) = go(YouPagePlace(page))

    /** Tablet: the page open beside the list. Null: none was chosen yet. */
    val youPage: YouPage? get() = places.filterIsInstance<YouPagePlace>().lastOrNull()?.page

    fun showYouPage(page: YouPage) {
        places.removeAll { it is YouPagePlace }
        places.add(YouPagePlace(page))
    }

    fun closeYou() {
        places.removeAll { it == YouPlace || it is YouPagePlace }
    }

    /** Whenever Sulo comes to the screen: first what the phone holds, then what is new. */
    fun cameToScreen(context: Context) {
        val live = sulo?.live ?: return
        noticeDesk(context, sulo).isOpen = true
        phoneAllows(context)
        val opening = viewModelScope.launch {
            live.start()
            if (entry.state.value.open) live.opened()
        }
        watching?.cancel()
        watching = viewModelScope.launch {
            opening.join()
            sulo.whileOpen(context) { entry.state.value.open }
        }
    }

    private var watching: Job? = null

    fun leftScreen(context: Context) {
        watching?.cancel()
        watching = null
        sulo ?: return
        noticeDesk(context, sulo).isOpen = false
        sulo.left(context) { Watching.plan(context, it) }
    }

    /** What the phone forbids, for the calm lines about it. The trial shows its own. */
    fun phoneAllows(context: Context) {
        if (sulo != null) you.phoneAllows(notices = context.mayNotify(), checks = context.mayWorkClosed())
    }

    /** The student just said yes or no: what is due may come now. */
    fun answeredNotices(context: Context) {
        phoneAllows(context)
        viewModelScope.launch { sulo?.remind() }
    }

    /** "Kumpulkan" on a notification: the task whose page opens the file picker at once. */
    var handsIn by mutableStateOf<String?>(null)
    private var following: Job? = null

    /** A tap on a notification, once the pages know what it is about. */
    fun follow(tap: NoticeTap, handsIn: Boolean, wide: Boolean) {
        welcome.leave()
        scan.state.value.camera?.let { scan.close() }
        following?.cancel()
        following = viewModelScope.launch {
            entry.state.first { it.open }
            store.state.first { !store.isLoading() }
            this@TrialModel.handsIn = null
            lead(tap, wide)
            if (handsIn && tap.to == NoticePlace.TASK) this@TrialModel.handsIn = tap.id
        }
    }

    private fun lead(tap: NoticeTap, wide: Boolean) {
        closeNews()
        closeYou()
        when (tap.to) {
            NoticePlace.TODAY -> switchTo(Tab.TODAY)
            NoticePlace.TASKS -> switchTo(Tab.TASKS)
            NoticePlace.TASK -> leadToTask(tap.id, wide)
            NoticePlace.NEWS -> leadToNews(tap.id, wide)
            NoticePlace.ALL_NEWS -> openNews()
            NoticePlace.COURSE -> leadToCourse(tap.id, CourseTab.MATERIALS, wide)
            NoticePlace.CALENDAR -> leadToDay(tap.id, wide)
            NoticePlace.SIGN_IN -> Account.entries.firstOrNull { it.name == tap.id }?.let(::signIn) ?: openYou()
            NoticePlace.ACCOUNTS -> openYou()
            NoticePlace.NEOSIA -> {
                openYou()
                openYouPage(YouPage.NEOSIA)
            }
        }
    }

    private fun leadToTask(id: String, wide: Boolean) = when {
        // Gone from SIKOLA since.
        store.detail(id) == null -> switchTo(Tab.TASKS)
        wide -> showTask(id)
        else -> {
            switchTo(Tab.TASKS)
            open(id)
        }
    }

    private fun leadToCourse(id: String, at: CourseTab, wide: Boolean) {
        if (wide) {
            beside(CoursePlace(id, at))
            showTab(Tab.COURSES)
        } else {
            openCourse(id, at)
        }
    }

    /** To what it is about; what is read inside Kabar opens there. */
    private fun leadToNews(id: String, wide: Boolean) {
        val row = news.find(id) ?: return openNews()
        if (row.opens != NewsOpens.ARTICLE) news.open(id)
        when (row.opens) {
            NewsOpens.TASK -> leadToTask(row.target, wide)
            NewsOpens.COURSE -> leadToCourse(row.target, row.tab, wide)
            NewsOpens.CALENDAR -> leadToDay(row.target, wide)
            NewsOpens.STUDY -> if (wide) showStudy() else openStudy()
            NewsOpens.ARTICLE, NewsOpens.LINK, NewsOpens.NOTHING -> openNews(id)
        }
    }

    /** The official page let someone in, and the web view holds [cookies]. */
    fun arrived(account: Account, cookies: String) {
        val sulo = sulo ?: return
        if (arriving) return
        arriving = true
        viewModelScope.launch {
            val result = try {
                if (account == Account.SIPAKAMASE) sulo.arrivedAtSipakamase(cookies) else sulo.arrived(cookies)
            } finally {
                arriving = false
            }
            when (result) {
                SignedIn.READY -> {
                    val comesBack = entry.state.value.open
                    entry.signedIn(name = "", sameStudent = true)
                    if (comesBack && account == Account.SIKOLA) sulo.live.opened()
                }
                SignedIn.OTHER_ACCOUNT -> entry.signedIn(name = "", sameStudent = false)
                SignedIn.AGAIN -> entry.closeSignIn()
                SignedIn.LATER -> entry.closeSignIn(EntryNote.OFFLINE)
            }
        }
    }

    /** "Pakai akun ini": the data of the one before is gone before the new one's is read. */
    fun useOther() {
        val live = sulo?.live ?: return entry.useOther(EntryStore.SAMPLE_NAME)
        viewModelScope.launch {
            when {
                live.useOther() -> entry.useOther(name = "")
                live.isKnown() -> keepEarlier()
                // Half of it is gone, and what was to go must not stay.
                else -> leaveSulo()
            }
        }
    }

    /** "Batal": the other student's session does not stay on this phone. */
    fun keepEarlier() {
        entry.keepOld()
        val live = sulo?.live ?: return
        viewModelScope.launch { live.keepEarlier() }
    }

    /** Everything goes, so there is nothing to come back to either. */
    fun leaveSulo() {
        val live = sulo?.live
        turningOff = null
        offersLock = false
        auto.forget()
        if (live == null) {
            you.signOut()
        } else {
            you.leave()
            viewModelScope.launch { you.left(live.wipe(stopSchedules = { stopWatching() }, clearNotifications = { sulo?.forgetNotices() })) }
        }
        switchTo(Tab.TODAY)
        chosenNews = null
    }

    fun signedIn(account: Account, sameStudent: Boolean) {
        entry.signedIn(EntryStore.SAMPLE_NAME, sameStudent)
        if (account == Account.NEOSIA) offerAuto() else auto.look()
    }

    fun closeNews() {
        places.removeAll { it == NewsPlace }
    }

    /** Tablet: the tab comes back as it was left, and news make room for it. Pressed again, Kuliah shows its list. */
    fun showTab(next: Tab) {
        if (next == Tab.COURSES && tab == next && NewsPlace !in places && YouPlace !in places) closeStudy()
        closeNews()
        closeYou()
        tab = next
    }

    fun showTask(id: String) {
        beside(DetailPlace(id))
        showTab(Tab.TASKS)
    }

    fun showCourse(id: String) {
        beside(CoursePlace(id))
        showTab(Tab.COURSES)
    }

    fun openOthers() = go(OthersPlace)

    fun openStudy() = go(StudyPlace)

    fun openSimulation() = go(SimulationPlace)

    fun showStudy() {
        closeStudy()
        showTab(Tab.COURSES)
        go(StudyPlace)
    }

    fun closeStudy() {
        places.removeAll { it == StudyPlace || it == SimulationPlace }
    }

    /** [key]: a day as the calendar names it. Empty: wherever it stands. */
    fun lookAt(key: String) {
        if (key.isEmpty()) return
        calendar.select(CalendarView.MONTH)
        calendar.choose(key)
    }

    fun leadToDay(key: String, wide: Boolean) {
        lookAt(key)
        if (wide) showTab(Tab.CALENDAR) else switchTo(Tab.CALENDAR)
    }

    private fun go(place: Any) {
        if (places.lastOrNull() != place) places.add(place)
    }

    /** From the tab bar: always the first page of that tab. */
    fun switchTo(next: Tab) {
        while (places.size > 1) places.removeAt(places.lastIndex)
        tab = next
    }

    /** On a tablet each tab keeps one page open beside its list. */
    fun beside(place: Any) {
        places.removeAll { it != ListPlace && it != NewsPlace && it != YouPlace && it !is YouPagePlace && (it is DetailPlace) == (place is DetailPlace) }
        places.add(place)
        if (place is CoursePlace) courses.opened(place.id)
    }

    fun closeTask() {
        places.removeAll { it is DetailPlace }
    }

    /** Leaves "Terkumpul" for the list, or for the task that comes next. */
    fun leaveReceipt(next: String? = null) {
        tab = Tab.TASKS
        while (places.size > 1) places.removeAt(places.lastIndex)
        next?.let(::open)
        submit.leaveReceipt()
    }

    /** Reads names and sizes at once, while the leave to do so lasts. A rotation in between loses nothing. */
    fun receive(context: Context, intent: Intent) {
        // The file is what they came for.
        welcome.leave()
        scan.state.value.camera?.let { scan.close() }
        share.coming()
        reading?.cancel()
        reading = viewModelScope.launch {
            share.receive(withContext(Dispatchers.IO) { context.sharedFiles(intent).map(context::readPicked) })
        }
    }

    /** The chosen task's page, with the usual sheet over it. */
    fun openShared() {
        val id = share.proceed() ?: return
        switchTo(Tab.TASKS)
        open(id)
    }

    fun back() {
        if (places.size > 1) places.removeAt(places.lastIndex)
    }
}

class MainActivity : ComponentActivity() {
    /** `adb shell am start -n dev.ikrar.sulo.coba/.MainActivity --es keadaan kosong` opens an empty list, `--es kiriman putus` loses a file on its way, `--es tempat tugas`, `kalender`, `kuliah`, `studi`, `simulasi` or `kabar` starts there, `--es teks kecil` starts with small letters, `--es jam 2026-11-16T13:48` starts at that moment, `--es pindai tercatat` lets the camera find a made-up code, `--es keadaan baru` starts as on a new phone, `--es tempat masuk-courses` at that step, `--es kunci nyala` with the lock on, `--es sulo gangguan` with a message from Sulo, `--es kembali kabar` after 17 days away, `--es tema merdeka` under the sky in that folder of the app's own files, and so on. */
    private val model: TrialModel by viewModels {
        viewModelFactory {
            initializer {
                val first = when (intent.getStringExtra("tempat")) {
                    "kuliah", "studi", "simulasi" -> Tab.COURSES
                    "kalender" -> Tab.CALENDAR
                    "tugas" -> Tab.TASKS
                    else -> Tab.TODAY
                }
                val sulo = openSulo(applicationContext)
                // Beside the real tasks nothing made up may stand.
                TrialModel(if (sulo != null) SampleStart.NOTHING else SampleStart.of(intent.getStringExtra("keadaan")), SampleSend.of(intent.getStringExtra("kiriman")), first, intent.getStringExtra("jam"), SampleScan.of(intent.getStringExtra("pindai")), SampleNotice.of(intent.getStringExtra("sulo")), SampleWelcome.of(intent.getStringExtra("kembali")), EntryStep.entries.firstOrNull { "masuk-${it.name.lowercase()}" == intent.getStringExtra("tempat") }, OpeningHour.started(applicationContext), resources.configuration.phone, sulo, { Watching.stop(applicationContext) }).apply {
                    TextSize.entries.firstOrNull { it.label.lowercase().replace(' ', '-') == intent.getStringExtra("teks") }?.let(you::textSize)
                    if (intent.getStringExtra("kunci") == "nyala") {
                        you.lock(true)
                        lock.ask()
                    }
                    when (intent.getStringExtra("tempat")) {
                        "kabar" -> openNews()
                        "kamu" -> openYou()
                        "studi" -> openStudy()
                        "simulasi" -> {
                            openStudy()
                            openSimulation()
                        }
                        else -> YouPage.entries.firstOrNull { "kamu-${it.name.lowercase()}" == intent.getStringExtra("tempat") }?.let {
                            openYou()
                            openYouPage(it)
                        }
                    }
                }
            }
        }
    }

    /** Here and not in the page, because every dialog and menu opens its own window and reads the size from the activity. */
    override fun attachBaseContext(base: Context) {
        // The pages are drawn for their own size. Whoever needs larger letters than this chooses them in Sulo.
        if (base.resources.configuration.fontScale > TextSize.MOST) applyOverrideConfiguration(Configuration().apply { fontScale = TextSize.MOST })
        super.attachBaseContext(base)
    }

    private var sky by mutableStateOf(SkyPictures())

    /** A name and never a path: any app may start this one with words of its own. */
    private fun trialSkies(): Map<String, File> = intent.getStringExtra("tema")?.takeIf { it.matches(Regex("[a-z0-9-]+")) }
        ?.let { File(getExternalFilesDir("tema"), it).listFiles() }.orEmpty().filter { it.extension == "webp" }.associateBy { it.nameWithoutExtension }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // The opening begins with the very picture the phone shows. Android would fade its own out first, and Sulo with it.
        if (Build.VERSION.SDK_INT >= 31) splashScreen.setOnExitAnimationListener { it.remove() }
        val phoneLock = PhoneLock(this)
        // The dark of the start belongs to the opening alone.
        if (model.opening.over) window.setBackgroundDrawableResource(R.color.page)
        // A page that is drawn again, after a rotation or a rest, has had them already.
        if (savedInstanceState == null && intent.isShare) model.receive(applicationContext, intent)
        if (savedInstanceState == null) follow(intent)
        if (savedInstanceState == null && intent.hasExtra("notif")) showSamples(applicationContext, intent.getStringExtra("notif"))
        setContent(window.decorView.ownMotion(lifecycle) { model.you.state.value.settings.motion }) {
            Look(model.you.state.collectAsState().value.settings) { CompositionLocalProvider(LocalPhoneLock provides phoneLock, LocalSkyPictures provides sky) { TrialApp(model) } }
        }
    }

    override fun onStart() {
        super.onStart()
        val pictures = model.skies() ?: trialSkies()
        if (pictures != sky.files) sky = SkyPictures(pictures)
        model.cameToScreen(applicationContext)
    }

    override fun onStop() {
        super.onStop()
        model.leftScreen(applicationContext)
        OpeningHour.left(this, model.clock.now())
    }

    /** Shared while Sulo was open already. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.isShare) model.receive(applicationContext, intent)
        follow(intent)
    }

    /** Opened again from the list of recent apps, the same intent comes back: that is no tap. */
    private fun follow(intent: Intent) {
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        intent.noticeTap(packageName)?.let { model.follow(it, intent.handsIn, wide = resources.configuration.screenWidthDp >= TwoPanels.value) }
    }
}
