package dev.ikrar.sulo.coba

import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import dev.ikrar.sulo.shared.Account
import dev.ikrar.sulo.shared.ScanTexts
import dev.ikrar.sulo.shared.CourseTab
import dev.ikrar.sulo.shared.CoursesShow
import dev.ikrar.sulo.shared.EntryStep
import dev.ikrar.sulo.shared.ListShows
import dev.ikrar.sulo.shared.LockShows
import dev.ikrar.sulo.shared.NewsRow
import dev.ikrar.sulo.shared.NewsShow
import dev.ikrar.sulo.shared.Receipt
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** From this width on, list and detail sit side by side (tablets, open foldables). */
val TwoPanels = 840.dp
private const val SLIDE_MS = 320
private const val LEAVE_MS = 220

/** Who knows which task a notification's "Kumpulkan" was for. */
val LocalHandsIn = staticCompositionLocalOf<TrialModel?> { null }

@Composable
fun TrialApp(model: TrialModel) {
    val flight = remember { Flight() }
    CompositionLocalProvider(LocalFlight provides flight, LocalSavedFile provides model.savedFile, LocalHandsIn provides model) { UnderOneSky(model.clock) { Layers(model) } }
}

/** From back to front: the way in or Sulo itself, an official page, the lock, and the opening over all of it. */
@Composable
private fun Layers(model: TrialModel) {
    val entry by model.entry.state.collectAsState()
    val lock by model.lock.state.collectAsState()
    val settings = LocalSettings.current
    val film = model.opening
    val dark = isDark()
    val phoneDark = isSystemInDarkTheme()
    val mood = LocalMood.current
    val locked = lock.shows != LockShows.OPEN
    val official = entry.signIn != null
    val gated = model.notices.state.collectAsState().value.gate != null
    val welcome = model.welcome.state.collectAsState().value?.takeIf { entry.open }
    val welcomed = welcome != null
    val auto by model.auto.state.collectAsState()
    WatchesLock(model.lock, settings.lock)
    LifecycleStartEffect(model.welcome) {
        model.welcome.back()
        onStopOrDispose { model.welcome.away() }
    }
    val ink = remember(film, locked, gated, welcomed, official, dark, mood, phoneDark) {
        { if (film.covers) phoneDark || film.beganDark else if (locked || gated || welcomed) dark || mood.dark else if (official) dark else null }
    }
    val window = LocalActivity.current?.window
    LaunchedEffect(film.over) { if (film.over) window?.setBackgroundDrawableResource(R.color.page) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= TwoPanels
        val ready = rememberSkyAhead(wide, needed = !entry.open)
        val notices by model.notices.state.collectAsState()
        val gate = notices.gate
        // The gate covers what the lock covers, and also every sheet that was open under it.
        CompositionLocalProvider(LocalLocked provides (locked || gate != null || welcomed)) {
            // Nothing under the lock may be read out either.
            Box(if (locked || official || gate != null || welcomed || auto.covers(wide)) Modifier.clearAndSetSemantics {} else Modifier) {
                // A sheet would stand over SIKOLA's own page; it is there again afterwards.
                CompositionLocalProvider(LocalInk provides ink, LocalLocked provides (LocalLocked.current || official)) {
                    Crossfade(entry.open, animationSpec = tween(OPEN_MS), label = "open") { open -> if (open) Everything(model) else EntryScreen(model, wide, ready) }
                }
            }
            Box(if (locked || gate != null) Modifier.clearAndSetSemantics {} else Modifier) {
                SignIn(model, entry, wide)
                AutoLayer(model, wide)
            }
            val turnOn = rememberLockSwitch(model.you)
            if (model.offersLock && entry.open && !locked && gate == null && !welcomed && film.over) LockOffer(wide, { turnOn(true) }) { model.offersLock = false }
        }
        Box(if (locked || gate != null) Modifier.clearAndSetSemantics {} else Modifier) { WelcomeLayer(model, welcome, wide, seen = film.over && !locked && gate == null) }
        CompositionLocalProvider(LocalLocked provides locked) {
            val press = rememberNoticePress(model, wide)
            if (gate != null) Box(if (locked) Modifier.clearAndSetSemantics {} else Modifier) { UpdateGateScreen(gate, wide, press) }
            if (film.over && !welcomed && (entry.open || gate != null)) NoticeSheets(model.notices, wide, press)
        }
        LockScreen(model.lock, wide, asks = film.over, onLeave = model::leaveSulo)
        Opening(film, wide, ready = ready || film.film.brief) { if (entry.step == EntryStep.OPENING) model.entry.next() }
    }
}

