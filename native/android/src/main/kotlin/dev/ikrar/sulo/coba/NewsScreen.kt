package dev.ikrar.sulo.coba

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.NewsOpens
import dev.ikrar.sulo.shared.NewsRow
import dev.ikrar.sulo.shared.NewsShow
import dev.ikrar.sulo.shared.NewsState
import dev.ikrar.sulo.shared.NewsStore
import dev.ikrar.sulo.shared.NewsTexts
import dev.ikrar.sulo.shared.Texts

private enum class NewsSheet { NONE, FILTER, NOTICES }

/** What a tap on a phone's row does; also for the rows of Hari ini. Gives back the way to open one, and holds its sheet. */
@Composable
fun rememberNewsOpener(model: TrialModel, wide: Boolean, missing: (String) -> Unit): (NewsRow) -> Unit {
    val toPage = rememberPageOpener(missing)
    var reading by rememberSaveable { mutableStateOf("") }
    if (reading.isNotEmpty()) model.news.article(reading)?.let { NewsArticleSheet(it, toPage) { reading = "" } }
    return { row ->
        model.news.open(row.id)
        when (row.opens) {
            NewsOpens.TASK -> model.open(row.target)
            NewsOpens.COURSE -> model.openCourse(row.target, row.tab)
            NewsOpens.ARTICLE -> reading = row.id
            NewsOpens.LINK -> toPage(row.target)
            NewsOpens.CALENDAR -> model.leadToDay(row.target, wide)
            NewsOpens.STUDY -> if (wide) model.showStudy() else model.openStudy()
            NewsOpens.NOTHING -> Unit
        }
    }
}

@Composable
private fun rememberPageOpener(missing: (String) -> Unit): (String) -> Unit {
    val context = LocalContext.current
    return { if (!context.openPage(it)) missing(Texts.OPEN_SIKOLA) }
}

@Composable
fun NewsScreen(model: TrialModel, missing: (String) -> Unit) {
    val store = model.news
    val state by store.state.collectAsState()
    val open = rememberNewsOpener(model, wide = false, missing)
    var sheet by rememberSaveable { mutableStateOf(NewsSheet.NONE) }
    Column(Modifier.fillMaxSize().background(colors.page)) {
        SkyHead(
            gap = 19.dp,
            title = {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NewsTitle(state, Modifier.weight(1f))
                    GlassButton(Icons.close, NewsTexts.CLOSE, onClick = model::back)
                }
            },
        ) { if (state.shows != NewsShow.NONE_YET) NewsControls(state, Modifier.padding(horizontal = 22.dp), { sheet = NewsSheet.FILTER }, { sheet = NewsSheet.NOTICES }) }
        Box(Modifier.weight(1f)) {
            NewsList(store, state, edge = 22.dp, chosen = null, Modifier.navigationBarsPadding(), open)
            Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 22.dp, vertical = 14.dp)) { NoticeBar(state.notice, state.canUndo, store::undo) }
        }
    }
    NewsSheetOf(sheet, state, store, wide = false) { sheet = NewsSheet.NONE }
}

@Composable
private fun NewsSheetOf(sheet: NewsSheet, state: NewsState, store: NewsStore, wide: Boolean, onClose: () -> Unit) = when (sheet) {
    NewsSheet.NONE -> Unit
    NewsSheet.FILTER -> NewsFilterSheet(state, wide, store::filter, onClose)
    NewsSheet.NOTICES -> NewsNoticesSheet(state, store, wide, onClose)
}

@Composable
fun NewsTitle(state: NewsState, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(NewsTexts.TITLE, Modifier.semantics { heading() }, style = Type.large, color = colors.text)
        Arriving(state.shows == NewsShow.LOADING, bones = { CountSkeleton(113.dp) }) { Text(state.count, style = Type.count, color = colors.text) }
    }
}

