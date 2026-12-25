package dev.ikrar.sulo.coba

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.CourseColor
import dev.ikrar.sulo.shared.CourseStore
import dev.ikrar.sulo.shared.CourseTexts
import dev.ikrar.sulo.shared.Limits
import dev.ikrar.sulo.shared.Texts

/** Every change counts at once, so "Selesai" only closes. */
@Composable
fun CourseSettingsSheet(calls: CourseCalls, wide: Boolean, onClose: () -> Unit) {
    val store = calls.store
    val course = store.settings(calls.course.id) ?: return
    SuloSheet(CourseTexts.SETTINGS, wide, onClose) { leave ->
        Label(CourseTexts.NICKNAME)
        NicknameField(course.nickname, course.name) { store.rename(course.id, it) }
        if (course.nickname.isNotEmpty()) {
            NameText("Di SIKOLA: ${course.name}", Modifier.padding(top = 6.dp), style = Type.caption, color = colors.muted, maxLines = 2)
        }
        Label(CourseTexts.COLOR, Modifier.padding(top = 16.dp))
        Swatches(course.color) { store.recolor(course.id, it) }
        Row(
            Modifier.padding(top = 14.dp).fillMaxWidth().switchRow(course.followed) { store.follow(course.id, it) }.heightIn(min = 56.dp),
            horizontalArrangement = Arrangement.spacedBy(13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TwoLines(CourseTexts.FOLLOW, CourseTexts.FOLLOW_HINT, Modifier.weight(1f))
            SwitchFace(course.followed)
        }
        SoftButton(CourseTexts.FINISHED, Modifier.padding(top = 16.dp).fillMaxWidth(), ground = colors.sheetCard) { leave {} }
        PlainButton(Texts.OPEN_SIKOLA, Modifier.padding(top = 4.dp)) { leave { calls.toSikola(course.link) } }
    }
}

@Composable
private fun Label(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(bottom = 7.dp), style = Type.time, color = colors.text)

@Composable
private fun NicknameField(saved: String, name: String, onChange: (String) -> Unit) {
    // What is typed keeps its spaces here; the store tidies its own copy.
    var text by rememberSaveable { mutableStateOf(saved) }
    BasicTextField(
        text,
        {
            text = it.take(Limits.TITLE)
            onChange(text)
        },
        Modifier.fillMaxWidth().semantics { contentDescription = CourseTexts.NICKNAME },
        textStyle = Type.input.copy(color = colors.text),
        singleLine = true,
        cursorBrush = SolidColor(colors.text),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        decorationBox = { field ->
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.input).heightIn(min = 52.dp).padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (text.isEmpty()) NameText(name, style = Type.input, color = colors.muted, maxLines = 1)
                field()
            }
        },
    )
}

@Composable
private fun Swatches(chosen: CourseColor?, onPick: (CourseColor?) -> Unit) {
    val shape = RoundedCornerShape(15.dp)
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        (listOf(null) + CourseColor.entries).forEach { color ->
            val on = color == chosen
            val ground = if (color == null) Modifier.background(colors.sheetCard) else Modifier.background(Fixed.tile(color))
            Box(
                Modifier
                    .size(48.dp)
                    .clip(shape)
                    .then(ground)
                    .selectable(on, role = Role.RadioButton) { onPick(color) }
                    .semantics { contentDescription = CourseTexts.color(color) },
                contentAlignment = Alignment.Center,
            ) {
                when {
                    on -> Icon(Icons.check, contentDescription = null, tint = if (color == null) colors.text else Color.White, modifier = Modifier.size(20.dp))
                    color == null -> Text(CourseTexts.COLOR_AUTO, style = Type.mark, color = colors.text, maxLines = 1)
                }
            }
        }
    }
}

/** Asked before a large file is saved. */
@Composable
fun LargeFileQuestion(store: CourseStore) {
    val question = store.state.collectAsState().value.question ?: return
    AlertDialog(
        onDismissRequest = store::dismissQuestion,
        title = {
            HidesWithLock()
            OwnTextSize { Text(question.title, style = Type.section) }
        },
        text = { OwnTextSize { Text(question.hint, style = Type.emptyHint) } },
        confirmButton = { OwnTextSize { TextButton(store::confirmSave) { Text(CourseTexts.SAVE_ANYWAY, style = Type.button, color = colors.text) } } },
        dismissButton = { OwnTextSize { TextButton(store::dismissQuestion) { Text(Texts.CANCEL, style = Type.button, color = colors.text) } } },
        containerColor = colors.sheet,
        titleContentColor = colors.text,
        textContentColor = colors.muted,
    )
}
