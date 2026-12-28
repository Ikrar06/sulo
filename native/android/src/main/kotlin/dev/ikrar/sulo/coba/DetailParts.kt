package dev.ikrar.sulo.coba

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.Limits
import dev.ikrar.sulo.shared.TaskCard
import dev.ikrar.sulo.shared.TaskDetail
import dev.ikrar.sulo.shared.TaskFile
import dev.ikrar.sulo.shared.TaskListStore
import dev.ikrar.sulo.shared.TaskStep
import dev.ikrar.sulo.shared.Texts

private val CardShape = RoundedCornerShape(20.dp)

@Composable
fun Facts(task: TaskDetail, titleModifier: Modifier = Modifier) {
    Text(task.name, titleModifier.semantics { heading() }, style = Type.title, color = colors.text)
    Text(task.course, Modifier.padding(top = 6.dp), style = Type.count, color = colors.muted)
    FlowRow(
        Modifier.padding(top = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(22.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        task.figures.forEach { figure ->
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text(figure.label, style = Type.caption, color = colors.muted)
                Text(figure.value, style = Type.figure, color = colors.text)
            }
        }
    }
    if (task.dueLine.isNotEmpty()) Text(task.dueLine, Modifier.padding(top = 4.dp), style = Type.caption, color = colors.muted)
}

@Composable
fun Heading(text: String, modifier: Modifier = Modifier, top: Dp = 18.dp) {
    Text(text, modifier.padding(top = top).semantics { heading() }, style = Type.heading, color = colors.text)
}

@Composable
fun Instructions(task: TaskDetail, wide: Boolean) {
    if (task.instructions.isEmpty()) return
    // Beside another column its heading stands on the same line as the one there.
    Heading(Texts.INSTRUCTIONS, top = if (wide) 18.dp else 15.dp)
    val look = TextLinkStyles(SpanStyle(color = colors.link, textDecoration = TextDecoration.Underline))
    val text = remember(task.instructions, task.links, look) {
        buildAnnotatedString {
            append(task.instructions)
            task.links.forEach { addLink(LinkAnnotation.Url(it.url, look), it.start, it.end) }
        }
    }
    Text(text, Modifier.padding(top = 5.dp), style = Type.body, color = colors.body)
}

/** A file with its name and one line under it. Without a [title] it follows another file under the same one. */
@Composable
fun FileLine(title: String?, file: TaskFile, line: String, end: (@Composable () -> Unit)? = null) {
    if (title != null) Heading(title, top = 15.dp)
    Row(
        // With something to press at its end, only the words are read as one.
        Modifier.padding(top = 11.dp).then(if (end == null) Modifier.semantics(mergeDescendants = true) {} else Modifier),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FileIcon(icon = iconOf(file.look))
        Column(if (end == null) Modifier else Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
            NameText(file.name, style = Type.heading, color = colors.text, maxLines = 2)
            Text(line, style = Type.caption, color = colors.muted)
        }
        // The words end where the column does, not the ground around them that is pressed.
        if (end != null) Row(Modifier.offset(x = 12.dp), verticalAlignment = Alignment.CenterVertically) { end() }
    }
}

/** The grey card with two lines and a pill at its end. */
@Composable
fun InfoCard(card: TaskCard, modifier: Modifier = Modifier, onPress: () -> Unit) {
    InfoCard(modifier, { TwoLines(card.title, card.hint) }, card.button, onPress)
}

@Composable
private fun InfoCard(modifier: Modifier, content: @Composable () -> Unit, button: String, onPress: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(CardShape).background(colors.card).heightIn(min = 65.dp).padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.weight(1f).padding(vertical = 13.dp)) { content() }
        if (button.isNotEmpty()) {
            // The pill is 41 high; the touch area around it is 48.
            Box(Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onPress).heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.clip(CircleShape).background(colors.pill).heightIn(min = 41.dp).padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(button, style = Type.time, color = colors.text) }
            }
        }
    }
}

@Composable
fun TwoLines(title: String, hint: String, modifier: Modifier = Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = Type.row, color = colors.text)
        Text(hint, style = Type.caption, color = colors.muted)
    }
}

/** Hidden each time the page opens: shown only for as long as someone chose to look. */
@Composable
fun GradeCard(id: String, grade: String) {
    val open = LocalSettings.current.run { showsGrades && !privacy }
    var shown by remember(id, open) { mutableStateOf(open) }
    InfoCard(
        Modifier.padding(top = 18.dp),
        {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.grade_glass), contentDescription = null, modifier = Modifier.size(44.dp))
                Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                    Text(Texts.GRADE, style = Type.row, color = colors.text)
                    if (shown) Text(grade, style = Type.figure, color = colors.text) else Text(Texts.GRADE_HIDDEN, style = Type.caption, color = colors.muted)
                }
            }
        },
        if (shown) Texts.GRADE_HIDE else Texts.GRADE_SHOW,
    ) { shown = !shown }
}

