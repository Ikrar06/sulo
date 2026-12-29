package dev.ikrar.sulo.coba

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.EntryCourse
import dev.ikrar.sulo.shared.EntryMotion
import dev.ikrar.sulo.shared.EntryState
import dev.ikrar.sulo.shared.EntryStep
import dev.ikrar.sulo.shared.EntryTexts
import dev.ikrar.sulo.shared.YouStore
import dev.ikrar.sulo.shared.YouTexts

private const val SLIDE_MS = 300

/** On a tall tablet the page stays a column in the middle, and the steps over it are as wide as it. */
private val PAGE_MAX = 480.dp

/** The questions, one to a page: which one it is stands over them and stays while they go by. */
@Composable
fun Questions(model: TrialModel, state: EntryState, wide: Boolean) {
    StatusBarInk(onSky = true)
    // Its own last step stays drawn while the page is on its way out.
    var shown by rememberSaveable { mutableStateOf(state.step) }
    if (state.of > 0) shown = state.step
    if (wide) {
        // One white sheet in the middle, the sky on both sides of it.
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
            Column(Modifier.widthIn(max = 500.dp).fillMaxHeight().clip(RoundedCornerShape(32.dp)).background(colors.page).padding(top = 14.dp)) {
                Bar(model, state, Modifier.align(Alignment.CenterHorizontally).widthIn(max = PAGE_MAX))
                Sliding(shown) { Question(it, model, state, wide, onSky = false) }
            }
        }
    } else {
        Box(Modifier.fillMaxSize().background(colors.page)) {
            SkyHead(gap = 0.dp, title = { Spacer(Modifier.fillMaxWidth().height(142.dp)) }) {}
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(top = 4.dp)) {
                OnSky { Bar(model, state, Modifier.align(Alignment.CenterHorizontally).widthIn(max = PAGE_MAX)) }
                Sliding(shown) { Question(it, model, state, wide, onSky = true) }
            }
        }
    }
}

@Composable
private fun Bar(model: TrialModel, state: EntryState, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 22.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (state.canBack) RoundButton(Icons.back, EntryTexts.BACK, colors.glass) { model.entry.back() }
        Row(Modifier.weight(1f).clearAndSetSemantics { contentDescription = "Langkah ${state.at + 1} dari ${state.of}" }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(state.of) { i ->
                val ink by animateColorAsState(colors.text.copy(alpha = if (i <= state.at) 1f else 0.18f), tween(SLIDE_MS), label = "step")
                Box(Modifier.weight(1f).height(5.dp).background(ink, CircleShape))
            }
        }
    }
}

@Composable
private fun Sliding(step: EntryStep, page: @Composable (EntryStep) -> Unit) = AnimatedContent(
    step,
    transitionSpec = {
        val on = if (targetState > initialState) 1 else -1
        val slide = tween<androidx.compose.ui.unit.IntOffset>(SLIDE_MS, easing = FastOutSlowInEasing)
        (slideInHorizontally(slide) { on * it } + fadeIn(tween(SLIDE_MS))) togetherWith (slideOutHorizontally(slide) { -on * it } + fadeOut(tween(SLIDE_MS)))
    },
    label = "question",
) { page(it) }

@Composable
private fun Question(step: EntryStep, model: TrialModel, state: EntryState, wide: Boolean, onSky: Boolean) = when (step) {
    EntryStep.COURSES -> Courses(model, state, onSky)
    EntryStep.NICKNAME -> Nickname(model, onSky)
    EntryStep.LETTERS -> Letters(model, onSky)
    else -> Reminding(model, wide, onSky)
}

@Composable
private fun Frame(title: String, line: String, onSky: Boolean, buttons: @Composable ColumnScope.() -> Unit, body: @Composable ColumnScope.() -> Unit) {
    val words = @Composable {
        Column(Modifier.padding(start = 22.dp, top = 6.dp, end = 22.dp, bottom = 14.dp)) {
            Text(title, Modifier.semantics { heading() }, style = Type.question, color = colors.text)
            Text(line, Modifier.padding(top = 2.dp), style = Type.emptyHint, color = colors.text)
        }
    }
    Column(Modifier.fillMaxSize().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = PAGE_MAX).weight(1f).fillMaxWidth()) {
            if (onSky) OnSky(words) else words()
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 22.dp, top = 8.dp, end = 22.dp, bottom = 16.dp), content = body)
        }
        Column(Modifier.widthIn(max = PAGE_MAX).fillMaxWidth().padding(start = 22.dp, end = 22.dp, bottom = 12.dp), content = buttons)
    }
}