/** The three large pictures of the way up are read before Sulo hops, not while it is in the air. */
@Composable
private fun rememberSkyAhead(wide: Boolean, needed: Boolean): Boolean {
    val flight = LocalFlight.current
    val resources = LocalResources.current
    val mood = LocalMood.current
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(needed) {
        if (needed) flight.pictures = withContext(Dispatchers.Default) { load(resources, wayOf(mood, wide)) }
        ready = needed
    }
    return ready
}

private const val OPEN_MS = 320

@Composable
private fun Everything(model: TrialModel) {
    // One look for every page: how long ago SIKOLA was read, and what has become late meanwhile.
    EveryMinute(model.store, model.store::look)
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.page)) {
        val receipt = model.submit.state.collectAsState().value.receipt
        // Kept for as long as the page fades away.
        val last = remember { arrayOfNulls<Receipt>(1) }.also { if (receipt != null) it[0] = receipt }
        val wide = maxWidth >= TwoPanels
        val scan = model.scan.state.collectAsState().value
        val scanning = scan.camera != null || scan.moment != null || model.codeVisit != null
        val signIn: () -> Unit = remember(model) { { model.signIn(Account.SIKOLA) } }
        val noPage = missing()
        val typeCode: (String) -> Unit = remember(model, noPage) { { if (!model.typeCode(it)) noPage(ScanTexts.PAGE) } }
        StatusBarInk(onSky = wide || receipt != null || scan.moment != null || !LocalCovers.current.any, onCamera = scan.camera != null)
        // Under "Terkumpul" and the camera everything is still there, but a screen reader must not walk into it.
        Box(if (receipt == null && !scanning) Modifier else Modifier.clearAndSetSemantics {}) {
            CompositionLocalProvider(LocalScan provides rememberScanCalls(model.scan, typeCode), LocalSignIn provides signIn,
                LocalYou provides YouDoor(model.you.state.collectAsState().value.initial, model::openYou),
            ) {
                if (wide) SideBySide(model, this@BoxWithConstraints.maxWidth) else OneAtATime(model)
            }
        }
        ScanSpace(model.scan, wide, signIn, typeCode, missing())
        model.officialPage(Account.SIKOLA)?.let { page -> model.codeVisit?.let { CodePage(it, page, model::closeCode) } }
        if (!scanning) ShareSheets(model.share, wide, model::openShared)
        // It brings itself on, from the sheet the file was sent in.
        AnimatedVisibility(receipt != null, enter = EnterTransition.None, exit = fadeOut(tween(LEAVE_MS))) {
            last[0]?.let { HandedInScreen(it, wide, missing(), onNext = model::leaveReceipt, onHome = { model.leaveReceipt() }) }
        }
    }
}

@Composable
private fun OneAtATime(model: TrialModel) {
    val slide = tween<androidx.compose.ui.unit.IntOffset>(SLIDE_MS, easing = FastOutSlowInEasing)
    val forward = slideInHorizontally(slide) { it } togetherWith (slideOutHorizontally(slide) { -it / 4 } + fadeOut(tween(SLIDE_MS)))
    val backward = (slideInHorizontally(slide) { -it / 4 } + fadeIn(tween(SLIDE_MS))) togetherWith slideOutHorizontally(slide) { it }
    SharedTransitionLayout {
        CompositionLocalProvider(LocalShared provides this) {
            Pages(model, { forward }, { backward })
        }
    }
}

@Composable
private fun Pages(model: TrialModel, forward: () -> ContentTransform, backward: () -> ContentTransform) {
    NavDisplay(
        backStack = model.places,
        onBack = { model.back() },
        transitionSpec = { forward() },
        popTransitionSpec = { backward() },
        predictivePopTransitionSpec = { backward() },
        entryProvider = entryProvider {
            entry<ListPlace> { Tabs(model) }
            entry<DetailPlace> { TaskDetailScreen(model.store, model.submit, it.id, model::back, missing()) }
            entry<CoursePlace> {
                Box(Modifier.fillMaxSize()) {
                    CourseScreen(model.courses, model.store, it.id, it.tab, model::back, model::open, missing())
                    FloatingTabs(model)
                }
            }
            entry<OthersPlace> { OthersScreen(model.courses, model::back) }
            entry<NewsPlace> { NewsScreen(model, missing()) }
            entry<YouPlace> { YouScreen(model, missing()) }
            entry<YouPagePlace> { YouPageScreen(model, it.page, missing()) }
            entry<StudyPlace> { StudyScreen(model.study, model::openSimulation, model::back, missing()) }
            entry<SimulationPlace> { SimulationScreen(model.study, model::back) }
        },
    )
}

