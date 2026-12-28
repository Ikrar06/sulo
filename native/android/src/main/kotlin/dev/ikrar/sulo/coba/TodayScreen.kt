package dev.ikrar.sulo.coba

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.NewsRow
import dev.ikrar.sulo.shared.NoticeButton
import dev.ikrar.sulo.shared.Texts
import dev.ikrar.sulo.shared.TodayAction
import dev.ikrar.sulo.shared.TodayButton
import dev.ikrar.sulo.shared.TodayState
import dev.ikrar.sulo.shared.TodayStore
import dev.ikrar.sulo.shared.TodayTexts

/** Everything the page can open. */
class TodayCalls(
    val model: TrialModel,
    val calendar: CalendarCalls,
    val handIn: (String) -> Unit,
    val toTab: (Tab) -> Unit,
    val scan: ScanCalls,
    val openNews: (NewsRow) -> Unit,
    val toStudy: () -> Unit,
    val notice: (NoticeButton) -> Unit,
    val missing: (String) -> Unit,
) {
    val store: TodayStore get() = model.today

    fun press(button: TodayButton) = act(button.action, button.target)

    fun press(button: NoticeButton) = notice(button)

    fun act(action: TodayAction, target: String = "") = when (action) {
        TodayAction.SCAN -> scan.scan("")
        TodayAction.CODE -> scan.code(target)
        TodayAction.COURSE -> calendar.toCourse(target)
        TodayAction.TASK -> calendar.toTask(target)
        TodayAction.HAND_IN -> handIn(target)
        TodayAction.CONNECT_NEOSIA, TodayAction.OPEN_NEOSIA -> missing("NEOSIA")
        TodayAction.OPEN_SIPAKAMASE -> missing("SIPAKAMASE")
    }

    fun openDay(key: String) {
        model.lookAt(key)
        toTab(Tab.CALENDAR)
    }
}

@Composable
private fun rememberCalls(model: TrialModel, wide: Boolean, missing: (String) -> Unit): TodayCalls {
    val context = LocalContext.current
    var handing by rememberSaveable { mutableStateOf("") }
    val pick = rememberFilePicker(model.submit, missing) { model.submit.pick(handing, it) }
    val toTask: (String) -> Unit = { if (wide) model.showTask(it) else model.open(it) }
    val toCourse: (String) -> Unit = { if (wide) model.showCourse(it) else model.openCourse(it) }
    val openRow = rememberNewsOpener(model, wide, missing)
    val rows = remember(model, wide) { CalendarCalls(model.calendar, model.store, wide, toTask, toCourse) }
    CalendarSheets(rows)
    if (handing.isNotEmpty()) {
        SubmitSheets(model.submit, handing, wide, pick, missing) {
            val link = model.store.detail(handing)?.link.orEmpty()
            if (link.isEmpty() || !context.openPage(link)) missing(Texts.OPEN_SIKOLA)
        }
    }
    return TodayCalls(
        model, rows,
        handIn = {
            handing = it
            pick()
        },
        toTab = { if (wide) model.tab = it else model.switchTo(it) },
        LocalScan.current,
        openNews = { if (wide && it.opens.beside) model.openNews(it.id).also { _ -> model.news.open(it.id) } else openRow(it) },
        toStudy = { if (wide) model.showStudy() else model.openStudy() },
        rememberNoticePress(model, wide),
        missing,
    )
}

private val SheetRound = 32.dp

/** From the header's top to the card's lower edge, however much the card holds, so the sheet always starts at one height. */
private val HeroHeight = 378.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(model: TrialModel, missing: (String) -> Unit) {
    val calls = rememberCalls(model, wide = false, missing)
    val state by model.today.state.collectAsState()
    EveryMinute(model.today, model.today::look)
    val scroll = rememberScrollState()
    var skyHeight by remember { mutableIntStateOf(0) }
    val bar = with(LocalDensity.current) { (SheetRound + PageBarHeight).roundToPx() } + WindowInsets.statusBars.getTop(LocalDensity.current)
    val covered by remember(bar) { derivedStateOf { skyHeight > 0 && scroll.value > skyHeight - bar } }
    CoversSky(covered)
    val pull = rememberPullToRefreshState()
    Box(Modifier.fillMaxSize().background(colors.page)) {
        PullToRefreshBox(
            state.refreshing,
            // Nothing to pull while the first read is still running.
            { if (!state.loading) model.today.refresh() },
            Modifier.fillMaxSize(),
            state = pull,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    pull, state.refreshing, Modifier.align(Alignment.TopCenter).statusBarsPadding(), containerColor = colors.bar, color = colors.text,
                )
            },
        ) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                Box(Modifier.fillMaxWidth().onSizeChanged { skyHeight = it.height }) {
                    Sky(SkyShape.TALL, Modifier.matchParentSize())
                    OnSky {
                        Box(Modifier.statusBarsPadding().padding(top = 11.dp, bottom = 14.dp + SheetRound).fillMaxWidth().heightIn(min = HeroHeight)) {
                            Header(state, calls, Modifier.padding(start = 24.dp, end = 20.dp))
                            Arriving(
                                state.loading,
                                Modifier.align(Alignment.BottomStart).padding(top = if (largeText()) 76.dp else 56.dp),
                                bones = { HeroBones() },
                            ) { Lead(state, calls, words = Modifier.padding(horizontal = 24.dp), card = Modifier.padding(horizontal = 16.dp)) }
                        }
                    }
                }
                Column(
                    Modifier
                        .offset(y = -SheetRound)
                        .fillMaxWidth()
                        .shade(RoundedCornerShape(SheetRound), Fixed.pageShade, 0.4f, (-18).dp, 40.dp, (-22).dp)
                        .clip(RoundedCornerShape(topStart = SheetRound, topEnd = SheetRound))
                        .background(colors.page)
                        .navigationBarsPadding()
                        .padding(top = 20.dp, bottom = 64.dp),
                ) {
                    Arriving(state.loading, bones = { SectionBones(22.dp) }) { TodaySections(state, calls, edge = 22.dp, wide = false) }
                }
            }
        }
        CoveredBar(state, calls, covered)
        // Said here after leaving Sulo: the page it was said on is gone.
        val said = model.you.state.collectAsState().value.notice
        Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 22.dp, end = 22.dp, bottom = 80.dp)) { 
            if (said.isEmpty()) TakeBackBar(model) else NoticeBar(said, canUndo = false, onUndo = {})
        }
    }
}

