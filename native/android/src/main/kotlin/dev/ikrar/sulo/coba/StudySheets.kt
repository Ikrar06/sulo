package dev.ikrar.sulo.coba

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.CourseGrade
import dev.ikrar.sulo.shared.Limits
import dev.ikrar.sulo.shared.SimulatedCourse
import dev.ikrar.sulo.shared.SimulationState
import dev.ikrar.sulo.shared.StudyState
import dev.ikrar.sulo.shared.StudyStore
import dev.ikrar.sulo.shared.StudyTexts

enum class StudySheet { NONE, IMPROVABLE, OFFERS }

@Composable
fun StudySheetOf(sheet: StudySheet, state: StudyState, store: StudyStore, wide: Boolean, onClose: () -> Unit) {
    when (sheet) {
        StudySheet.NONE -> Unit
        StudySheet.IMPROVABLE -> SuloSheet(StudyTexts.IMPROVABLE, wide, onClose) { leave ->
            ImprovableRows(state, store::toggle)
            PlainButton(StudyTexts.CLOSE, Modifier.padding(top = 6.dp)) { leave {} }
        }
        StudySheet.OFFERS -> SuloSheet(StudyTexts.OFFERED, wide, onClose) { leave ->
            state.mkpk?.offers.orEmpty().let { offers -> offers.forEachIndexed { i, it -> PlainRow(it.label, it.value, last = i == offers.lastIndex) } }
            PlainButton(StudyTexts.CLOSE, Modifier.padding(top = 6.dp)) { leave {} }
        }
    }
}

/** Covered like the letters themselves: being on this list says enough. */
@Composable
fun ImprovableRows(state: StudyState, onShow: () -> Unit) {
    when {
        state.covered -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(StudyTexts.COVERED_HINT, style = Type.body, color = colors.body)
            ShowButton(onShow)
        }
        state.improvable.isEmpty() -> Text(StudyTexts.IMPROVABLE_NONE, style = Type.body, color = colors.body)
        else -> {
            state.improvable.forEachIndexed { i, row -> ImprovableRow(row, last = i == state.improvable.lastIndex) }
            Text(StudyTexts.IMPROVABLE_NOTE, Modifier.padding(top = 10.dp), style = Type.caption, color = colors.muted)
        }
    }
}

@Composable
private fun ImprovableRow(row: CourseGrade, last: Boolean) {
    Row(
        Modifier.fillMaxWidth().ruled(!last).heightIn(min = 58.dp).padding(vertical = 8.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            NameText(row.name, style = Type.row, color = colors.text, maxLines = 2)
            Text(row.credits, style = Type.caption, color = colors.muted)
        }
        Text(row.letter, style = Type.heading, color = colors.text)
    }
}

@Composable
private fun PlainRow(name: String, end: String, last: Boolean) {
    Row(
        Modifier.fillMaxWidth().ruled(!last).heightIn(min = 46.dp).padding(vertical = 8.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NameText(name, Modifier.weight(1f), style = Type.input, color = colors.text, maxLines = 2)
        Text(end, style = Type.timeDone, color = colors.muted, maxLines = 1)
    }
}

@Composable
fun LetterSheet(course: SimulatedCourse, store: StudyStore, wide: Boolean, onClose: () -> Unit) {
    var letter by rememberSaveable { mutableStateOf(course.letter) }
    SuloSheet(course.name, wide, onClose) { leave ->
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StudyTexts.letters.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    row.forEach { item -> LetterChoice(item, item == letter, Modifier.weight(1f)) { letter = item } }
                }
            }
        }
        EmberButton(StudyTexts.USE, Modifier.fillMaxWidth().padding(top = 18.dp), enabled = letter != null) {
            val chosen = letter ?: return@EmberButton
            leave { store.grade(course.id, chosen) }
        }
        PlainButton(StudyTexts.REMOVE, Modifier.padding(top = 4.dp)) { leave { store.remove(course.id) } }
    }
}

@Composable
private fun LetterChoice(letter: String, on: Boolean, modifier: Modifier, onChoose: () -> Unit) {
    Box(
        modifier
            .clip(CircleShape)
            .background(if (on) colors.chosen else colors.sheetCard)
            .selectable(on, role = Role.RadioButton, onClick = onChoose)
            .semantics { contentDescription = StudyTexts.spoken(letter) }
            .heightIn(min = 52.dp),
        contentAlignment = Alignment.Center,
    ) { Text(letter, style = Type.button, color = if (on) colors.onChosen else colors.text) }
}

/** A course that is not on the list yet, or one from the transcript a second time. */
@Composable
fun AddCourseSheet(simulation: SimulationState, covered: Boolean, store: StudyStore, wide: Boolean, onClose: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var credits by rememberSaveable { mutableIntStateOf(3) }
    SuloSheet(StudyTexts.ADD, wide, onClose) { leave ->
        ChipLabel(StudyTexts.NAME)
        NameField(name) { name = it }
        ChipLabel(StudyTexts.HOW_MANY, Modifier.padding(top = 16.dp))
        Chips(StudyTexts.creditChoices, { "$it" }, credits) { credits = it }
        EmberButton(StudyTexts.ADD_THIS, Modifier.fillMaxWidth().padding(top = 14.dp)) { leave { store.add(name, credits) } }
        if (!covered && simulation.repeats.isNotEmpty()) {
            ChipLabel(StudyTexts.REPEAT, Modifier.padding(top = 22.dp))
            simulation.repeats.forEachIndexed { i, row ->
                Row(
                    Modifier.fillMaxWidth().ruled(i < simulation.repeats.lastIndex).selectable(false, role = Role.Button) { leave { store.repeat(row.id) } }.heightIn(min = 54.dp).padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    NameText(row.name, Modifier.weight(1f), style = Type.input, color = colors.text, maxLines = 2)
                    Text(row.credits, style = Type.timeDone, color = colors.muted)
                    Text(row.letter.orEmpty(), style = Type.heading, color = colors.text)
                }
            }
        }
        PlainButton(StudyTexts.CLOSE, Modifier.padding(top = 4.dp)) { leave {} }
    }
}

@Composable
private fun NameField(name: String, onChange: (String) -> Unit) {
    BasicTextField(
        name,
        { onChange(it.take(Limits.TITLE)) },
        Modifier.fillMaxWidth().padding(top = 3.dp).semantics { contentDescription = StudyTexts.NAME },
        textStyle = Type.input.copy(color = colors.text),
        singleLine = true,
        cursorBrush = SolidColor(colors.text),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        decorationBox = { field ->
            Box(Modifier.fillMaxWidth().clip(FieldShape).background(colors.input).heightIn(min = 52.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) { field() }
        },
    )
}