@Composable
private fun Tabs(model: TrialModel) {
    val tab = model.tab
    Box(Modifier.fillMaxSize().background(colors.page)) {
        when (tab) {
            Tab.TASKS -> TaskListScreen(model.store, model::open, missing())
            Tab.COURSES -> CourseListScreen(model.courses, model::openCourse, model::openOthers, model::openStudy, missing())
            Tab.CALENDAR -> {
                val calls = remember(model) { CalendarCalls(model.calendar, model.store, wide = false, model::open, model::openCourse) }
                CalendarScreen(calls, missing())
                CalendarSheets(calls)
            }
            Tab.TODAY -> TodayScreen(model, missing())
        }
        FloatingTabs(model)
    }
}

@Composable
private fun BoxScope.FloatingTabs(model: TrialModel) {
    TabBar(model.tab, model::switchTo, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 4.dp).staysOver("tabs"))
}

/** Says so when a drawn button has nothing behind it yet. */
@Composable
private fun missing(): (String) -> Unit {
    val context = LocalContext.current
    return { Toast.makeText(context, "$it belum ada di percobaan ini.", Toast.LENGTH_SHORT).show() }
}

/** Tablet: the rail, then two sheets floating over one sky. */
@Composable
private fun SideBySide(model: TrialModel, width: Dp) {
    val missing = missing()
    // 394 on a 1280 wide tablet; narrower only when the page beside it would get too thin.
    val listWidth = min(394.dp, width * 0.36f)
    val news = NewsPlace in model.places
    val you = YouPlace in model.places
    Box(Modifier.fillMaxSize()) {
        Sky(SkyShape.WIDE, Modifier.fillMaxSize())
        Row(Modifier.safeDrawingPadding().padding(start = 18.dp, top = 12.dp, end = 24.dp, bottom = 12.dp)) {
            Box(Modifier.fillMaxHeight().width(80.dp)) {
                Rail(model.tab.takeIf { !news && !you }, model::showTab, Modifier.align(Alignment.Center))
                YouAvatar(Modifier.align(Alignment.BottomCenter))
            }
            if (you) YouSpace(model, listWidth, missing) else if (news) NewsSpace(model, listWidth, missing) else when (model.tab) {
                Tab.TODAY -> TodayBeside(model, missing)
                Tab.COURSES -> if (StudyPlace in model.places) StudyBeside(model.study, model::closeStudy, missing) else CoursesBeside(model, listWidth, missing)
                // Here the month is the wide one: 648 beside 476 on a 1280 wide tablet.
                Tab.CALENDAR -> CalendarBeside(model, min(648.dp, width * 0.506f), missing)
                Tab.TASKS -> TasksBeside(model, listWidth, missing)
            }
        }
    }
}

/** A title on the sky with the list's sheet under it, and the open page's sheet at the right. [page] null: one wide sheet. */
@Composable
fun RowScope.TwoSheets(listWidth: Dp, title: @Composable () -> Unit, list: @Composable () -> Unit, page: (@Composable () -> Unit)?) {
    val sheet = Modifier.clip(RoundedCornerShape(32.dp)).background(colors.page)
    Column(Modifier.padding(start = 18.dp).then(if (page == null) Modifier.weight(1f) else Modifier.width(listWidth))) {
        OnSky(title)
        Box(Modifier.padding(top = 15.dp).weight(1f).then(sheet)) { list() }
    }
    if (page != null) Box(Modifier.padding(start = 16.dp).fillMaxHeight().weight(1f).then(sheet)) { page() }
}

