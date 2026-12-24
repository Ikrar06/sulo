package dev.ikrar.sulo.coba

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import dev.ikrar.sulo.shared.CoursesShow
import dev.ikrar.sulo.shared.ListShows
import dev.ikrar.sulo.shared.Receipt

/** From this width on, list and detail sit side by side (tablets, open foldables). */
private val TwoPanels = 840.dp
private const val SLIDE_MS = 320
private const val LEAVE_MS = 220

@Composable
fun TrialApp(model: TrialModel) {
    val flight = remember { Flight() }
    CompositionLocalProvider(LocalFlight provides flight) { Everything(model) }
}

@Composable
private fun Everything(model: TrialModel) {
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.page)) {
        val receipt = model.submit.state.collectAsState().value.receipt
        // Kept for as long as the page fades away.
        val last = remember { arrayOfNulls<Receipt>(1) }.also { if (receipt != null) it[0] = receipt }
        val wide = maxWidth >= TwoPanels
        // Under "Terkumpul" everything is still there, but a screen reader must not walk into it.
        Box(if (receipt == null) Modifier else Modifier.clearAndSetSemantics {}) {
            if (wide) SideBySide(model, this@BoxWithConstraints.maxWidth) else OneAtATime(model)
        }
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
                    CourseScreen(model.courses, model.store, it.id, model::back, model::open, missing())
                    FloatingTabs(model)
                }
            }
            entry<OthersPlace> { OthersScreen(model.courses, model::back) }
        },
    )
}

@Composable
private fun Tabs(model: TrialModel) {
    val tab = model.tab
    Box(Modifier.fillMaxSize().background(colors.page)) {
        when (tab) {
            Tab.TASKS -> TaskListScreen(model.store, model::open, missing())
            Tab.COURSES -> CourseListScreen(model.courses, model::openCourse, model::openOthers, missing())
            Tab.CALENDAR -> {
                val calls = remember(model) { CalendarCalls(model.calendar, model.store, wide = false, model::open, model::openCourse) }
                CalendarScreen(calls, missing())
                CalendarSheets(calls)
            }
            Tab.TODAY -> NotInTrial(tab)
        }
        FloatingTabs(model)
    }
}

@Composable
private fun BoxScope.FloatingTabs(model: TrialModel) {
    TabBar(model.tab, model::switchTo, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 4.dp).staysOver("tabs"))
}

@Composable
private fun NotInTrial(tab: Tab) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("${tab.label} belum ada di percobaan ini.", style = Type.body, color = colors.muted)
    }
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
    Box(Modifier.fillMaxSize()) {
        Sky(R.drawable.sky_wide_noon, R.drawable.sky_wide_noon_dark, Modifier.fillMaxSize())
        Row(Modifier.safeDrawingPadding().padding(start = 18.dp, top = 12.dp, end = 24.dp, bottom = 12.dp)) {
            Box(Modifier.fillMaxHeight().width(80.dp)) {
                Rail(model.tab, {
                    if (it != Tab.TODAY) {
                        model.tab = it
                    } else {
                        missing(it.label)
                    }
                }, Modifier.align(Alignment.Center))
                Avatar("I", Modifier.align(Alignment.BottomCenter)) { missing("Halaman Kamu") }
            }
            when (model.tab) {
                Tab.COURSES -> CoursesBeside(model, listWidth, missing)
                // Here the month is the wide one: 648 beside 476 on a 1280 wide tablet.
                Tab.CALENDAR -> CalendarBeside(model, min(648.dp, width * 0.506f), missing)
                else -> TasksBeside(model, listWidth, missing)
            }
        }
    }
}

/** A title on the sky with the list's sheet under it, and the open page's sheet at the right. [page] null: one wide sheet. */
@Composable
private fun RowScope.TwoSheets(listWidth: Dp, title: @Composable () -> Unit, list: @Composable () -> Unit, page: (@Composable () -> Unit)?) {
    val sheet = Modifier.clip(RoundedCornerShape(32.dp)).background(colors.page)
    Column(Modifier.padding(start = 18.dp).then(if (page == null) Modifier.weight(1f) else Modifier.width(listWidth))) {
        title()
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
private fun RowScope.CalendarBeside(model: TrialModel, monthWidth: Dp, missing: (String) -> Unit) {
    val state by model.calendar.state.collectAsState()
    // What a row opens has its own place on a tablet: its tab, open beside the list there.
    val calls = remember(model) {
        CalendarCalls(
            model.calendar, model.store, wide = true,
            toTask = {
                model.beside(DetailPlace(it))
                model.tab = Tab.TASKS
            },
            toCourse = {
                model.beside(CoursePlace(it))
                model.tab = Tab.COURSES
            },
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
            CourseListPanel(model.courses, chosen, others, { model.beside(CoursePlace(it)) }, { model.beside(OthersPlace) }, missing)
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
                            model.courses, model.store, chosen,
                            // A task has its own place on a tablet: the Tugas tab, open beside its list.
                            onTask = {
                                model.beside(DetailPlace(it))
                                model.tab = Tab.TASKS
                            },
                            missing,
                        )
                    }
                }
            }
        },
    )
}
