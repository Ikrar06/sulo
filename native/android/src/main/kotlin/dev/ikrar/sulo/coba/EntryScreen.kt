package dev.ikrar.sulo.coba

import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.TextAutoSize
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.Account
import dev.ikrar.sulo.shared.EntryAccount
import dev.ikrar.sulo.shared.CelebrationCue
import dev.ikrar.sulo.shared.EntryMotion
import dev.ikrar.sulo.shared.EntryPart
import dev.ikrar.sulo.shared.EntryState
import dev.ikrar.sulo.shared.EntryStep
import dev.ikrar.sulo.shared.EntryTexts
import dev.ikrar.sulo.shared.PartStands
import dev.ikrar.sulo.shared.ReadPart
import dev.ikrar.sulo.shared.YouTexts

/** The pages of the way in, in the order they are drawn aside. The questions share one, so their bar stays where it is. */
private enum class Stage { INTRODUCTION, ACCOUNTS, PREPARING, QUESTIONS, READY }

private fun stageOf(step: EntryStep) = when (step) {
    EntryStep.OPENING, EntryStep.DEADLINES, EntryStep.REMINDED, EntryStep.YOURS -> Stage.INTRODUCTION
    EntryStep.ACCOUNTS -> Stage.ACCOUNTS
    EntryStep.PREPARING -> Stage.PREPARING
    EntryStep.READY, EntryStep.FINISHED -> Stage.READY
    else -> Stage.QUESTIONS
}

private const val SLIDE_MS = 340

/** From the opening to "Semua siap", over one sky that stays while the pages go by. */
@Composable
fun EntryScreen(model: TrialModel, wide: Boolean, skyReady: Boolean) {
    val entry = model.entry
    val state by entry.state.collectAsState()
    BackHandler(state.canBack) { entry.back() }
    val mood = LocalMood.current
    val film = model.opening
    Box(Modifier.fillMaxSize().background(colorResource(R.color.opening))) {
        if (skyReady) SkyClimb(wayOf(mood, wide), { if (film.film.brief || film.over) STANDS else film.film.climb(film.ms) }, shown = { 1.0 }, glints = false)
        AnimatedContent(
            stageOf(state.step),
            transitionSpec = {
                val on = if (targetState > initialState) 1 else -1
                val slide = tween<androidx.compose.ui.unit.IntOffset>(SLIDE_MS, easing = FastOutSlowInEasing)
                (slideInHorizontally(slide) { on * it } + fadeIn(tween(SLIDE_MS))) togetherWith (slideOutHorizontally(slide) { -on * it / 3 } + fadeOut(tween(SLIDE_MS / 2)))
            },
            label = "way in",
        ) { stage ->
            when (stage) {
                Stage.INTRODUCTION -> Box(Modifier.fillMaxSize()) { Introduction(entry, state.page, wide, playing = state.step != EntryStep.OPENING) }
                Stage.ACCOUNTS -> Accounts(model, state, wide)
                Stage.PREPARING -> Preparing(model, state, wide)
                Stage.QUESTIONS -> Questions(model, state, wide)
                Stage.READY -> Ready(model, state, wide)
            }
        }
    }
}

/** The sky has long come down. */
private const val STANDS = 1e6

/**
 * A picture and a title, what there is to read or press, and buttons that keep to the lower edge while there is room.
 * On a tablet the picture has its own half.
 */
@Composable
fun SkyPage(wide: Boolean, picture: @Composable () -> Unit, title: @Composable () -> Unit, buttons: @Composable ColumnScope.() -> Unit, body: @Composable ColumnScope.() -> Unit) = OnSky {
    if (wide) {
        Row(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            Grown(1.2f, Modifier.weight(1f)) {
                Column(Modifier.widthIn(max = 380.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    picture()
                    title()
                }
            }
            Grown(1.2f, Modifier.weight(1f)) {
                Column(Modifier.widthIn(max = 354.dp).verticalScroll(rememberScrollState()).padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    body()
                    Spacer(Modifier.size(24.dp))
                    buttons()
                }
            }
        }
    } else {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 440.dp).fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(start = 22.dp, top = 28.dp, end = 22.dp, bottom = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    picture()
                    title()
                    body()
                }
                Column(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, content = buttons)
            }
        }
    }
}

