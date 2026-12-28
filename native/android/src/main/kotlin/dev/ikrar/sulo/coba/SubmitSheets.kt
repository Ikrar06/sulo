package dev.ikrar.sulo.coba

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.ButtonLook
import dev.ikrar.sulo.shared.FileMark
import dev.ikrar.sulo.shared.NameField
import dev.ikrar.sulo.shared.PickedFile
import dev.ikrar.sulo.shared.PointKind
import dev.ikrar.sulo.shared.SheetFile
import dev.ikrar.sulo.shared.SubmitAsk
import dev.ikrar.sulo.shared.SubmitButton
import dev.ikrar.sulo.shared.SubmitPoint
import dev.ikrar.sulo.shared.SubmitSheet
import dev.ikrar.sulo.shared.SubmitSkeleton
import dev.ikrar.sulo.shared.SubmitStage
import dev.ikrar.sulo.shared.SubmitStore
import dev.ikrar.sulo.shared.SubmitTexts
import dev.ikrar.sulo.shared.TaskFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Opens the system's file picker, where several can be ticked. Only what is chosen there is ever seen, so no permission is asked. */
@Composable
fun rememberFilePicker(submit: SubmitStore, onMissing: (String) -> Unit, more: Boolean = false, onPicked: (List<PickedFile>) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch { onPicked(withContext(Dispatchers.IO) { uris.map(context::readPicked) }) }
    }
    return {
        val samples = submit.sample(more)
        if (samples.isNotEmpty()) {
            onPicked(samples)
        } else {
            try {
                picker.launch(arrayOf("*/*"))
            } catch (_: ActivityNotFoundException) {
                onMissing(SubmitTexts.NO_PICKER)
            }
        }
    }
}

/** The same for exactly one file: which one it is to replace is kept while the picker is open, even if Sulo is closed meanwhile. */
@Composable
fun rememberReplacing(submit: SubmitStore, taskId: String, onMissing: (String) -> Unit): (TaskFile) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var old by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    fun place(files: List<PickedFile>) {
        if (old.size == 3) submit.replace(taskId, TaskFile(old[0], old[1], old[2]), files)
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { place(listOf(withContext(Dispatchers.IO) { context.readPicked(uri) })) }
    }
    return { file ->
        old = listOf(file.name, file.kind, file.size)
        val samples = submit.sample(more = false)
        try {
            if (samples.isNotEmpty()) place(samples) else picker.launch(arrayOf("*/*"))
        } catch (_: ActivityNotFoundException) {
            onMissing(SubmitTexts.NO_PICKER)
        }
    }
}

/** Opens SIKOLA's sign-in page over whatever is there. */
val LocalSignIn = staticCompositionLocalOf<() -> Unit> { {} }

