@file:OptIn(ExperimentalMaterial3Api::class)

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.Deadlines
import dev.ikrar.sulo.shared.Limits
import dev.ikrar.sulo.shared.OwnTaskDraft
import dev.ikrar.sulo.shared.TaskListStore
import dev.ikrar.sulo.shared.Texts

private const val DAY_MS = 86_400_000L
val FieldShape = RoundedCornerShape(16.dp)

/** "Tambah tugas" when [id] is null, "Ubah tugas" otherwise. */
@Composable
fun OwnTaskSheet(store: TaskListStore, id: String?, wide: Boolean, onClose: () -> Unit, onRemoved: () -> Unit = {}) {
    val start = store.draft(id)
    var title by rememberSaveable { mutableStateOf(start.title) }
    var course by rememberSaveable { mutableStateOf(start.course) }
    var due by rememberSaveable { mutableStateOf(start.dueAt) }
    var asking by rememberSaveable { mutableStateOf(false) }
    val draft = OwnTaskDraft(title, course, due)
    SuloSheet(if (id == null) Texts.ADD_TASK else Texts.EDIT_TASK, wide, onClose) { leave ->
        TitleField(title) { title = it }
        CourseField(course, store.courses(), Modifier.padding(top = 16.dp)) { course = it }
        DueFields(due, Modifier.padding(top = 16.dp)) { due = it }
        Text(Texts.ownHint(wide), Modifier.padding(top = 16.dp), style = Type.emptyHint, color = colors.muted)
        EmberButton(Texts.SAVE, Modifier.padding(top = 16.dp).fillMaxWidth(), enabled = draft.ready) { leave { store.saveOwn(id, draft) } }
        if (id != null) PlainButton(Texts.REMOVE_TASK, Modifier.padding(top = 6.dp), colors.late) { asking = true }
        PlainButton(Texts.CANCEL, Modifier.padding(top = 4.dp)) { leave {} }
        if (asking && id != null) {
            AskRemove({ asking = false }) {
                asking = false
                leave {
                    onRemoved()
                    store.removeOwn(id)
                }
            }
        }
    }
}

@Composable
private fun AskRemove(onKeep: () -> Unit, onRemove: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep,
        title = {
            HidesWithLock()
            OwnTextSize { Text(Texts.REMOVE_QUESTION, style = Type.section) }
        },
        text = { OwnTextSize { Text(Texts.REMOVE_HINT, style = Type.emptyHint) } },
        confirmButton = { OwnTextSize { TextButton(onRemove) { Text(Texts.REMOVE_TASK, style = Type.button, color = colors.late) } } },
        dismissButton = { OwnTextSize { TextButton(onKeep) { Text(Texts.CANCEL, style = Type.button, color = colors.text) } } },
        containerColor = colors.sheet,
        titleContentColor = colors.text,
        textContentColor = colors.muted,
    )
}

@Composable
fun Labelled(label: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(label, style = Type.time, color = colors.text)
        content()
    }
}

@Composable
private fun TitleField(title: String, onChange: (String) -> Unit) {
    Labelled(Texts.TITLE) {
        BasicTextField(
            title,
            { onChange(it.take(Limits.TITLE)) },
            Modifier.fillMaxWidth().semantics { contentDescription = Texts.TITLE },
            textStyle = Type.input.copy(color = colors.text),
            singleLine = true,
            cursorBrush = SolidColor(colors.text),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            decorationBox = { field ->
                Box(
                    Modifier.fillMaxWidth().clip(FieldShape).background(colors.input).heightIn(min = 52.dp).padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (title.isEmpty()) Text(Texts.TITLE_EXAMPLE, style = Type.input, color = colors.muted, maxLines = 1)
                    field()
                }
            },
        )
    }
}

/** Looks like a field, opens something to choose from. */
@Composable
fun ChoiceField(label: String, value: String, onPress: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, end: @Composable () -> Unit = {}) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(FieldShape)
            .background(colors.input)
            .clickable(enabled, role = Role.Button, onClick = onPress)
            .semantics { contentDescription = "$label, $value" }
            .heightIn(min = 52.dp)
            .padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NameText(
            value,
            Modifier.weight(1f).padding(vertical = 8.dp).alpha(if (enabled) 1f else 0.5f),
            style = Type.input,
            color = colors.text,
            maxLines = 2,
        )
        end()
    }
}

