package dev.ikrar.sulo.coba

import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.ListShows
import dev.ikrar.sulo.shared.TaskFilter
import dev.ikrar.sulo.shared.TaskGroup
import dev.ikrar.sulo.shared.TaskListState
import dev.ikrar.sulo.shared.TaskListStore
import dev.ikrar.sulo.shared.Texts

/** Where the page stands: alone on a phone, or as the left panel of a tablet. */
private class Place(
    val edge: Dp,
    val firstTop: Dp,
    val listEnd: Dp,
    val addEnd: Dp,
    val addBottom: Dp,
    /** Kept free under the words of an empty list, so they sit where Figma has them. */
    val emptyEnd: Dp,
    val searchEnd: Dp,
    val large: Boolean = false,
)

private val OnPhone = Place(edge = 22.dp, firstTop = 9.dp, listEnd = 170.dp, addEnd = 20.dp, addBottom = 80.dp, emptyEnd = 132.dp, searchEnd = 160.dp)
private val InPanel = Place(edge = 24.dp, firstTop = 9.dp, listEnd = 98.dp, addEnd = 20.dp, addBottom = 20.dp, emptyEnd = 98.dp, searchEnd = 98.dp)
private val AloneOnTablet = Place(edge = 24.dp, firstTop = 9.dp, listEnd = 98.dp, addEnd = 24.dp, addBottom = 20.dp, emptyEnd = 78.dp, searchEnd = 78.dp, large = true)

@Composable
fun TaskListScreen(store: TaskListStore, onOpen: (String) -> Unit, onMissing: (String) -> Unit) {
    val state by store.state.collectAsState()
    Box(Modifier.fillMaxSize().background(colors.page)) {
        val sheet = nightOverWhite()
        if (state.searching && !sheet) SearchSky()
        Column(Modifier.fillMaxSize()) {
            when {
                !state.searching -> SkyHead(
                    gap = 17.dp,
                    title = { ListTitle(state, Modifier.padding(start = 24.dp, end = 20.dp), store::openSearch, onMissing, avatar = true) },
                ) { Filters(state.filter, store::select, OnPhone.edge, Modifier) }
                sheet -> SkyHead(gap = 0.dp, title = { SearchBar(store, Modifier.padding(start = OnPhone.edge, top = 4.dp, end = 26.dp)) }) {}
                else -> OnSky { SearchBar(store, Modifier.statusBarsPadding().padding(start = OnPhone.edge, top = 15.dp, end = 26.dp, bottom = 12.dp)) }
            }
            Tasks(store, state, OnPhone, chosen = null, onOpen)
        }
        Box(Modifier.fillMaxSize().imePadding().navigationBarsPadding()) { Floating(store, state, OnPhone) }
    }
}

/** The tablet's left panel; its title stands on the sky above it. */
@Composable
fun TaskListPanel(store: TaskListStore, chosen: String?, alone: Boolean, onOpen: (String) -> Unit) {
    val state by store.state.collectAsState()
    val place = if (alone) AloneOnTablet else InPanel
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (!state.searching) Filters(state.filter, store::select, place.edge, Modifier.padding(top = 14.dp))
            Tasks(store, state, place, chosen, onOpen)
        }
        Floating(store, state, place)
    }
}

/** The list's sky at its usual height: the search bar is lower than the title it replaces, and a cut sky shows an edge. */
@Composable
private fun SearchSky() {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Sky(SkyShape.HEAD, Modifier.fillMaxWidth().height(top + 141.dp))
}

@Composable
fun ListTitle(state: TaskListState, modifier: Modifier, onSearch: () -> Unit, onMissing: (String) -> Unit, avatar: Boolean) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Tugas", Modifier.semantics { heading() }, style = Type.large, color = colors.text)
            Arriving(state.shows == ListShows.LOADING, bones = { CountSkeleton() }) { Text(Texts.count(state), style = Type.count, color = colors.text) }
        }
        GlassButton(Icons.search, Texts.SEARCH, onClick = onSearch)
        if (avatar) YouAvatar()
    }
}

