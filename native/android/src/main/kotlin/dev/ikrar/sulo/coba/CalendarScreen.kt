package dev.ikrar.sulo.coba

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.CalendarFilter
import dev.ikrar.sulo.shared.CalendarState
import dev.ikrar.sulo.shared.CalendarStore
import dev.ikrar.sulo.shared.CalendarTexts
import dev.ikrar.sulo.shared.CalendarView
import dev.ikrar.sulo.shared.RowOpens
import dev.ikrar.sulo.shared.TaskListStore
import dev.ikrar.sulo.shared.TimedRow
import kotlinx.coroutines.delay

/** What the calendar can open. A class that no SIKOLA course has claimed asks first. */
class CalendarCalls(val store: CalendarStore, val tasks: TaskListStore, val wide: Boolean, val toTask: (String) -> Unit, val toCourse: (String) -> Unit) {
    /** Set by [CalendarSheets]. */
    var ask: (CalendarSheet) -> Unit = {}

    fun open(row: TimedRow) = when (row.opens) {
        RowOpens.TASK -> toTask(row.target)
        RowOpens.COURSE -> toCourse(row.target)
        RowOpens.LINK -> ask(CalendarSheet.Link(row.target))
        RowOpens.NOTHING -> Unit
    }
}

@Composable
fun CalendarScreen(calls: CalendarCalls, onMissing: (String) -> Unit) {
    val state = watched(calls.store)
    Box(Modifier.fillMaxSize().background(colors.page)) {
        Column(Modifier.fillMaxSize()) {
            Box {
                Sky(R.drawable.sky_short_day, R.drawable.sky_short_night, Modifier.matchParentSize())
                Column(Modifier.statusBarsPadding().padding(top = 11.dp)) {
                    CalendarTitle(state, Modifier.padding(start = 24.dp, end = 20.dp), avatar = true, { calls.ask(CalendarSheet.Academic) }, onMissing)
                    Controls(calls.store, state, Modifier.padding(start = 22.dp, top = 23.dp, end = 22.dp), wide = false)
                }
            }
            Refreshable(calls.store, state) {
                Arriving(state.loading, Modifier.fillMaxSize(), bones = { Loading(calls, state, edge = 22.dp) }) {
                    if (state.view == CalendarView.LIST) {
                        CalendarList(calls, state, edge = 22.dp, end = 110.dp)
                    } else {
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 14.dp, bottom = 110.dp)) {
                            MonthPager(calls.store, state, edge = 22.dp, large = false)
                            DayHeading(state.day.title, Modifier.padding(start = 22.dp, top = 14.dp, end = 22.dp))
                            DayRows(calls, state.day, state.emptyHint, edge = 22.dp)
                        }
                    }
                }
            }
        }
    }
}

/** The tablet's left sheet: the month or the list. Its title stands on the sky above it. */
@Composable
fun CalendarPanel(calls: CalendarCalls) {
    val state = watched(calls.store)
    Column(Modifier.fillMaxSize()) {
        Controls(calls.store, state, Modifier.padding(start = 24.dp, top = 24.dp, end = 24.dp), wide = true)
        Refreshable(calls.store, state) {
            when {
                state.view == CalendarView.MONTH -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 18.dp, bottom = 24.dp)) {
                    MonthPager(calls.store, state, edge = 24.dp, large = true)
                }
                else -> Arriving(state.loading, Modifier.fillMaxSize(), bones = { Loading(calls, state, edge = 28.dp) }) {
                    CalendarList(calls, state, edge = 28.dp, end = 20.dp)
                }
            }
        }
    }
}

/** The tablet's right sheet: the chosen day. */
@Composable
fun DayPanel(calls: CalendarCalls) {
    val state by calls.store.state.collectAsState()
    Arriving(state.loading, Modifier.fillMaxSize(), bones = { DayBones(Modifier.padding(top = 28.dp), edge = 28.dp, days = 1, spoken = false) }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 28.dp, bottom = 24.dp)) {
            DayHeading(state.day.title, Modifier.padding(horizontal = 28.dp))
            DayRows(calls, state.day, state.emptyHint, edge = 28.dp)
        }
    }
}

/** The state, looked at again as the minutes pass: a class begins, a day ends. */
@Composable
private fun watched(store: CalendarStore): CalendarState {
    val state by store.state.collectAsState()
    LaunchedEffect(store) {
        while (true) {
            store.look()
            delay(MINUTE - System.currentTimeMillis() % MINUTE)
        }
    }
    return state
}

private const val MINUTE = 60_000L

