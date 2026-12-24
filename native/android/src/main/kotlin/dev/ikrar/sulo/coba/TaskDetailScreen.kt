package dev.ikrar.sulo.coba

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.MainAction
import dev.ikrar.sulo.shared.SubmitStore
import dev.ikrar.sulo.shared.TaskDetail
import dev.ikrar.sulo.shared.TaskListStore
import dev.ikrar.sulo.shared.Texts

/** From the status bar's lower edge to the sheet, and how far the sky goes on behind it. */
private val SkyBelowBar = 271.dp
private val SkyBehindSheet = 152.dp

/** Under this width the tablet's two columns would each be too thin to read. */
private val TwoColumns = 560.dp

/** What a detail can ask for; the screen and the tablet's panel answer it in the same way. */
class DetailCalls(val store: TaskListStore, val task: TaskDetail, val open: (DetailSheet) -> Unit, val toSikola: () -> Unit, val submit: () -> Unit)

/** A removed task keeps its last look while its page slides away. */
@Composable
private fun rememberTask(store: TaskListStore, id: String): TaskDetail? {
    val state by store.state.collectAsState()
    val last = remember(id) { arrayOfNulls<TaskDetail>(1) }
    return remember(state, id) { store.detail(id) ?: last[0] }.also { last[0] = it }
}

@Composable
private fun rememberCalls(store: TaskListStore, submit: SubmitStore, task: TaskDetail, open: (DetailSheet) -> Unit, onMissing: (String) -> Unit): DetailCalls {
    val context = LocalContext.current
    return DetailCalls(
        store,
        task,
        open,
        toSikola = { if (task.link.isEmpty() || !context.openPage(task.link)) onMissing(Texts.OPEN_SIKOLA) },
        submit = rememberFilePicker(submit, onMissing) { submit.pick(task.id, it) },
    )
}

@Composable
fun TaskDetailScreen(store: TaskListStore, submit: SubmitStore, id: String, onBack: () -> Unit, onMissing: (String) -> Unit) {
    val task = rememberTask(store, id) ?: return
    var sheet by rememberSaveable { mutableStateOf<DetailSheet?>(null) }
    val calls = rememberCalls(store, submit, task, { sheet = it }, onMissing)
    val sheetTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + SkyBelowBar
    val scroll = rememberScrollState()
    val room = with(LocalDensity.current) { (SkyBelowBar - PageBarHeight).toPx() }
    val covered by remember(room) { derivedStateOf { scroll.value > room } }
    Box(Modifier.fillMaxSize().background(colors.page)) {
        Box(Modifier.fillMaxSize().imePadding().verticalScroll(scroll)) {
            Sky(R.drawable.sky_detail_day, R.drawable.sky_detail_night, Modifier.fillMaxWidth().height(sheetTop + SkyBehindSheet))
            Papers(task.file?.kind, Modifier.fillMaxWidth().height(sheetTop))
            Column(
                Modifier
                    .padding(top = sheetTop)
                    .fillMaxWidth()
                    .heightIn(min = SkyBehindSheet)
                    .clip(RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp))
                    .background(colors.page)
                    .navigationBarsPadding()
                    .padding(start = 22.dp, top = 26.dp, end = 22.dp, bottom = 12.dp),
            ) {
                Column(Modifier.padding(horizontal = 2.dp)) {
                    Facts(task)
                    Given(calls, wide = false)
                    Mine(calls)
                    Note(calls)
                    Explanation(task)
                }
                PhoneActions(calls)
            }
        }
        PageBar(task.name, Texts.MORE, covered, onBack) { sheet = DetailSheet.MENU }
    }
    DetailSheets(sheet, calls, wide = false, { sheet = it }, onRemoved = onBack)
    SubmitSheets(submit, id, wide = false, calls.submit, onMissing, calls.toSikola)
}

/** The tablet's right panel: no sky of its own, the actions right under the facts, the rest in two columns. */
@Composable
fun TaskDetailPanel(store: TaskListStore, submit: SubmitStore, id: String, onRemoved: () -> Unit, onMissing: (String) -> Unit) = key(id) {
    DetailPanelBody(store, submit, id, onRemoved, onMissing)
}