@Composable
private fun Courses(model: TrialModel, state: EntryState, onSky: Boolean) = Frame(
    EntryTexts.COURSES, state.coursesLine, onSky,
    buttons = { EmberButton(state.coursesButton, Modifier.fillMaxWidth(), enabled = state.canGoOn) { model.entry.next() } },
) {
    val now = rememberPageClock(running = true, lives = false)
    state.courses.forEachIndexed { i, course -> CourseRow(course, Modifier.arrives { EntryMotion.rise(i.coerceAtMost(8), now()) }) { model.entry.toggleCourse(course.id) } }
    if (state.older.isNotEmpty()) YouSection(EntryTexts.OLDER, Modifier.padding(bottom = 6.dp), top = 18.dp)
    state.older.forEach { course -> CourseRow(course, Modifier) { model.entry.toggleCourse(course.id) } }
}

@Composable
private fun CourseRow(course: EntryCourse, modifier: Modifier, onToggle: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).toggleable(course.chosen, role = Role.Checkbox) { onToggle() }.heightIn(min = 64.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CourseTile(course.initials, course.color)
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            NameText(course.name, style = Type.row, color = colors.text, maxLines = 2)
            if (course.line.isNotEmpty()) Text(course.line, style = Type.caption, color = colors.muted)
        }
        Tick(course.chosen)
    }
}

@Composable
private fun Nickname(model: TrialModel, onSky: Boolean) {
    val you by model.you.state.collectAsState()
    var name by rememberSaveable { mutableStateOf(you.settings.nickname) }
    val focus = LocalFocusManager.current
    Frame(
        EntryTexts.NICKNAME, EntryTexts.nicknameLine(thisPhone()), onSky,
        buttons = {
            EmberButton(EntryTexts.NEXT, Modifier.fillMaxWidth()) {
                focus.clearFocus()
                model.you.saveProfile(name, you.settings.year)
                model.entry.next()
            }
            PlainButton(EntryTexts.SKIP, Modifier.padding(top = 6.dp)) {
                focus.clearFocus()
                model.entry.skip()
            }
        },
    ) {
        Labelled(YouTexts.NAME, Modifier.padding(top = 8.dp)) {
            LineField(name, YouTexts.NAME, you.name, KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done)) { name = it.take(YouStore.MOST_NAME) }
        }
    }
}

/** Every tap counts at once, in the sample, on this page and everywhere after it. */
@Composable
private fun Letters(model: TrialModel, onSky: Boolean) {
    val you by model.you.state.collectAsState()
    Frame(
        EntryTexts.LETTERS, EntryTexts.LETTERS_LINE, onSky,
        buttons = { EmberButton(EntryTexts.NEXT, Modifier.fillMaxWidth()) { model.entry.next() } },
    ) { Column(Modifier.padding(top = 8.dp)) { TextSizeChoice(you, model.you, colors.card) } }
}

@Composable
private fun Reminding(model: TrialModel, wide: Boolean, onSky: Boolean) {
    val you by model.you.state.collectAsState()
    val now = rememberPageClock(running = true, lives = false)
    var watch by rememberSaveable { mutableStateOf(false) }
    Frame(
        EntryTexts.REMINDERS, EntryTexts.REMINDERS_LINE, onSky,
        buttons = {
            val ask = rememberNoticeAsk { model.entry.next() }
            EmberButton(EntryTexts.ALLOW, Modifier.fillMaxWidth()) {
                model.you.remind(true)
                ask()
            }
            PlainButton(EntryTexts.LATER, Modifier.padding(top = 6.dp)) { model.entry.skip() }
        },
    ) {
        NoticeCard(EntryTexts.example.title, EntryTexts.example.line, R.drawable.reminder_glass, colors.card, Modifier.fillMaxWidth().arrives { EntryMotion.notice(0, now()) })
        YouSection(EntryTexts.BEFORE)
        StageChips(you.settings.reminders.stages, model.you::toggleStage)
        Box(Modifier.padding(top = 14.dp)) { SwitchLine(YouTexts.WATCH, you.watchLine, you.settings.watch, { watch = true }, model.you::watch) }
    }
    if (watch) {
        SuloSheet(YouTexts.WATCH, wide, { watch = false }) { leave ->
            Points(YouTexts.watchPoints(thisPhone()))
            EmberButton(YouTexts.GOT_IT, Modifier.padding(top = 20.dp, bottom = 14.dp).fillMaxWidth()) { leave {} }
        }
    }
}