@Composable
private fun RowScope.TasksBeside(model: TrialModel, listWidth: Dp, missing: (String) -> Unit) {
    val state by model.store.state.collectAsState()
    val chosen = model.places.filterIsInstance<DetailPlace>().lastOrNull()?.id ?: state.sections.firstOrNull()?.rows?.firstOrNull()?.id
    // With no list there is nothing to open beside it: one wide sheet.
    val alone = state.shows == ListShows.NONE_YET || state.shows == ListShows.ALL_CLEAR
    TwoSheets(
        listWidth,
        title = {
            if (state.searching) {
                SearchBar(model.store, Modifier.heightIn(min = 65.dp))
            } else {
                ListTitle(state, Modifier.padding(horizontal = 12.dp), model.store::openSearch, missing, avatar = false)
            }
        },
        list = { TaskListPanel(model.store, chosen, alone, onOpen = { model.beside(DetailPlace(it)) }) },
        page = if (alone) null else {
            {
                Arriving(state.shows == ListShows.LOADING, Modifier.fillMaxSize(), bones = { DetailBones() }) {
                    if (chosen != null) TaskDetailPanel(model.store, model.submit, chosen, onRemoved = model::closeTask, missing)
                }
            }
        },
    )
}

@Composable
private fun RowScope.NewsSpace(model: TrialModel, listWidth: Dp, missing: (String) -> Unit) {
    val state by model.news.state.collectAsState()
    val rows = state.sections.flatMap { it.rows }
    // A filter that hides the open one leaves it standing beside the list.
    val last = remember { arrayOfNulls<NewsRow>(1) }
    val chosen = rows.firstOrNull { it.id == (model.chosenNews ?: last[0]?.id) } ?: last[0] ?: rows.firstOrNull { it.opens.beside }
    last[0] = chosen
    val alone = state.shows == NewsShow.NONE_YET
    val choose = rememberNewsChooser(model, missing)
    TwoSheets(
        listWidth,
        title = { NewsTitle(state, Modifier.padding(horizontal = 12.dp).heightIn(min = 65.dp)) },
        list = { NewsPanel(model.news, chosen?.id, choose) },
        page = if (alone) null else {
            { Arriving(state.shows == NewsShow.LOADING, Modifier.fillMaxSize(), bones = { DetailBones() }) { chosen?.let { NewsBeside(model, it, missing) } } }
        },
    )
}

@Composable
private fun RowScope.CalendarBeside(model: TrialModel, monthWidth: Dp, missing: (String) -> Unit) {
    val state by model.calendar.state.collectAsState()
    // What a row opens has its own place on a tablet: its tab, open beside the list there.
    val calls = remember(model) {
        CalendarCalls(
            model.calendar, model.store, wide = true,
            toTask = model::showTask,
            toCourse = model::showCourse,
        )
    }
    TwoSheets(
        monthWidth,
        title = { CalendarTitle(state, Modifier.padding(start = 12.dp, end = 16.dp).heightIn(min = 65.dp), avatar = false, { calls.ask(CalendarSheet.Academic) }, missing) },
        list = { CalendarPanel(calls) },
        page = { DayPanel(calls) },
    )
    CalendarSheets(calls)
}

@Composable
private fun RowScope.CoursesBeside(model: TrialModel, listWidth: Dp, missing: (String) -> Unit) {
    val state by model.courses.state.collectAsState()
    val place = model.places.lastOrNull { it is CoursePlace || it == OthersPlace }
    val others = place == OthersPlace
    val chosen = if (others) null else (place as? CoursePlace)?.id ?: state.rows.firstOrNull()?.id
    val alone = state.shows == CoursesShow.NONE_YET && place == null
    TwoSheets(
        listWidth,
        title = { CourseListTitle(state, Modifier.padding(horizontal = 12.dp).heightIn(min = 65.dp), avatar = false, missing) },
        list = {
            CourseListPanel(model.courses, chosen, others, { model.beside(CoursePlace(it)) }, { model.beside(OthersPlace) }, model::showStudy, missing)
        },
        page = if (alone) null else {
            {
                Arriving(
                    state.shows == CoursesShow.LOADING && !others,
                    Modifier.fillMaxSize(),
                    bones = { Box(Modifier.padding(horizontal = 32.dp, vertical = 24.dp)) { CourseBodySkeleton() } },
                ) {
                    when {
                        others -> OthersPanel(model.courses)
                        chosen != null -> CoursePanel(
                            model.courses, model.store, chosen, (place as? CoursePlace)?.tab ?: CourseTab.MATERIALS,
                            // A task has its own place on a tablet: the Tugas tab, open beside its list.
                            onTask = model::showTask,
                            missing,
                        )
                    }
                }
            }
        },
    )
}