@Composable
fun CommentLine(onOpen: () -> Unit) {
    Row(
        Modifier.padding(top = 8.dp).fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TwoLines(Texts.COMMENT, Texts.COMMENT_HINT, Modifier.weight(1f))
        Icon(Icons.external, contentDescription = null, tint = colors.muted, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun Steps(task: TaskDetail, store: TaskListStore) {
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.Bottom) {
        Heading(Texts.STEPS, Modifier.weight(1f))
        if (task.stepCount.isNotEmpty()) Text(task.stepCount, style = Type.caption, color = colors.muted)
    }
    task.steps.forEach { step ->
        key(step.id) { StepLine(step, { store.toggleStep(task.id, step.id) }, { store.removeStep(task.id, step.id) }) }
    }
    if (task.canAddStep) NewStep(task.id) { store.addStep(task.id, it) }
}

@Composable
private fun StepLine(step: TaskStep, onToggle: () -> Unit, onRemove: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).toggleable(step.done, role = Role.Checkbox) { onToggle() }.heightIn(min = 40.dp).padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val box = RoundedCornerShape(7.dp)
            Box(
                Modifier
                    .size(22.dp)
                    .clip(box)
                    .background(if (step.done) colors.tick else Color.Transparent)
                    .border(2.dp, if (step.done) colors.tick else colors.ring, box),
                contentAlignment = Alignment.Center,
            ) { if (step.done) Icon(Icons.check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp)) }
            Text(
                step.text,
                style = Type.step,
                color = if (step.done) colors.muted else colors.text,
                textDecoration = if (step.done) TextDecoration.LineThrough else null,
            )
        }
        Box(
            Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onRemove),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Icon(Icons.close, contentDescription = "${Texts.STEP_REMOVE}: ${step.text}", tint = colors.muted, modifier = Modifier.size(16.dp))
        }
    }
}

/** A row that turns into a field in its own place; Done adds the step and leaves the field open for the next. */
@Composable
private fun NewStep(id: String, onAdd: (String) -> Unit) {
    var writing by rememberSaveable(id) { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (writing) Modifier else Modifier.clickable(role = Role.Button) { writing = true })
            .heightIn(min = 44.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.add, contentDescription = null, tint = colors.muted, modifier = Modifier.size(20.dp))
        }
        if (writing) StepField(onAdd) { writing = false } else Text(Texts.STEP_ADD, style = Type.row, color = colors.muted)
    }
}

@Composable
private fun StepField(onAdd: (String) -> Unit, onEnd: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    BasicTextField(
        text,
        { text = it.take(Limits.STEP) },
        Modifier
            .fillMaxWidth()
            .focusRequester(focus)
            .onFocusChanged {
                // What was typed is kept when the field is left by tapping elsewhere.
                if (focused && !it.isFocused) {
                    onAdd(text)
                    onEnd()
                }
                focused = it.isFocused
            }
            .semantics { contentDescription = Texts.STEP_ADD },
        textStyle = Type.step.copy(color = colors.text),
        singleLine = true,
        cursorBrush = SolidColor(colors.text),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            if (text.isBlank()) {
                onEnd()
            } else {
                onAdd(text)
                text = ""
            }
        }),
        decorationBox = { field ->
            Box {
                if (text.isEmpty()) Text(Texts.STEP_EXAMPLE, style = Type.step, color = colors.muted)
                field()
            }
        },
    )
}

/** Saved with every letter: there is no button to forget. */
@Composable
fun NoteField(id: String, saved: String, onChange: (String) -> Unit) {
    var text by rememberSaveable(id) { mutableStateOf(saved) }
    Heading(Texts.NOTE)
    BasicTextField(
        text,
        {
            text = it.take(Limits.NOTE)
            onChange(text)
        },
        Modifier.padding(top = 6.dp).fillMaxWidth().semantics { contentDescription = Texts.NOTE },
        textStyle = Type.emptyHint.copy(color = colors.text),
        cursorBrush = SolidColor(colors.text),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        decorationBox = { field ->
            Box(Modifier.fillMaxWidth().clip(CardShape).background(colors.card).heightIn(min = 74.dp).padding(horizontal = 16.dp, vertical = 14.dp)) {
                if (text.isEmpty()) Text(Texts.NOTE_EXAMPLE, style = Type.emptyHint, color = colors.muted)
                field()
            }
        },
    )
}
