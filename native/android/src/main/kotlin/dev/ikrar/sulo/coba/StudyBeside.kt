package dev.ikrar.sulo.coba

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.StudyShow
import dev.ikrar.sulo.shared.StudyState
import dev.ikrar.sulo.shared.StudyStore
import dev.ikrar.sulo.shared.StudyTexts

private val Round = RoundedCornerShape(32.dp)

/** Narrower than this, the second sheet goes under the first. */
private val TwoSheetsFrom = 900.dp
private val SideSheet = 326.dp

/** The whole space beside the rail: the grades on one sheet, what can be done with them on another. */
@Composable
fun RowScope.StudyBeside(store: StudyStore, onBack: () -> Unit, missing: (String) -> Unit) {
    val state by store.state.collectAsState()
    var sheet by rememberSaveable { mutableStateOf(StudySheet.NONE) }
    BackHandler(onBack = onBack)
    Column(Modifier.padding(start = 18.dp).weight(1f)) {
        OnSky { TitleLine(state, store::toggle, onBack) }
        Box(Modifier.padding(top = 15.dp).weight(1f)) {
            if (state.shows == StudyShow.NONE_YET) {
                Box(Modifier.fillMaxSize().clip(Round).background(colors.page)) {
                    EmptyPart(R.drawable.grade_glass, StudyTexts.NONE_TITLE, StudyTexts.NONE_HINT, bottom = 24.dp) {
                        EmberButton(StudyTexts.OPEN_NEOSIA, Modifier.padding(top = 8.dp), height = 47.dp) { missing(StudyTexts.OPEN_NEOSIA) }
                    }
                }
            } else {
                Sheets(state, store, { sheet = it }, missing)
            }
        }
    }
    StudySheetOf(sheet, state, store, wide = true) { sheet = StudySheet.NONE }
}

@Composable
private fun TitleLine(state: StudyState, onEye: () -> Unit, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 65.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassButton(Icons.back, "Kembali", onClick = onBack)
        Column(Modifier.weight(1f)) {
            Text(StudyTexts.TITLE, Modifier.semantics { heading() }, style = Type.pageTitle, color = colors.text)
            if (state.count.isNotEmpty()) Text(state.count, style = Type.timeDone, color = colors.text)
        }
        if (state.shows == StudyShow.READY) {
            GlassButton(if (state.covered) Icons.hide else Icons.show, if (state.covered) StudyTexts.SHOW else StudyTexts.HIDE, onClick = onEye)
        }
    }
}

@Composable
private fun Sheets(state: StudyState, store: StudyStore, onSheet: (StudySheet) -> Unit, missing: (String) -> Unit) {
    val loading = state.shows == StudyShow.LOADING
    val grades: @Composable () -> Unit = { Arriving(loading, bones = { StudyBones() }) { GradeSheet(state, store) } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= TwoSheetsFrom) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.weight(1f).fillMaxHeight().clip(Round).background(colors.page).verticalScroll(rememberScrollState()).padding(28.dp)) { grades() }
                Column(Modifier.width(SideSheet).fillMaxHeight().clip(Round).background(colors.page).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 22.dp)) {
                    Arriving(loading, bones = { SideBones() }) {
                        Column {
                            SimulationPart(state, store)
                            Spacer(Modifier.height(26.dp))
                            StudyPlan(state, store, onSheet, missing)
                        }
                    }
                }
            }
        } else {
            Column(Modifier.clip(Round).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.fillMaxWidth().clip(Round).background(colors.page).padding(28.dp)) { grades() }
                if (!loading) {
                    Row(Modifier.fillMaxWidth().clip(Round).background(colors.page).padding(horizontal = 28.dp, vertical = 24.dp), horizontalArrangement = Arrangement.spacedBy(34.dp)) {
                        Column(Modifier.weight(1f)) { SimulationPart(state, store) }
                        Column(Modifier.weight(1f)) { StudyPlan(state, store, onSheet, missing) }
                    }
                }
            }
        }
    }
}

@Composable
private fun GradeSheet(state: StudyState, store: StudyStore) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(Modifier.weight(1f)) {
                Text(StudyTexts.GPA, style = Type.caption, color = colors.muted)
                GradeHero(state.average, state.spokenAverage)
            }
            if (state.left.isNotEmpty()) {
                Column(Modifier.padding(bottom = 6.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(state.left, style = Type.caption, color = colors.text)
                    if (state.leftMore.isNotEmpty()) Text(state.leftMore, style = Type.axis, color = colors.muted)
                }
            }
            Column(Modifier.width(200.dp).padding(bottom = 6.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(state.credits, style = Type.caption, color = colors.text)
                CreditBar(state.creditShare)
            }
        }
        Spacer(Modifier.height(if (state.covered) 18.dp else 6.dp))
        GradeChart(state, wide = true, store::choose, store::toggle)
        if (state.chartNote.isNotEmpty()) Text(state.chartNote, Modifier.padding(top = 10.dp), style = Type.caption, color = colors.muted)
        state.open?.let { Column(Modifier.padding(top = 24.dp)) { GradesOf(it, columns = 2) } }
        state.loose?.let { Column(Modifier.padding(top = 24.dp)) { GradesOf(it, columns = 2) } }
    }
}

/** The words above it say the same. */
@Composable
private fun CreditBar(share: Float) {
    val track = colors.track
    val fill = colors.radio
    Spacer(
        Modifier.fillMaxWidth().height(6.6.dp).drawBehind {
            val round = CornerRadius(size.height / 2)
            drawRoundRect(track, cornerRadius = round)
            if (share > 0f) drawRoundRect(fill, size = Size(maxOf(size.height, size.width * share), size.height), cornerRadius = round)
        },
    )
}

@Composable
private fun SimulationPart(state: StudyState, store: StudyStore) {
    SectionLine(StudyTexts.SIMULATION, state.simulation.credits)
    Text(StudyTexts.SIMULATION_HINT, Modifier.padding(top = 2.dp, bottom = 6.dp), style = Type.caption, color = colors.muted)
    SimulatedCourses(store, state.simulation, state.covered, wide = true)
    EstimateBox(state.simulation, Modifier.padding(top = 10.dp))
    Text(state.simulation.note, Modifier.padding(top = 10.dp), style = Type.momentHint, color = colors.muted)
}

@Composable
private fun StudyPlan(state: StudyState, store: StudyStore, onSheet: (StudySheet) -> Unit, missing: (String) -> Unit) {
    state.mkpk?.let { MkpkView(it, state.adviser, onOffers = { onSheet(StudySheet.OFFERS) }, wide = true) }
    SourceLines(state.source) { missing(StudyTexts.OPEN_NEOSIA) }
    SectionLine(StudyTexts.IMPROVABLE, state.improvableCount, Modifier.padding(top = 10.dp, bottom = 4.dp))
    ImprovableRows(state, store::toggle)
}