@Composable
private fun CourseField(course: String, courses: List<String>, modifier: Modifier, onChange: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Labelled(Texts.COURSE, modifier) {
        Box {
            ChoiceField(Texts.COURSE, course.ifEmpty { Texts.NO_COURSE }, onPress = { open = true }) {
                Icon(Icons.down, contentDescription = null, tint = colors.muted, modifier = Modifier.padding(horizontal = 16.dp).size(20.dp))
            }
            DropdownMenu(open, { open = false }, shape = FieldShape, containerColor = colors.sheet) {
                HidesWithLock()
                // A course that is no longer followed stays choosable for the task that has it.
                OwnTextSize {
                    Column {
                        (listOf("") + courses + course).distinct().forEach { name ->
                            DropdownMenuItem(
                                text = { NameText(name.ifEmpty { Texts.NO_COURSE }, style = if (name == course) Type.row else Type.input, color = colors.text, maxLines = 2) },
                                onClick = {
                                    open = false
                                    onChange(name)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

private enum class Picking { DAY, CLOCK }

/** A day and a time side by side; without a day there is no time to choose. */
@Composable
fun DueFields(due: Long?, modifier: Modifier = Modifier, onChange: (Long?) -> Unit) {
    var picking by rememberSaveable { mutableStateOf<Picking?>(null) }
    val minute = due?.let(Deadlines::minuteOf) ?: Deadlines.END_OF_DAY
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Labelled(Texts.DUE, Modifier.weight(202f)) {
            ChoiceField(Texts.DUE, due?.let(Deadlines::dayText) ?: Texts.NO_DUE, onPress = { picking = Picking.DAY }) {
                if (due != null) {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button) { onChange(null) },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.close, contentDescription = Texts.DUE_CLEAR, tint = colors.muted, modifier = Modifier.size(16.dp)) }
                }
            }
        }
        Labelled(Texts.CLOCK, Modifier.weight(128f)) {
            ChoiceField(Texts.CLOCK, due?.let(Deadlines::clockText) ?: "23.59", enabled = due != null, onPress = { picking = Picking.CLOCK })
        }
    }
    val done = { picking = null }
    when (picking) {
        Picking.DAY -> PickDay(due, done) { onChange(Deadlines.at(it, minute)) }
        Picking.CLOCK -> if (due != null) PickClock(minute, done) { onChange(Deadlines.at(Deadlines.dayOf(due), it)) }
        null -> Unit
    }
}

@Composable
private fun PickDay(due: Long?, onClose: () -> Unit, onPick: (Long) -> Unit) {
    // The picker speaks UTC midnights, so the day travels as a number and never crosses a time zone.
    val today = Deadlines.dayOf(System.currentTimeMillis() / 1_000)
    val state = rememberDatePickerState(initialSelectedDateMillis = (due?.let(Deadlines::dayOf) ?: today) * DAY_MS)
    DatePickerDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton({
                state.selectedDateMillis?.let { onPick(it.floorDiv(DAY_MS)) }
                onClose()
            }) { Text("Pilih", style = Type.button) }
        },
        dismissButton = { TextButton(onClose) { Text(Texts.CANCEL, style = Type.button) } },
    ) {
        HidesWithLock()
        DatePicker(state)
    }
}

@Composable
fun PickClock(minute: Int, onClose: () -> Unit, onPick: (Int) -> Unit) {
    val state = rememberTimePickerState(minute / 60, minute % 60, is24Hour = true)
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton({
                onPick(state.hour * 60 + state.minute)
                onClose()
            }) { Text("Pilih", style = Type.button) }
        },
        dismissButton = { TextButton(onClose) { Text(Texts.CANCEL, style = Type.button) } },
        text = {
            HidesWithLock()
            TimePicker(state)
        },
    )
}
