package dev.ikrar.sulo.coba

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.CourseListState
import dev.ikrar.sulo.shared.CourseRow
import dev.ikrar.sulo.shared.CourseStore
import dev.ikrar.sulo.shared.CourseTexts
import dev.ikrar.sulo.shared.CoursesShow

/** How far the scan buttons hang under the sky. */
private val BelowSky = 11.dp

@Composable
fun CourseListScreen(store: CourseStore, onOpen: (String) -> Unit, onOthers: () -> Unit, onStudy: () -> Unit, onMissing: (String) -> Unit) {
    val state by store.state.collectAsState()
    Box(Modifier.fillMaxSize().background(colors.page)) {
        Column(Modifier.fillMaxSize()) {
            SkyHead(
                gap = if (state.scanOn) 23.dp else 20.dp,
                title = { CourseListTitle(state, Modifier.padding(start = 24.dp, end = 20.dp), avatar = true, onMissing) },
                hang = if (state.scanOn) BelowSky else 0.dp,
            ) { if (state.scanOn) ScanButtons(Modifier.padding(horizontal = 22.dp)) }
            Courses(store, state, edge = 22.dp, end = 110.dp, chosen = null, othersChosen = false, onOpen, onOthers, onStudy)
        }
        Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 22.dp, end = 22.dp, bottom = 80.dp)) {
            NoticeBar(state.notice, canUndo = false, onUndo = {})
        }
    }
}

/** The tablet's left panel; its title stands on the sky above it. */
@Composable
fun CourseListPanel(store: CourseStore, chosen: String?, othersChosen: Boolean, onOpen: (String) -> Unit, onOthers: () -> Unit, onStudy: () -> Unit, onMissing: (String) -> Unit) {
    val state by store.state.collectAsState()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (state.scanOn) ScanButtons(Modifier.padding(start = 24.dp, top = 22.dp, end = 24.dp))
            Courses(store, state, edge = 24.dp, end = 20.dp, chosen, othersChosen, onOpen, onOthers, onStudy)
        }
        Box(Modifier.align(Alignment.BottomCenter).padding(20.dp)) { NoticeBar(state.notice, canUndo = false, onUndo = {}) }
    }
}

@Composable
fun CourseListTitle(state: CourseListState, modifier: Modifier, avatar: Boolean, onMissing: (String) -> Unit) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(CourseTexts.TITLE, Modifier.semantics { heading() }, style = Type.large, color = colors.text)
            Arriving(state.shows == CoursesShow.LOADING, bones = { CountSkeleton(155.dp) }) { Text(state.count, style = Type.count, color = colors.text) }
        }
        if (avatar) YouAvatar()
    }
}

/** [courseId]: the course whose page they stand on; empty in the list, where the class going on is meant. */
@Composable
fun ScanButtons(modifier: Modifier = Modifier, courseId: String = "") {
    val calls = LocalScan.current
    val scan = @Composable { wide: Modifier -> ScanButton(CourseTexts.SCAN, Icons.scan, wide) { calls.scan(courseId) } }
    val code = @Composable { wide: Modifier -> ScanButton(CourseTexts.CODE, Icons.code, wide) { calls.code(courseId) } }
    if (largeText()) {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            scan(Modifier.fillMaxWidth())
            code(Modifier.fillMaxWidth())
        }
        return
    }
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        scan(Modifier.weight(1f))
        code(Modifier.weight(1f))
    }
}