@Composable
fun CalendarTitle(state: CalendarState, modifier: Modifier, avatar: Boolean, onAcademic: () -> Unit, onMissing: (String) -> Unit) {
    Box(modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(state.title, Modifier.semantics { heading() }, style = Type.large, color = colors.text, maxLines = 1)
            Arriving(state.loading, bones = { CountSkeleton(190.dp) }) {
                // Kept as tall as a line, so nothing below moves when there is nothing to say.
                Text(state.line, Modifier.heightIn(min = 20.dp), style = Type.count, color = colors.text)
            }
        }
        Row(Modifier.align(Alignment.TopEnd), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassButton(Icons.calendarAdd, CalendarTexts.ACADEMIC, onClick = onAcademic)
            if (avatar) Avatar("I") { onMissing("Halaman Kamu") }
        }
    }
}

@Composable
private fun Controls(store: CalendarStore, state: CalendarState, modifier: Modifier, wide: Boolean) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        // On an upright tablet the tabs give way, never the buttons.
        Box(Modifier.weight(1f)) {
            SlidingTabs(
                CalendarView.entries.map(CalendarTexts::label), state.view.ordinal, { store.select(CalendarView.entries[it]) },
                (if (wide) Modifier.widthIn(max = 212.dp) else Modifier).fillMaxWidth(),
            )
        }
        Box(
            Modifier.clip(CircleShape).background(colors.card).clickable(role = Role.Button, onClick = store::goToday).semantics { contentDescription = CalendarTexts.TODAY_SPOKEN }.heightIn(min = 44.dp).padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) { Text(CalendarTexts.TODAY, Modifier.clearAndSetSemantics {}, style = Type.time, color = colors.text, maxLines = 1) }
        Turn(Icons.back, CalendarTexts.PREVIOUS, store::previous)
        Turn(Icons.next, CalendarTexts.NEXT, store::next)
    }
}

@Composable
private fun Turn(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(colors.card).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = label, tint = colors.text, modifier = Modifier.size(18.dp)) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Refreshable(store: CalendarStore, state: CalendarState, content: @Composable () -> Unit) {
    val pull = rememberPullToRefreshState()
    PullToRefreshBox(
        state.refreshing,
        // Nothing to pull while the first read is still running.
        { if (!state.loading) store.refresh() },
        Modifier.fillMaxSize(),
        state = pull,
        indicator = {
            PullToRefreshDefaults.Indicator(pull, state.refreshing, Modifier.align(Alignment.TopCenter), containerColor = colors.bar, color = colors.text)
        },
    ) { content() }
}

/** The month is known without asking anyone, so only what stands on the days is waited for. */
@Composable
private fun Loading(calls: CalendarCalls, state: CalendarState, edge: Dp) {
    if (state.view == CalendarView.MONTH) {
        Column(Modifier.padding(top = 14.dp)) {
            MonthPager(calls.store, state, edge, large = false)
            DayBones(Modifier.padding(top = 14.dp), edge, days = 1, spoken = true)
        }
    } else {
        Column {
            Filters(calls.store, state, edge)
            DayBones(Modifier.padding(top = 14.dp), edge, days = 3, spoken = true)
        }
    }
}

@Composable
private fun Filters(store: CalendarStore, state: CalendarState, edge: Dp) {
    // 14 above the pills, of which their own touch area is 6.
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).horizontalScroll(rememberScrollState()).padding(horizontal = edge),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        CalendarFilter.entries.forEach { FilterPill(CalendarTexts.label(it), it == state.filter) { store.select(it) } }
    }
}

@Composable
private fun CalendarList(calls: CalendarCalls, state: CalendarState, edge: Dp, end: Dp) {
    val list = rememberLazyListState()
    // Another month or another filter is another list.
    LaunchedEffect(state.month, state.filter) { list.scrollToItem(0) }
    Column(Modifier.fillMaxSize()) {
        Filters(calls.store, state, edge)
        if (state.sections.isEmpty()) {
            EmptyPart(R.drawable.calendar_glass, CalendarTexts.listEmpty(state.filter), CalendarTexts.LIST_EMPTY_HINT, bottom = end)
        } else {
            LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = end)) {
                items(state.sections, key = { it.key }, contentType = { "day" }) { day ->
                    Column(Modifier.animateItem()) {
                        SectionLine(day.title, day.date, Modifier.padding(start = edge, top = 14.dp, end = edge))
                        DayRows(calls, day, emptyHint = "", edge)
                    }
                }
            }
        }
    }
}

@Composable
fun CalendarSheets(calls: CalendarCalls) {
    var open by rememberSaveable(stateSaver = CalendarSheet.Saver) { mutableStateOf<CalendarSheet?>(null) }
    calls.ask = { open = it }
    val close = { open = null }
    when (val sheet = open) {
        null -> Unit
        CalendarSheet.Academic -> AcademicSheet(calls.store, calls.wide, close)
        is CalendarSheet.Add -> calls.tasks.addQuestion(sheet.taskId)?.let { AddSheet(it, calls.wide, close) }
        is CalendarSheet.Link -> LinkSheet(calls.store, sheet.classId, calls.wide, close)
    }
}