/** The body is a function of its own: Kotlin 2.5.0 leaves a marker behind for "return@key", and R8 stops on it. */
@Composable
private fun DetailPanelBody(store: TaskListStore, submit: SubmitStore, id: String, onRemoved: () -> Unit, onMissing: (String) -> Unit) {
    val task = rememberTask(store, id) ?: return
    var sheet by rememberSaveable { mutableStateOf<DetailSheet?>(null) }
    val calls = rememberCalls(store, submit, task, { sheet = it }, onMissing)
    Box(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
            val inTwo = maxWidth - 64.dp >= TwoColumns
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp, vertical = 24.dp)) {
                Facts(task, Modifier.padding(end = 60.dp))
                PanelActions(calls)
                if (inTwo) {
                    Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                        Column(Modifier.weight(298f)) {
                            Given(calls, wide = true)
                            Note(calls)
                        }
                        Column(Modifier.weight(342f)) {
                            Mine(calls)
                            Explanation(task)
                        }
                    }
                } else {
                    Given(calls, wide = true)
                    Mine(calls)
                    Note(calls)
                    Explanation(task)
                }
            }
        }
        Box(Modifier.align(Alignment.TopEnd).padding(top = 24.dp, end = 32.dp)) {
            RoundButton(Icons.more, Texts.MORE, colors.card) { sheet = DetailSheet.MENU }
            // Opens from the button itself, as drawn.
            WideMenu(sheet == DetailSheet.MENU, calls) { sheet = it }
        }
    }
    DetailSheets(sheet, calls, wide = true, { sheet = it }, onRemoved)
    SubmitSheets(submit, id, wide = true, calls.submit, onMissing, calls.toSikola)
}

/** From SIKOLA: the grade, the instructions and the files. */
@Composable
private fun Given(calls: DetailCalls, wide: Boolean) {
    val task = calls.task
    task.grade?.let { GradeCard(task.id, it) }
    Instructions(task)
    task.file?.let { FileLine(Texts.ATTACHMENT, it, Texts.saved(it, wide)) }
    task.handedInFiles.forEachIndexed { i, file -> FileLine(if (i == 0) Texts.HANDED_IN else null, file, Texts.size(file)) }
    if (task.grade != null) CommentLine(calls.toSikola)
}

/** The student's own: deadline, reminder, steps. */
@Composable
private fun Mine(calls: DetailCalls) {
    val task = calls.task
    task.personalDue?.let {
        Heading(Texts.PERSONAL_DUE)
        InfoCard(it, Modifier.padding(top = 6.dp)) { calls.open(DetailSheet.PERSONAL_DUE) }
    }
    task.reminder?.let {
        Heading(Texts.REMINDER)
        InfoCard(it, Modifier.padding(top = 6.dp)) { calls.open(DetailSheet.SNOOZE) }
    }
    if (task.showsSteps) Steps(task, calls.store)
}

@Composable
private fun Note(calls: DetailCalls) {
    if (calls.task.showsNote) NoteField(calls.task.id, calls.task.note) { calls.store.setNote(calls.task.id, it) }
}

@Composable
private fun Explanation(task: TaskDetail) {
    if (task.explanation.isNotEmpty()) Text(task.explanation, Modifier.padding(top = 18.dp), style = Type.emptyHint, color = colors.muted)
}

@Composable
private fun rememberToggle(calls: DetailCalls): () -> Unit {
    val haptics = LocalHapticFeedback.current
    return {
        haptics.performHapticFeedback(if (calls.task.done) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
        calls.store.toggleDone(calls.task.id)
    }
}

@Composable
private fun MainButton(calls: DetailCalls, modifier: Modifier) {
    val label = Texts.main(calls.task.main)
    when (calls.task.main) {
        MainAction.SUBMIT -> EmberButton(label, modifier, onClick = calls.submit)
        MainAction.HAND_IN_ON_SIKOLA -> EmberButton(label, modifier, Icons.external, onClick = calls.toSikola)
        MainAction.OPEN_ON_SIKOLA -> SoftButton(label, modifier, Icons.external, onClick = calls.toSikola)
        MainAction.ONLY_TICK -> Unit
    }
}

@Composable
private fun PhoneActions(calls: DetailCalls) {
    val toggle = rememberToggle(calls)
    val label = Texts.tick(calls.task.done)
    if (calls.task.main == MainAction.ONLY_TICK) {
        SoftButton(label, Modifier.padding(top = 26.dp).fillMaxWidth(), onClick = toggle)
        return
    }
    MainButton(calls, Modifier.padding(top = 26.dp).fillMaxWidth())
    Box(
        Modifier.padding(top = 4.dp).fillMaxWidth().clip(CircleShape).clickable(role = Role.Button, onClick = toggle).heightIn(min = 48.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = Type.button, color = colors.text) }
}

@Composable
private fun PanelActions(calls: DetailCalls) {
    FlowRow(
        Modifier.padding(top = 21.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MainButton(calls, Modifier.widthIn(min = 320.dp))
        SoftButton(Texts.tick(calls.task.done), Modifier.widthIn(min = 180.dp), onClick = rememberToggle(calls))
    }
}