/** The one sheet that goes with the files from "chosen" to "Terkumpul", or to what stands in the way. */
@Composable
fun SubmitSheets(submit: SubmitStore, taskId: String, wide: Boolean, onPick: () -> Unit, onMissing: (String) -> Unit, onSikola: () -> Unit) {
    val state by submit.state.collectAsState()
    LaunchedEffect(taskId) { submit.resume(taskId) }
    val signIn = LocalSignIn.current
    val onAdd = rememberFilePicker(submit, onMissing, more = true, submit::add)
    val sheet = state.sheet?.takeIf { it.taskId == taskId } ?: return
    if (sheet.stage == SubmitStage.SENDING) LoadSkyAhead(wide)
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(sheet.stage, sheet.title) {
        if (sheet.stage == SubmitStage.PROBLEM) haptics.performHapticFeedback(HapticFeedbackType.Reject)
    }
    SuloSheet(sheet.title, wide, submit::close, sheet.locked) { leave ->
        // A name being typed stays while the sheet is redrawn around it, and is gone with the next file.
        var typed by rememberSaveable(sheet.naming) { mutableStateOf(sheet.naming?.text.orEmpty()) }
        sheet.naming?.let { NameEntry(it, typed, submit.nameHint(typed), { text -> typed = text }) { submit.rename(typed) } }
        if (sheet.files.isNotEmpty()) SheetFiles(sheet, onPick, onAdd, submit::remove, submit::startRename)
        when (sheet.stage) {
            SubmitStage.CHECKING, SubmitStage.CONFIRM ->
                Arriving(sheet.stage == SubmitStage.CHECKING, bones = { PointBones() }) { Points(sheet.points) }
            SubmitStage.SENDING, SubmitStage.DRAFT, SubmitStage.PROBLEM -> Hint(sheet)
            SubmitStage.ASKING -> {
                Hint(sheet)
                Points(sheet.points)
            }
            SubmitStage.NAMING -> Unit
        }
        if (sheet.statement.isNotEmpty()) Statement(sheet.statement, sheet.agreed) { submit.ask(SubmitAsk.AGREE) }
        if (sheet.busy.isNotEmpty()) BusyButton(sheet.busy, Modifier.padding(top = 22.dp))
        Column(Modifier.padding(top = if (sheet.stage == SubmitStage.PROBLEM) 16.dp else 22.dp)) {
            sheet.buttons.forEachIndexed { i, button ->
                val enabled = if (button.ask == SubmitAsk.NAME) submit.nameReady(typed) else button.enabled
                SheetButton(button, first = i == 0, enabled) {
                    when (button.ask) {
                        SubmitAsk.PICK -> onPick()
                        // The sheet stays, so what to do next is still there on the way back.
                        SubmitAsk.OPEN_SIKOLA -> onSikola()
                        SubmitAsk.SIGN_IN -> signIn()
                        SubmitAsk.CLOSE -> leave {}
                        SubmitAsk.NAME -> submit.rename(typed)
                        else -> submit.ask(button.ask)
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetButton(button: SubmitButton, first: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val icon = Icons.external.takeIf { button.ask == SubmitAsk.OPEN_SIKOLA && button.look == ButtonLook.SOFT }
    val wide = Modifier.padding(top = if (first) 0.dp else 10.dp).fillMaxWidth()
    when (button.look) {
        ButtonLook.EMBER -> EmberButton(button.label, wide, icon, enabled, onClick = onClick)
        ButtonLook.SOFT -> SoftButton(button.label, wide, icon, colors.sheetCard, onClick = onClick)
        ButtonLook.PLAIN -> PlainButton(button.label, Modifier.padding(top = if (first) 0.dp else 4.dp), onClick = onClick)
    }
}

/** A list longer than this scrolls by itself, so the button to send stays in sight. */
private const val ROWS_SEEN = 3.5f

@Composable
private fun SheetFiles(sheet: SubmitSheet, onChange: () -> Unit, onAdd: () -> Unit, onRemove: (Int) -> Unit, onRename: (Int) -> Unit) {
    val ground = if (sheet.boxed) Modifier.clip(RoundedCornerShape(22.dp)).background(colors.input) else Modifier
    val scrolls = if (sheet.files.size > ROWS_SEEN) Modifier.heightIn(max = 72.dp * ROWS_SEEN).verticalScroll(rememberScrollState()) else Modifier
    Column(Modifier.fillMaxWidth().then(ground)) {
        Column(scrolls) {
            sheet.files.forEachIndexed { i, line ->
                FileRow(i, line, sheet.boxed, { onRename(line.place) }.takeIf { line.canRename }) {
                    when {
                        sheet.canChange -> TextEnd(SubmitTexts.CHANGE, onClick = onChange)
                        line.canRemove -> CrossEnd(SubmitTexts.remove(line.file)) { onRemove(i) }
                        else -> Mark(line.mark)
                    }
                }
            }
        }
        if (sheet.canAdd) AddRow(sheet.room, onAdd)
    }
}

@Composable
private fun FileRow(place: Int, line: SheetFile, boxed: Boolean, onRename: (() -> Unit)?, end: @Composable () -> Unit) {
    val flight = LocalFlight.current
    // Only its place: on "Terkumpul" the file takes off from there.
    val told = Modifier.onGloballyPositioned { flight.icons[place] = it.positionOnScreen() + Offset(it.size.width / 2f, it.size.height / 2f) }
    Row(
        Modifier.fillMaxWidth().then(if (boxed) Modifier.heightIn(min = 72.dp).padding(start = 16.dp, end = 6.dp) else Modifier),
        horizontalArrangement = Arrangement.spacedBy(15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FileIcon(told, iconOf(line.file.look))
        val tap = if (onRename == null) Modifier else Modifier.clickable(role = Role.Button, onClickLabel = SubmitTexts.RENAME, onClick = onRename).heightIn(min = 48.dp)
        Column(Modifier.weight(1f).then(tap).padding(vertical = 8.dp).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.Center) {
            NameText(line.file.name, style = Type.row, color = colors.text, maxLines = 2)
            val size = listOf(line.file.kind, line.file.size).filter { it.isNotEmpty() }.joinToString(", ")
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(size, style = Type.caption, color = colors.muted)
                // The whole of the words is the button; this only shows that they can be changed.
                if (onRename != null) Icon(Icons.edit, contentDescription = null, tint = colors.link, modifier = Modifier.size(15.dp))
            }
        }
        end()
    }
}

/** The ending stands beside the field: it cannot be typed over, because the lecturer's limits go by it. */
@Composable
private fun NameEntry(field: NameField, text: String, hint: String, onChange: (String) -> Unit, onDone: () -> Unit) {
    // Everything is selected at first, so a new name can be typed straight over it.
    var value by remember(field) { mutableStateOf(TextFieldValue(text, TextRange(0, text.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(field) { focus.requestFocus() }
    BasicTextField(
        value,
        {
            value = it
            onChange(it.text)
        },
        Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = SubmitTexts.RENAME },
        textStyle = Type.input.copy(color = colors.text),
        singleLine = true,
        cursorBrush = SolidColor(colors.text),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions { onDone() },
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.input).heightIn(min = 52.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) { inner() }
                Text(field.ending, Modifier.padding(start = 8.dp), style = Type.input, color = colors.muted)
            }
        },
    )
    Text(hint, Modifier.padding(start = 2.dp, top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = Type.emptyHint, color = colors.muted)
}

/** SIKOLA's own words, ticked by the student and by nobody else. */
@Composable
private fun Statement(words: String, agreed: Boolean, onToggle: () -> Unit) {
    val box = RoundedCornerShape(7.dp)
    Row(
        Modifier
            .padding(top = 18.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.input)
            .toggleable(agreed, role = Role.Checkbox) { onToggle() }
            .heightIn(min = 52.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(22.dp).clip(box).background(if (agreed) colors.tick else Color.Transparent).border(2.dp, if (agreed) colors.tick else colors.ring, box),
            contentAlignment = Alignment.Center,
        ) { if (agreed) Icon(Icons.check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp)) }
        Text(words, Modifier.weight(1f), style = Type.point, color = colors.body)
    }
}

@Composable
internal fun TextEnd(label: String, says: String? = null, onClick: () -> Unit) = Box(
    Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = says, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 12.dp),
    contentAlignment = Alignment.Center,
) { Text(label, style = Type.change, color = colors.link) }

@Composable
internal fun CrossEnd(label: String, onClick: () -> Unit) = Box(
    Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = label, onClick = onClick).size(48.dp),
    contentAlignment = Alignment.Center,
) { Icon(Icons.close, contentDescription = label, tint = colors.muted, modifier = Modifier.size(18.dp)) }

/** How far this one is, while they go one after another. */
@Composable
private fun Mark(mark: FileMark) {
    if (mark == FileMark.NONE) return
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        if (mark == FileMark.SENT) Icon(Icons.received, SubmitTexts.SENT, Modifier.size(24.dp), colors.received)
        else CircularProgressIndicator(Modifier.size(20.dp), color = colors.tick, trackColor = Color.Transparent, strokeWidth = 2.dp)
    }
}

@Composable
private fun AddRow(room: String, onAdd: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onAdd).heightIn(min = 52.dp).padding(start = 16.dp, end = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(15.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Box(Modifier.width(44.dp), contentAlignment = Alignment.Center) { Icon(Icons.add, contentDescription = null, tint = colors.link, modifier = Modifier.size(20.dp)) }
    val large = largeText()
    Column(Modifier.weight(1f)) {
        Text(SubmitTexts.ADD, style = Type.change, color = colors.link)
        // Beside large words it would leave them no room.
        if (large && room.isNotEmpty()) Text(room, style = Type.caption, color = colors.muted)
    }
    if (!large && room.isNotEmpty()) Text(room, style = Type.caption, color = colors.muted)
}

@Composable
private fun Points(points: List<SubmitPoint>) {
    Column(Modifier.padding(start = 2.dp, top = 18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        points.forEach { point ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val (icon, tint) = sign(point.kind)
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.padding(top = 1.dp).size(19.dp))
                Text(
                    buildAnnotatedString {
                        append(point.before)
                        withStyle(SpanStyle(color = colors.text, fontWeight = FontWeight.SemiBold)) { append(point.strong) }
                        append(point.after)
                    },
                    style = Type.point,
                    color = colors.body,
                )
            }
        }
    }
}

@Composable
private fun sign(kind: PointKind): Pair<ImageVector, Color> = when (kind) {
    PointKind.TASK -> Icons.task to Fixed.point
    PointKind.ON_TIME -> Icons.clock to Fixed.point
    PointKind.LATE -> Icons.clock to colors.late
    PointKind.LIMITS -> Icons.received to Fixed.point
    PointKind.BESIDE -> Icons.add to Fixed.point
    PointKind.SWAP -> Icons.refresh to Fixed.point
    PointKind.STAYS -> Icons.received to Fixed.point
    PointKind.GRADED -> Icons.info to colors.soon
    PointKind.LOCKS -> Icons.lock to colors.soon
}

/** Stands where the lines will come while the form is being read; the button below says so aloud. */
@Composable
private fun PointBones() {
    val sheen = rememberSheen()
    val tones = listOf(colors.bone, colors.boneLight, colors.bone)
    Column(Modifier.padding(start = 2.dp, top = 18.dp).clearAndSetSemantics {}, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SubmitSkeleton.points.forEach { lines ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Bone(19.dp, 19.dp, sheen, tones, Modifier.padding(top = 1.dp))
                Column {
                    lines.forEach { width ->
                        Box(Modifier.heightIn(min = 21.dp), contentAlignment = Alignment.CenterStart) { Bone(width.dp, 11.dp, sheen, tones) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Hint(sheet: SubmitSheet) {
    if (sheet.hint.isEmpty()) return
    Text(
        sheet.hint,
        Modifier.padding(top = if (sheet.files.isEmpty()) 0.dp else 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
        style = Type.emptyHint,
        color = colors.muted,
    )
}

/** In the main button's place while there is only waiting to do. */
@Composable
fun BusyButton(label: String, modifier: Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(colors.sheetCard)
            .heightIn(min = 55.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(Modifier.size(18.dp), color = colors.tick, trackColor = Color.Transparent, strokeWidth = 2.dp)
        Text(label, style = Type.button, color = colors.text)
    }
}