/** The tablet's left panel; its title stands on the sky above it. */
@Composable
fun NewsPanel(store: NewsStore, chosen: String?, onOpen: (NewsRow) -> Unit) {
    val state by store.state.collectAsState()
    var sheet by rememberSaveable { mutableStateOf(NewsSheet.NONE) }
    Column(Modifier.fillMaxSize()) {
        if (state.shows != NewsShow.NONE_YET) {
            NewsControls(state, Modifier.padding(start = 24.dp, top = 16.dp, end = 24.dp), { sheet = NewsSheet.FILTER }, { sheet = NewsSheet.NOTICES })
        }
        Box(Modifier.weight(1f)) {
            NewsList(store, state, edge = 24.dp, chosen, Modifier, onOpen)
            Box(Modifier.align(Alignment.BottomCenter).padding(20.dp)) { NoticeBar(state.notice, state.canUndo, store::undo) }
        }
    }
    NewsSheetOf(sheet, state, store, wide = true) { sheet = NewsSheet.NONE }
}

/** What stands on the tablet's right sheet for the chosen row. */
@Composable
fun NewsBeside(model: TrialModel, row: NewsRow, missing: (String) -> Unit) {
    val toPage = rememberPageOpener(missing)
    when (row.opens) {
        NewsOpens.TASK -> TaskDetailPanel(model.store, model.submit, row.target, onRemoved = { model.chosenNews = null }, missing)
        NewsOpens.COURSE -> CoursePanel(model.courses, model.store, row.target, row.tab, onTask = { model.showTask(it) }, missing)
        NewsOpens.ARTICLE -> model.news.article(row.id)?.let { NewsArticlePanel(it, toPage) }
        NewsOpens.LINK, NewsOpens.CALENDAR, NewsOpens.STUDY, NewsOpens.NOTHING -> Unit
    }
}

/** A tap on a tablet's row: beside the list, or away to where it leads. */
@Composable
fun rememberNewsChooser(model: TrialModel, missing: (String) -> Unit): (NewsRow) -> Unit {
    val lead = rememberNewsOpener(model, wide = true, missing)
    BackHandler(onBack = model::closeNews)
    return { row ->
        if (row.opens.beside) {
            model.news.open(row.id)
            model.chosenNews = row.id
        } else {
            lead(row)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewsList(store: NewsStore, state: NewsState, edge: Dp, chosen: String?, modifier: Modifier, onOpen: (NewsRow) -> Unit) {
    Arriving(state.shows == NewsShow.LOADING, Modifier.fillMaxSize(), bones = { NewsBones(edge) }) {
        val pull = rememberPullToRefreshState()
        PullToRefreshBox(
            state.refreshing,
            store::refresh,
            Modifier.fillMaxSize(),
            state = pull,
            indicator = { PullToRefreshDefaults.Indicator(pull, state.refreshing, Modifier.align(Alignment.TopCenter), containerColor = colors.bar, color = colors.text) },
        ) {
            when (state.shows) {
                NewsShow.LOADING -> Unit
                NewsShow.NONE_YET -> EmptyPart(R.drawable.notice_glass, NewsTexts.NONE_TITLE, NewsTexts.NONE_HINT, bottom = 110.dp)
                NewsShow.NO_MATCH -> LazyColumn(Modifier.fillMaxSize()) {
                    item { Box(Modifier.fillParentMaxSize().padding(bottom = 110.dp), contentAlignment = Alignment.Center) { NewsNoMatch(state.noMatch) { store.filter(null, null) } } }
                }
                NewsShow.LIST -> LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    state.sections.forEachIndexed { i, section ->
                        item(key = section.title, contentType = "title") {
                            NewsHeading(section.title, edge, first = i == 0, store::markAll.takeIf { i == 0 && state.unread }, Modifier.animateItem())
                        }
                        items(section.rows, key = { it.id }, contentType = { "row" }) { row ->
                            SwipeToRead(row.unread, { store.markRead(row.id) }, Modifier.animateItem()) { moved -> NewsLine(row, edge, row.id == chosen, moved) { onOpen(row) } }
                        }
                    }
                }
            }
        }
    }
}
