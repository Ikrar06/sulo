package dev.ikrar.sulo.coba

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.SimulatedCourse
import dev.ikrar.sulo.shared.SimulationState
import dev.ikrar.sulo.shared.StudyStore
import dev.ikrar.sulo.shared.StudyTexts

/** What the IPK would become. Nothing chosen here is kept. */
@Composable
fun SimulationScreen(store: StudyStore, onBack: () -> Unit) {
    val state by store.state.collectAsState()
    val simulation = state.simulation
    UnderTallSky(
        StudyTexts.SIMULATION,
        state.covered,
        onBack,
        onEye = store::toggle,
        head = {
            Text(StudyTexts.SIMULATED, Modifier.semantics { heading() }, style = Type.courseLine, color = colors.text)
            GradeHero(simulation.average, spokenResult(simulation), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            if (simulation.change.isNotEmpty()) Text(simulation.change, Modifier.padding(top = 8.dp), style = Type.courseLine, color = colors.text)
        },
    ) {
        SectionLine(StudyTexts.THIS_SEMESTER, simulation.credits, Modifier.padding(bottom = 2.dp))
        SimulatedCourses(store, simulation, state.covered, wide = false)
        Text(simulation.note, Modifier.padding(top = 14.dp), style = Type.caption.copy(lineHeight = Type.body.lineHeight), color = colors.muted)
    }
}

fun spokenResult(simulation: SimulationState): String = "${StudyTexts.SIMULATED} ${simulation.average.ifEmpty { "disembunyikan" }}"

/** The courses with their letters, and the ways to change the list. */
@Composable
fun SimulatedCourses(store: StudyStore, simulation: SimulationState, covered: Boolean, wide: Boolean) {
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    Column {
        simulation.courses.forEachIndexed { i, course -> SimulatedRow(course, wide, last = i == simulation.courses.lastIndex) { picking = course.id } }
        SoftButton(StudyTexts.ADD, Modifier.fillMaxWidth().padding(top = 10.dp), icon = Icons.add, height = 52.dp) { adding = true }
        if (simulation.changed) PlainButton(StudyTexts.RESET, onClick = store::reset)
    }
    simulation.courses.firstOrNull { it.id == picking }?.let { course -> LetterSheet(course, store, wide) { picking = null } }
    if (adding) AddCourseSheet(simulation, covered, store, wide) { adding = false }
}

@Composable
private fun SimulatedRow(course: SimulatedCourse, wide: Boolean, last: Boolean, onPick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().ruled(!last && !wide).heightIn(min = if (wide) 52.dp else 64.dp).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            NameText(course.name, style = if (wide) Type.body else Type.row, color = colors.text, maxLines = 2)
            if (!wide) Text(course.credits, style = Type.caption, color = colors.muted)
        }
        LetterPill(course, onPick)
    }
}

@Composable
private fun LetterPill(course: SimulatedCourse, onPick: () -> Unit) {
    val spoken = StudyTexts.choose(course)
    Row(
        Modifier
            .clip(CircleShape)
            .background(colors.card)
            .clickable(role = Role.Button, onClick = onPick)
            .clearAndSetSemantics {
                contentDescription = spoken
                role = Role.Button
                onClick { onPick(); true }
            }
            .heightIn(min = 44.dp)
            .widthIn(min = 95.dp)
            .padding(start = 18.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Text(course.letter ?: StudyTexts.CHOOSE, style = if (course.letter == null) Type.timeDone else Type.button, color = if (course.letter == null) colors.muted else colors.text, maxLines = 1)
        Icon(Icons.down, contentDescription = null, tint = colors.text, modifier = Modifier.size(16.dp))
    }
}

/** The tablet's result under the courses. */
@Composable
fun EstimateBox(simulation: SimulationState, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).background(colors.card).heightIn(min = 53.dp).padding(horizontal = 16.dp, vertical = 8.dp)
            .clearAndSetSemantics { contentDescription = "${StudyTexts.ESTIMATE} ${simulation.average.ifEmpty { "disembunyikan" }}. ${simulation.change}" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(StudyTexts.ESTIMATE, style = Type.fact, color = colors.muted)
            if (simulation.change.isNotEmpty()) Text(simulation.change, style = Type.momentHint, color = colors.muted)
        }
        Box(contentAlignment = Alignment.CenterEnd) {
            Text(simulation.average.ifEmpty { " " }, style = Type.estimate, color = colors.text, maxLines = 1)
            if (simulation.average.isEmpty()) Dots(3, 8.dp, 5.dp, colors.text)
        }
    }
}
