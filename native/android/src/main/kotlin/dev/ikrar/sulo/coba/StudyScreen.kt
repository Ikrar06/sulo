package dev.ikrar.sulo.coba

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.StudyShow
import dev.ikrar.sulo.shared.StudyState
import dev.ikrar.sulo.shared.StudyStore
import dev.ikrar.sulo.shared.StudyTexts

private val SheetRound = 34.dp

/** "Studi dan nilai" on a phone: the IPK on the sky, everything behind it on the sheet. */
@Composable
fun StudyScreen(store: StudyStore, onSimulate: () -> Unit, onBack: () -> Unit, onMissing: (String) -> Unit) {
    val state by store.state.collectAsState()
    var sheet by rememberSaveable { mutableStateOf(StudySheet.NONE) }
    if (state.shows == StudyShow.NONE_YET) {
        NoGrades(onBack) { onMissing(StudyTexts.OPEN_NEOSIA) }
        return
    }
    val loading = state.shows == StudyShow.LOADING
    UnderTallSky(
        StudyTexts.TITLE,
        state.covered,
        onBack,
        onEye = store::toggle,
        head = {
            Text(StudyTexts.GPA, Modifier.semantics { heading() }, style = Type.courseLine, color = colors.text)
            GradeHero(state.average, state.spokenAverage)
            Arriving(loading, Modifier.padding(top = 8.dp), bones = { Column { CountSkeleton(168.dp); Spacer(Modifier.height(3.dp)); CountSkeleton(204.dp) } }) {
                Column {
                    Text(state.credits, style = Type.courseLine, color = colors.text)
                    if (state.left.isNotEmpty()) Text(state.left, style = Type.courseLine, color = colors.text)
                }
            }
        },
    ) {
        Arriving(loading, bones = { StudyBones() }) { StudyBody(state, store, onSimulate, { sheet = it }, onMissing) }
    }
    StudySheetOf(sheet, state, store, wide = false) { sheet = StudySheet.NONE }
}

@Composable
private fun StudyBody(state: StudyState, store: StudyStore, onSimulate: () -> Unit, onSheet: (StudySheet) -> Unit, onMissing: (String) -> Unit) {
    Column {
        SectionLine(StudyTexts.CHART, state.dated, Modifier.padding(bottom = if (state.covered) 14.dp else 0.dp))
        GradeChart(state, wide = false, store::choose, store::toggle)
        if (state.chartNote.isNotEmpty()) Text(state.chartNote, Modifier.padding(top = 10.dp), style = Type.caption, color = colors.muted)
        state.open?.let { Part { GradesOf(it) } }
        state.loose?.let { Part { GradesOf(it) } }
        state.mkpk?.let { Part { MkpkView(it, state.adviser, onOffers = { onSheet(StudySheet.OFFERS) }) } }
        SourceLines(state.source) { onMissing(StudyTexts.OPEN_NEOSIA) }
        Part {
            Text(StudyTexts.TOOLS, Modifier.padding(bottom = 4.dp).semantics { heading() }, style = Type.section, color = colors.text)
            ToolRow(R.drawable.simulation_glass, StudyTexts.SIMULATION, StudyTexts.SIMULATION_HINT, onSimulate)
            ToolRow(R.drawable.improve_glass, StudyTexts.IMPROVABLE, StudyTexts.IMPROVABLE_HINT) { onSheet(StudySheet.IMPROVABLE) }
        }
    }
}

@Composable
private fun Part(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.padding(top = 24.dp), content = content)

@Composable
private fun NoGrades(onBack: () -> Unit, onOpen: () -> Unit) {
    Column(Modifier.fillMaxSize().background(colors.page)) {
        SkyHead(
            gap = 14.dp,
            title = {
                Column(Modifier.fillMaxWidth().padding(start = 24.dp, top = 7.dp, end = 24.dp)) {
                    GlassButton(Icons.back, "Kembali", onClick = onBack)
                    Text(StudyTexts.TITLE, Modifier.padding(top = 14.dp).semantics { heading() }, style = Type.large, color = colors.text)
                }
            },
        ) {}
        EmptyPart(R.drawable.grade_glass, StudyTexts.NONE_TITLE, StudyTexts.NONE_HINT, bottom = 60.dp) {
            EmberButton(StudyTexts.OPEN_NEOSIA, Modifier.padding(top = 8.dp), height = 47.dp, onClick = onOpen)
        }
    }
}

/** Words on a tall sky, back and the eye over it, and one sheet that slides over all of it. */
@Composable
fun UnderTallSky(title: String, hidden: Boolean, onBack: () -> Unit, onEye: () -> Unit, head: @Composable ColumnScope.() -> Unit, sheet: @Composable ColumnScope.() -> Unit) =
    UnderTallSky(244.dp, 22.dp, { covered -> PageBar(title, if (hidden) StudyTexts.SHOW else StudyTexts.HIDE, covered, onBack, if (hidden) Icons.hide else Icons.show, onEye) }, head, sheet)

/** [least]: the sky's height below the status bar, however little stands on it. [edge]: of the sheet's words. */
@Composable
fun UnderTallSky(
    least: Dp, edge: Dp, bar: @Composable (covered: Boolean) -> Unit,
    head: @Composable ColumnScope.() -> Unit, sheet: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    var skyHeight by remember { mutableIntStateOf(0) }
    val edgeOfBar = with(LocalDensity.current) { (SheetRound + PageBarHeight).roundToPx() } + WindowInsets.statusBars.getTop(LocalDensity.current)
    val covered by remember(edgeOfBar) { derivedStateOf { skyHeight > 0 && scroll.value > skyHeight - edgeOfBar } }
    Box(Modifier.fillMaxSize().background(colors.page)) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Box(Modifier.fillMaxWidth().onSizeChanged { skyHeight = it.height }) {
                Sky(SkyShape.TALL, Modifier.matchParentSize())
                Column(Modifier.statusBarsPadding().heightIn(min = least).padding(start = 24.dp, top = 68.dp, end = 24.dp, bottom = 16.dp + SheetRound)) {
                    OnSky { Column(content = head) }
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
                    .padding(start = edge, top = 20.dp, end = edge, bottom = 12.dp),
                content = sheet,
            )
        }
        bar(covered)
    }
}