@Composable
private fun ScanButton(label: String, icon: ImageVector, modifier: Modifier, onPress: () -> Unit) {
    Row(
        modifier
            .clip(RoundedCornerShape(26.dp))
            .background(colors.card)
            .clickable(role = Role.Button, onClick = onPress)
            .heightIn(min = 55.dp)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = colors.text, modifier = Modifier.size(20.dp))
        PressLabel(label, Type.small, colors.text)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Courses(
    store: CourseStore,
    state: CourseListState,
    edge: Dp,
    end: Dp,
    chosen: String?,
    othersChosen: Boolean,
    onOpen: (String) -> Unit,
    onOthers: () -> Unit,
    onStudy: () -> Unit,
) {
    val pull = rememberPullToRefreshState()
    PullToRefreshBox(
        state.refreshing,
        // Nothing to pull while the first read is still running.
        { if (state.shows != CoursesShow.LOADING) store.refresh() },
        Modifier.fillMaxSize(),
        state = pull,
        indicator = {
            PullToRefreshDefaults.Indicator(pull, state.refreshing, Modifier.align(Alignment.TopCenter), containerColor = colors.bar, color = colors.text)
        },
    ) {
        if (state.shows == CoursesShow.NONE_YET) {
            EmptyPart(R.drawable.material_glass, CourseTexts.NONE_TITLE, CourseTexts.noneHint(state.canChoose), bottom = end) {
                if (state.canChoose) ChooseButton(onOthers)
            }
            return@PullToRefreshBox
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = end)) {
            item(key = "semester", contentType = "title") {
                SectionLine(CourseTexts.SEMESTER, CourseTexts.PERCENT_NOTE, Modifier.padding(start = edge, top = 14.dp, end = edge))
            }
            if (state.shows == CoursesShow.LOADING) {
                item(key = "bones") { CourseRowsSkeleton(edge, Modifier.animateItem()) }
            } else {
                items(state.rows, key = { it.id }, contentType = { "course" }) { row ->
                    CourseRowItem(row, edge, row.id == chosen, Modifier.animateItem()) { onOpen(row.id) }
                }
                if (state.othersLabel.isNotEmpty()) {
                    item(key = "others") { OthersRow(state.othersLabel, edge, othersChosen, onOthers) }
                }
            }
            item(key = "study") { StudyRow(edge, onStudy) }
        }
    }
}

/** The grey ground of the row whose page stands beside the list. */
@Composable
fun Modifier.rowGround(edge: Dp, chosen: Boolean, onClick: () -> Unit): Modifier {
    val inset = if (chosen) 12.dp else 0.dp
    return fillMaxWidth()
        .padding(horizontal = inset)
        .clip(RoundedCornerShape(if (chosen) 16.dp else 0.dp))
        .background(if (chosen) colors.card else Color.Transparent)
        .clickable(role = Role.Button, onClick = onClick)
        .semantics { selected = chosen }
        .padding(horizontal = edge - inset)
}

@Composable
private fun CourseRowItem(row: CourseRow, edge: Dp, chosen: Boolean, modifier: Modifier, onOpen: () -> Unit) {
    Row(
        modifier.rowGround(edge, chosen, onOpen).heightIn(min = 65.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CourseTile(row.initials, row.color)
        Column(Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            NameText(row.name, style = Type.row, color = colors.text, maxLines = 2)
            if (row.line.isNotEmpty()) NameText(row.line, style = Type.caption, color = colors.muted, maxLines = 1)
        }
        if (row.fresh) FreshMark(CourseTexts.FRESH)
        row.percent?.let { PercentRing(row.id, it) }
    }
}

@Composable
private fun OthersRow(label: String, edge: Dp, chosen: Boolean, onOpen: () -> Unit) {
    Row(Modifier.rowGround(edge, chosen, onOpen).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = Type.row, color = colors.muted)
        Icon(Icons.next, contentDescription = null, tint = colors.text, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun StudyRow(edge: Dp, onOpen: () -> Unit) {
    Row(
        Modifier.rowGround(edge, chosen = false, onOpen).heightIn(min = 65.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(R.drawable.grade_glass), contentDescription = null, modifier = Modifier.size(46.dp))
        TwoLines(CourseTexts.STUDY, CourseTexts.STUDY_HINT, Modifier.weight(1f))
        Icon(Icons.next, contentDescription = null, tint = colors.text, modifier = Modifier.size(18.dp))
    }
}