/** A ticked task and a swiped row of news can be taken back here too. */
@Composable
private fun TakeBackBar(model: TrialModel) {
    val news by model.news.state.collectAsState()
    val tasks by model.store.state.collectAsState()
    val isTask = tasks.canUndo
    // One bar for both, so that it comes and goes the same way.
    NoticeBar(if (isTask) tasks.notice else news.notice, isTask || news.canUndo) { if (isTask) model.store.undo() else model.news.undo() }
}

/** Once the sheet has scrolled over the sky, the day and the two buttons stand on the page's own ground. */
@Composable
private fun CoveredBar(state: TodayState, calls: TodayCalls, covered: Boolean) {
    AnimatedVisibility(covered, enter = fadeIn(tween(140)), exit = fadeOut(tween(140))) {
        Box(Modifier.fillMaxWidth().background(colors.page).statusBarsPadding().padding(start = 24.dp, top = 7.dp, end = 20.dp, bottom = 7.dp)) {
            Header(state, calls)
        }
    }
}

@Composable
private fun Header(state: TodayState, calls: TodayCalls, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        DayAndRead(state, Modifier.weight(1f))
        Bell(state.unread) { calls.model.openNews() }
        YouAvatar()
    }
}

/** The day, and under it how long ago SIKOLA was read. */
@Composable
private fun DayAndRead(state: TodayState, modifier: Modifier) {
    Column(modifier) {
        Text(state.date, style = Type.heading, color = colors.text)
        if (state.updated.isNotEmpty()) Text(state.updated, style = Type.caption, color = colors.text)
    }
}

@Composable
fun Bell(unread: Boolean, onClick: () -> Unit) {
    Box {
        GlassButton(Icons.bell, if (unread) TodayTexts.BELL_NEW else TodayTexts.BELL, onClick = onClick)
        if (unread) {
            Box(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 9.dp).size(14.dp).background(androidx.compose.ui.graphics.Color.White, CircleShape), contentAlignment = Alignment.Center) {
                Spacer(Modifier.size(10.dp).background(Fixed.bellDot, CircleShape))
            }
        }
    }
}

/** What matters now, and what to do about it. */
@Composable
private fun Lead(state: TodayState, calls: TodayCalls, words: Modifier, card: Modifier) {
    Column(Modifier.fillMaxWidth()) {
        HeroWords(state.hero, words)
        state.card?.let { HeroCard(it, calls, card.padding(top = if (state.hero.progress != null) 19.dp else 27.dp)) }
    }
}

/** On a tablet the words and the card on the sky are drawn a quarter larger. */
private const val WIDE_LEAD = 1.25f

/** Tablet: now and the week on the sky at the left, everything else on one sheet at the right. */
@Composable
fun RowScope.TodayBeside(model: TrialModel, missing: (String) -> Unit) {
    val calls = rememberCalls(model, wide = true, missing)
    val state by model.today.state.collectAsState()
    EveryMinute(model.today, model.today::look)
    // 484 beside 610, as drawn.
    Column(Modifier.padding(start = 18.dp).weight(484f).fillMaxHeight().verticalScroll(rememberScrollState())) {
        OnSky {
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                DayAndRead(state, Modifier.weight(1f))
                Bell(state.unread) { model.openNews() }
            }
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density * WIDE_LEAD, density.fontScale)) {
                Arriving(state.loading, Modifier.padding(top = 10.dp), bones = { HeroBones(edge = 0.dp) }) { Lead(state, calls, Modifier, Modifier) }
            }
        }
        if (!state.loading) DaysOnSky(state, calls, Modifier.padding(top = 20.dp, bottom = 4.dp))
    }
    BoxWithConstraints(Modifier.padding(start = 24.dp).weight(610f).fillMaxHeight().clip(RoundedCornerShape(32.dp)).background(colors.page)) {
        val inFour = maxWidth >= 520.dp
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 20.dp, bottom = 24.dp)) {
            Arriving(state.loading, bones = { SectionBones(24.dp) }) { TodaySections(state, calls, edge = 24.dp, wide = true, inFour) }
        }
        Box(Modifier.align(Alignment.BottomCenter).padding(20.dp)) { TakeBackBar(model) }
    }
}