@Composable
private fun Tasks(store: TaskListStore, state: TaskListState, place: Place, chosen: String?, onOpen: (String) -> Unit) {
    Arriving(state.shows == ListShows.LOADING, Modifier.fillMaxSize(), bones = { ListSkeleton(place.edge) }) {
        ReadTasks(store, state, place, chosen, onOpen)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReadTasks(store: TaskListStore, state: TaskListState, place: Place, chosen: String?, onOpen: (String) -> Unit) {
    val pull = rememberPullToRefreshState()
    PullToRefreshBox(
        state.refreshing,
        store::refresh,
        Modifier.fillMaxSize().imePadding(),
        state = pull,
        indicator = {
            PullToRefreshDefaults.Indicator(
                pull,
                state.refreshing,
                Modifier.align(Alignment.TopCenter),
                containerColor = colors.bar,
                color = colors.text,
            )
        },
    ) {
        if (state.shows == ListShows.LIST) {
            Rows(store, state, place, chosen, onOpen)
        } else {
            val end = if (state.shows == ListShows.NO_MATCH) place.searchEnd else place.emptyEnd
            EmptyList(state, place.large, end, if (place === OnPhone) Modifier.navigationBarsPadding() else Modifier)
        }
    }
}

/** Another choice is read from its top; without this the list stays with the row that was first. Coming back to the page keeps its place. */
@Composable
private fun rememberFromTop(choice: List<String>): LazyListState {
    val list = rememberLazyListState()
    var shown by rememberSaveable { mutableStateOf(choice) }
    SideEffect {
        if (shown != choice) {
            shown = choice
            list.requestScrollToItem(0)
        }
    }
    return list
}

@Composable
private fun Rows(store: TaskListStore, state: TaskListState, place: Place, chosen: String?, onOpen: (String) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), rememberFromTop(listOf(state.filter.name, state.searching.toString(), state.query)), contentPadding = PaddingValues(bottom = place.listEnd)) {
        state.sections.forEachIndexed { i, section ->
            item(key = section.group, contentType = "title") {
                Row(
                    Modifier.animateItem().fillMaxWidth().padding(start = place.edge, top = if (i == 0) place.firstTop else 14.dp, end = place.edge),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        Texts.title(section.group),
                        Modifier.weight(1f).semantics { heading() },
                        style = Type.section,
                        color = if (section.group == TaskGroup.OVERDUE) colors.late else colors.text,
                    )
                    // Large letters leave the heading the whole line; Hari ini still says it.
                    if (i == 0 && !largeText() && state.updated.isNotEmpty()) Text(state.updated, style = Type.caption, color = colors.muted)
                }
            }
            items(section.rows, key = { it.id }, contentType = { "row" }) { row ->
                TaskRowItem(row, place.edge, row.id == chosen, { store.toggleDone(row.id) }, { onOpen(row.id) }, Modifier.animateItem())
            }
        }
    }
}

@Composable
private fun BoxScope.Floating(store: TaskListStore, state: TaskListState, place: Place) {
    var adding by rememberSaveable { mutableStateOf(false) }
    // Above the keyboard there is no tab bar to stay clear of.
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val bottom = if (typing) minOf(place.addBottom, 12.dp) else place.addBottom
    // One row: the message fills the space beside the button, so neither has to move for the other.
    Row(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = place.edge, end = place.addEnd, bottom = bottom),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f).padding(end = if (state.searching) 0.dp else 12.dp)) { NoticeBar(state.notice, state.canUndo, store::undo) }
        if (!state.searching) AddButton { adding = true }
    }
    if (adding) OwnTaskSheet(store, id = null, wide = place !== OnPhone, onClose = { adding = false })
}

@Composable
private fun Filters(filter: TaskFilter, onFilter: (TaskFilter) -> Unit, edge: Dp, modifier: Modifier) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = edge),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        TaskFilter.entries.forEach { FilterPill(Texts.label(it), it == filter) { onFilter(it) } }
    }
}

@Composable
fun FilterPill(label: String, chosen: Boolean, onClick: () -> Unit) {
    // The pill is 36 high; the touch area around it is 48.
    Box(
        Modifier.selectable(chosen, interactionSource = null, indication = null, role = Role.Tab, onClick = onClick).heightIn(min = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.clip(CircleShape).background(if (chosen) colors.chosen else colors.card).heightIn(min = 36.dp).padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, style = Type.pill, color = if (chosen) colors.onChosen else colors.text)
        }
    }
}

@Composable
fun NoticeBar(notice: String, canUndo: Boolean, onUndo: () -> Unit) {
    // The last words stay while the bar leaves, so it never empties on the way out.
    var words by remember { mutableStateOf(notice) }
    var undoable by remember { mutableStateOf(canUndo) }
    LaunchedEffect(notice, canUndo) {
        if (notice.isNotEmpty()) {
            words = notice
            undoable = canUndo
        }
    }
    val shape = RoundedCornerShape(20.dp)
    AnimatedVisibility(
        notice.isNotEmpty(),
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.toast)
                .border(1.dp, if (colors.dark) colors.barLine else colors.toast, shape)
                .padding(start = 18.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                words,
                Modifier.weight(1f).padding(vertical = 15.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = Type.toast,
                color = Fixed.toastText,
            )
            if (undoable) {
                Box(
                    Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onUndo).heightIn(min = 48.dp).padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(Texts.UNDO, style = Type.toastAction, color = Fixed.toastAction) }
            }
        }
    }
}