@Composable
fun SkyTitle(title: String, line: String, modifier: Modifier = Modifier, inOneLine: Boolean = false) {
    Column(modifier.fillMaxWidth().padding(top = 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // A name in it is not left alone on a second line.
        if (inOneLine) Text(title, Modifier.semantics { heading() }, style = Type.accounts, color = colors.text, maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = Type.accounts.fontSize))
        else Text(title, Modifier.semantics { heading() }, style = Type.accounts, color = colors.text, textAlign = TextAlign.Center)
        if (line.isNotEmpty()) Text(line, style = Type.courseLine, color = colors.text, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Accounts(model: TrialModel, state: EntryState, wide: Boolean) {
    val now = rememberPageClock(running = true, lives = true)
    var safety by rememberSaveable { mutableStateOf(false) }
    StatusBarInk(onSky = true)
    SkyPage(
        wide,
        picture = {
            LiveSulo(0.575f) { EntryMotion.sulo(now()) }
        },
        title = { SkyTitle(EntryTexts.ACCOUNTS, EntryTexts.ACCOUNTS_LINE, Modifier.arrives { EntryMotion.rise(0, now()) }) },
        buttons = {
            // Only when there is something to go on to: before that the way on is "Masuk".
            if (state.signedIn) EmberButton(EntryTexts.NEXT, Modifier.fillMaxWidth()) { model.entry.next() }
            PlainButton(EntryTexts.WHY_SAFE) { safety = true }
        },
    ) {
        Column(Modifier.padding(top = 28.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            state.accounts.forEachIndexed { i, account ->
                AccountCard(account, Modifier.arrives { EntryMotion.rise(2 + i, now()) }) { model.entry.openSignIn(account.account) }
            }
        }
        Row(Modifier.padding(top = 18.dp).fillMaxWidth().arrives { EntryMotion.rise(5, now()) }, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(if (state.note.isEmpty()) Icons.lock else Icons.info, contentDescription = null, Modifier.size(20.dp), tint = colors.text)
            Text(state.note.ifEmpty { EntryTexts.OFFICIAL }, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, style = Type.emptyHint, color = colors.text)
        }
    }
    if (safety) SafetySheet(wide) { safety = false }
}

@Composable
private fun AccountCard(account: EntryAccount, modifier: Modifier, onConnect: () -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    Row(
        modifier.fillMaxWidth().clip(shape).background(colors.softGlass).heightIn(min = 72.dp).padding(start = 14.dp, end = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AccountTile(account.account)
        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
            // One word: smaller rather than broken in two.
            Text(account.account.title, style = Type.cardTitle, color = colors.text, maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = Type.cardTitle.fontSize))
            Text(account.line, style = Type.caption, color = colors.cardHint)
        }
        when {
            account.button.isEmpty() -> ConnectedMark()
            account.optional -> Text(EntryTexts.OPTIONAL, style = Type.timeDone, color = colors.cardHint)
            else -> SmallButton(account.button, ember = account.account == Account.SIKOLA, onClick = onConnect)
        }
    }
}

@Composable
private fun SafetySheet(wide: Boolean, onClose: () -> Unit) {
    var policy by rememberSaveable { mutableStateOf(false) }
    if (policy) {
        SuloSheet(YouTexts.POLICY, wide, onClose) { leave ->
            Privacy()
            SoftButton(EntryTexts.CLOSE, Modifier.padding(top = 20.dp).fillMaxWidth(), ground = colors.sheetCard) { leave {} }
        }
    } else {
        var next by remember { mutableStateOf(false) }
        SuloSheet(EntryTexts.WHY_SAFE, wide, { if (next) policy = true else onClose() }) { leave ->
            Points(EntryTexts.safe(thisPhone()))
            EmberButton(EntryTexts.GOT_IT, Modifier.padding(top = 20.dp).fillMaxWidth()) { leave {} }
            PlainButton(EntryTexts.READ_POLICY, Modifier.padding(top = 6.dp)) {
                next = true
                leave {}
            }
        }
    }
}

@Composable
private fun Preparing(model: TrialModel, state: EntryState, wide: Boolean) {
    val now = rememberPageClock(running = true, lives = true)
    val failed = state.failed
    StatusBarInk(onSky = true)
    // From when it went wrong, so that Sulo hangs its head then and not at once.
    var sadFrom by remember { mutableStateOf(0.0) }
    LaunchedEffect(failed) { sadFrom = now() }
    SkyPage(
        wide,
        picture = {
            Box(Modifier.padding(top = 26.dp)) {
                LiveSulo(0.71f) { if (failed) EntryMotion.sad(now() - sadFrom) else EntryMotion.sulo(now()) }
            }
        },
        title = {
            Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                SkyTitle(if (failed) EntryTexts.FAILED else EntryTexts.PREPARING, if (failed) EntryTexts.FAILED_LINE else EntryTexts.PREPARING_LINE)
            }
        },
        buttons = {
            if (failed) {
                EmberButton(EntryTexts.AGAIN, Modifier.fillMaxWidth(), onClick = model.entry::again)
                PlainButton(EntryTexts.WITHOUT_DATA, Modifier.padding(top = 6.dp), onClick = model.entry::withoutData)
            }
        },
    ) {
        if (failed) return@SkyPage
        Column(Modifier.padding(top = 32.dp).fillMaxWidth().arrives { EntryMotion.rise(2, now()) }.clip(RoundedCornerShape(26.dp)).background(colors.softGlass).padding(horizontal = 16.dp, vertical = 10.dp)) {
            state.parts.forEach { PartRow(it) }
        }
    }
}

@Composable
private fun PartRow(part: EntryPart) {
    val art = when (part.part) {
        ReadPart.TASKS -> R.drawable.tasks_glass
        ReadPart.COURSES -> R.drawable.material_glass
        ReadPart.CALENDAR -> R.drawable.calendar_glass
        ReadPart.ATTENDANCE -> R.drawable.attendance_glass
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        GlassPicture(art)
        Column(Modifier.weight(1f)) {
            Text(part.title, style = Type.row, color = colors.text)
            Text(part.line, style = Type.caption, color = colors.cardHint)
        }
        AnimatedContent(part.stands, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, label = "part") { stands ->
            Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                when (stands) {
                    PartStands.DONE -> Tick(true)
                    PartStands.NOW -> CircularProgressIndicator(Modifier.size(20.dp), color = colors.text, strokeWidth = 2.5.dp, trackColor = Color.Transparent)
                    PartStands.LATER -> {}
                }
            }
        }
    }
}

/** 26 across: filled and ticked, or an empty ring. */
@Composable
fun Tick(on: Boolean) {
    Box(Modifier.size(26.dp).background(if (on) colors.tick else colors.ring, CircleShape), contentAlignment = Alignment.Center) {
        if (on) Icon(Icons.check, contentDescription = null, Modifier.size(16.dp), tint = Color.White) else Box(Modifier.size(22.dp).background(colors.page, CircleShape))
    }
}

@Composable
private fun Ready(model: TrialModel, state: EntryState, wide: Boolean) {
    val sound = rememberSound(ReadySounds)
    val now = rememberPageClock(running = true, lives = true, beat = EntryMotion.READY_LAND_MS to HapticFeedbackType.Confirm) {
        sound.play(CelebrationCue.LAND.file, EntryMotion.READY_VOLUME)
    }
    StatusBarInk(onSky = true)
    SkyPage(
        wide,
        picture = { Box(Modifier.padding(top = 40.dp)) { LiveSulo(0.98f) { EntryMotion.ready(now()) } } },
        title = { SkyTitle(state.readyTitle, "", Modifier.arrives { EntryMotion.rise(4, now()) }) },
        buttons = {
            Text(YouTexts.UNOFFICIAL, Modifier.padding(bottom = 14.dp), style = Type.caption, color = colors.text)
            EmberButton(EntryTexts.OPEN_SULO, Modifier.fillMaxWidth()) { model.entry.next() }
        },
    ) {
        Row(
            Modifier.padding(top = 24.dp).fillMaxWidth().arrives { EntryMotion.rise(6, now()) }.clip(RoundedCornerShape(24.dp)).background(colors.softGlass).heightIn(min = 74.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassPicture(R.drawable.tasks_glass)
            Column(Modifier.weight(1f)) {
                Text(state.readyHead, style = Type.row, color = colors.text)
                if (state.readyLine.isNotEmpty()) Text(state.readyLine, style = Type.caption, color = colors.cardHint)
            }
        }
    }
}
