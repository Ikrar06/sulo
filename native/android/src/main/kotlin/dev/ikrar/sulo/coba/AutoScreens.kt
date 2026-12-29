package dev.ikrar.sulo.coba

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ikrar.sulo.shared.Account
import dev.ikrar.sulo.shared.AutoProblem
import dev.ikrar.sulo.shared.AutoStands
import dev.ikrar.sulo.shared.AutoState
import dev.ikrar.sulo.shared.AutoStep
import dev.ikrar.sulo.shared.AutoStore
import dev.ikrar.sulo.shared.AutoTexts
import dev.ikrar.sulo.shared.EntryMotion
import kotlinx.coroutines.delay

private const val RISE_MS = 340

/** A tablet has the form in a window, as its other forms. */
private fun AutoStep.isPage(wide: Boolean) = this != AutoStep.NONE && this != AutoStep.WAY && this != AutoStep.WHICH && !(wide && this == AutoStep.FORM)

/** "Masuk otomatis" lies over the pages. */
fun AutoState.covers(wide: Boolean): Boolean = step.isPage(wide)

/** Everything of "Masuk otomatis" that stands over whichever page is open. */
@Composable
fun AutoLayer(model: TrialModel, wide: Boolean) {
    val auto = model.auto
    val state by auto.state.collectAsState()
    // What is drawn while the page leaves.
    val shown = remember { arrayOf(state) }.also { if (state.step.isPage(wide)) it[0] = state }[0]
    val slide = tween<IntOffset>(RISE_MS, easing = FastOutSlowInEasing)
    AnimatedVisibility(state.step.isPage(wide), enter = slideInVertically(slide) { it }, exit = slideOutVertically(slide) { it }) {
        BackHandler(onBack = auto::close)
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures {} }.background(colors.page)) {
            AnimatedContent(shown.step == AutoStep.FORM, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) }, label = "auto") { isForm ->
                if (isForm) AutoForm(shown, auto) else AutoSky(shown, auto, wide)
            }
        }
    }
    when (state.step) {
        AutoStep.WAY -> WaySheet(state.account, model, wide)
        AutoStep.WHICH -> WhichSheet(auto, wide)
        AutoStep.FORM -> if (wide) SuloSheet(AutoTexts.formTitle(state.account), wide = true, auto::close) { FormBody(state, auto) }
        else -> Unit
    }
    model.turningOff?.let { account -> key(account) { OffSheet(account, state, model, wide) } }
}

// The pages under the whole sky

@Composable
private fun AutoSky(state: AutoState, auto: AutoStore, wide: Boolean) {
    val step = state.step
    val account = state.account
    Sky(if (wide) SkyShape.WIDE else SkyShape.FULL, Modifier.fillMaxSize())
    StatusBarInk(onSky = true)
    // Each of them begins its own way.
    key(step) {
        val now = rememberPageClock(running = true, lives = true)
        val isSad = step == AutoStep.AWAY || step == AutoStep.ODD
        SkyPage(
            wide,
            picture = {
                if (step == AutoStep.OFFER) {
                    OfferPicture(now)
                } else {
                    Box(Modifier.padding(top = 26.dp)) {
                        LiveSulo(0.98f) { if (isSad) EntryMotion.sad(now()) else if (step == AutoStep.ON) EntryMotion.ready(now()) else EntryMotion.sulo(now()) }
                    }
                }
            },
            title = {
                Box(Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                    when (step) {
                        AutoStep.OFFER -> SkyTitle(AutoTexts.OFFER, AutoTexts.OFFER_LINE, inOneLine = true)
                        AutoStep.ON -> SkyTitle(AutoTexts.ON, "")
                        AutoStep.AWAY -> SkyTitle(AutoTexts.away(account), AutoTexts.AWAY_LINE, inOneLine = true)
                        AutoStep.ODD -> SkyTitle(AutoTexts.ODD, AutoTexts.oddLine(account))
                        else -> SkyTitle(AutoTexts.TRYING, "")
                    }
                }
            },
            buttons = {
                when (step) {
                    AutoStep.OFFER -> Two(AutoTexts.TURN_ON, { auto.open(account) }, AutoTexts.LATER, auto::close)
                    AutoStep.ON -> EmberButton(AutoTexts.DONE, Modifier.fillMaxWidth(), onClick = auto::close)
                    AutoStep.AWAY, AutoStep.ODD -> Two(AutoTexts.AGAIN, auto::again, AutoTexts.LATER, auto::close)
                    else -> PlainButton(AutoTexts.CANCEL, onClick = auto::close)
                }
            },
        ) {
            when (step) {
                AutoStep.OFFER -> Column(Modifier.padding(top = 30.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                    Reason(Icons.lock, AutoTexts.lockedHere(thisPhone()))
                    Reason(Icons.received, AutoTexts.sentOnlyTo(account))
                }
                AutoStep.ON -> StandsCard(account, AutoTexts.ON_LINE) { DayTick(28) }
                AutoStep.TRYING -> StandsCard(account, AutoTexts.TRYING_LINE) { CircularProgressIndicator(Modifier.size(20.dp), color = colors.text, strokeWidth = 2.5.dp, trackColor = Color.Transparent) }
                else -> Unit
            }
        }
    }
}

@Composable
private fun Two(first: String, onFirst: () -> Unit, second: String, onSecond: () -> Unit) {
    EmberButton(first, Modifier.fillMaxWidth(), onClick = onFirst)
    PlainButton(second, Modifier.padding(top = 6.dp), onClick = onSecond)
}

@Composable
private fun Reason(icon: ImageVector, text: String) {
    Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, Modifier.size(20.dp), tint = colors.link)
        Text(text, Modifier.weight(1f), style = Type.point, color = colors.text)
    }
}

/** Sulo looks out from behind what stays open all week. */
@Composable
private fun OfferPicture(now: () -> Double) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // The card lets the sky through, but not Sulo: it is drawn down to the edge of the card and no further.
        LiveSulo(0.8f, Modifier.drawWithContent { clipRect(-size.width, -size.height, 2 * size.width) { this@drawWithContent.drawContent() } }.offset(y = 16.dp)) { EntryMotion.sulo(now()) }
        Column(Modifier.fillMaxWidth().clip(CardGlass).background(colors.page.copy(alpha = 0.86f)).padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                AccountTile(Account.NEOSIA)
                Column(Modifier.weight(1f)) {
                    Text(Account.NEOSIA.title, style = Type.cardTitle, color = colors.text)
                    Text(AutoTexts.OFFER_GIVES, style = Type.caption, color = colors.cardHint, maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = Type.caption.fontSize))
                }
                ConnectedMark()
            }
            Row(Modifier.fillMaxWidth()) {
                AutoTexts.days.forEach { day ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        GrowsAtMost(1.1f) { Text(day, style = Type.dayName, color = colors.cardHint, maxLines = 1) }
                        DayTick(28)
                    }
                }
            }
        }
    }
}

private val CardGlass = RoundedCornerShape(26.dp)

@Composable
private fun DayTick(size: Int) {
    Box(Modifier.size(size.dp).background(colors.goodGround, CircleShape), contentAlignment = Alignment.Center) {
        Icon(Icons.check, contentDescription = null, Modifier.size(14.dp), tint = colors.goodInk)
    }
}

@Composable
private fun StandsCard(account: Account, line: String, end: @Composable () -> Unit) {
    Row(
        Modifier.padding(top = 28.dp).fillMaxWidth().clip(CardGlass).background(colors.softGlass).heightIn(min = 72.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AccountTile(account)
        Column(Modifier.weight(1f)) {
            Text(account.title, style = Type.cardTitle, color = colors.text)
            Text(line, style = Type.caption, color = colors.cardHint)
        }
        end()
    }
}

// The form

/** The password lives in this page alone until it is sent, and is not written down when Android puts Sulo to rest. */
@Composable
private fun FormBody(state: AutoState, auto: AutoStore) {
    val account = state.account
    var name by rememberSaveable(account) { mutableStateOf(state.username) }
    var password by remember(account) { mutableStateOf("") }
    var isWrong by remember(state.problem) { mutableStateOf(state.problem != AutoProblem.NONE) }
    Column {
        Text(AutoTexts.formLine(account, state.neosiaRefused), style = Type.emptyHint, color = colors.text)
        SignInFields(name, password, isWrong, onName = { name = it }, onPassword = {
            password = it
            isWrong = false
        }) { auto.save(name, password) }
        val words = if (isWrong) AutoTexts.problem(account, state.problem) else AutoTexts.risk(thisPhone())
        Row(Modifier.padding(top = 14.dp).semantics { liveRegion = LiveRegionMode.Polite }, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(if (isWrong) Icons.info else Icons.lock, contentDescription = null, Modifier.size(18.dp), tint = if (isWrong) colors.late else colors.muted)
            Text(words, Modifier.weight(1f), style = Type.caption, color = if (isWrong) colors.late else colors.muted)
        }
        EmberButton(AutoTexts.SAVE, Modifier.padding(top = 20.dp).fillMaxWidth(), enabled = name.isNotBlank() && password.isNotEmpty()) { auto.save(name, password) }
    }
}

@Composable
private fun AutoForm(state: AutoState, auto: AutoStore) {
    StatusBarInk(onSky = true)
    HeadPage(AutoTexts.formTitle(state.account), auto::close) {
        Text(AutoTexts.formTitle(state.account), Modifier.padding(bottom = 4.dp).semantics { heading() }, style = Type.youName, color = colors.text)
        FormBody(state, auto)
    }
}

// The sheets

@Composable
private fun WaySheet(account: Account, model: TrialModel, wide: Boolean) {
    var isAuto by rememberSaveable { mutableStateOf(true) }
    ChoiceSheet(
        AutoTexts.again(account), "", AutoTexts.GO_ON, wide, isAuto, { isAuto = it },
        first = { Choosable(AutoTexts.TITLE, AutoTexts.AUTO_LINE, isAuto, it) { AccountTile(account) } },
        second = { Choosable(AutoTexts.ONCE, AutoTexts.onceLine(account), !isAuto, it) { AccountTile(account) } },
        onClose = model.auto::close,
    ) {
        if (isAuto) {
            model.auto.open(account)
        } else {
            model.auto.close()
            model.entry.openSignIn(account)
        }
    }
}

@Composable
private fun WhichSheet(auto: AutoStore, wide: Boolean) {
    var isNeosias by rememberSaveable { mutableStateOf(true) }
    ChoiceSheet(
        AutoTexts.WHICH, AutoTexts.WHICH_LINE, AutoTexts.TURN_ON, wide, isNeosias, { isNeosias = it },
        first = { Choosable(AutoTexts.WITH_NEOSIA, AutoTexts.WITH_NEOSIA_LINE, isNeosias, it) { AccountTile(Account.NEOSIA) } },
        second = { Choosable(AutoTexts.WITH_OWN, AutoTexts.WITH_OWN_LINE, !isNeosias, it) { AccountTile(Account.SIPAKAMASE) } },
        onClose = auto::close,
    ) { auto.which(isNeosias) }
}

@Composable
private fun ChoiceSheet(
    title: String, line: String, button: String, wide: Boolean, isFirst: Boolean, onChoose: (Boolean) -> Unit,
    first: @Composable (() -> Unit) -> Unit, second: @Composable (() -> Unit) -> Unit, onClose: () -> Unit, onDone: () -> Unit,
) {
    // The button closes the sheet too, and that must not count as "Nanti saja".
    val goesOn = remember { booleanArrayOf(false) }
    SuloSheet(title, wide, { if (!goesOn[0]) onClose() }) { leave ->
        if (line.isNotEmpty()) YouWords(line, Modifier.padding(bottom = 16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            first { onChoose(true) }
            second { onChoose(false) }
        }
        EmberButton(button, Modifier.padding(top = 18.dp).fillMaxWidth()) {
            goesOn[0] = true
            leave(onDone)
        }
        PlainButton(AutoTexts.LATER, Modifier.padding(top = 6.dp)) { leave {} }
    }
}

private val ChoiceShape = RoundedCornerShape(20.dp)

@Composable
private fun Choosable(title: String, line: String, on: Boolean, onChoose: () -> Unit, picture: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(ChoiceShape).background(if (on) colors.rowChosen else colors.sheetCard)
            .border(if (on) 2.dp else 0.dp, if (on) colors.tick else Color.Transparent, ChoiceShape)
            .selectable(on, role = Role.RadioButton, onClick = onChoose).heightIn(min = 70.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        picture()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = Type.row, color = colors.text)
            Text(line, style = Type.caption, color = colors.muted)
        }
        Radio(on)
    }
}

@Composable
private fun OffSheet(account: Account, state: AutoState, model: TrialModel, wide: Boolean) {
    val borrows = account == Account.SIPAKAMASE && state.takesSipakamase
    val line = if (borrows) AutoTexts.offNeosiasLine() else AutoTexts.offLine(account, thisPhone(), takesSipakamase = account == Account.NEOSIA && state.takesSipakamase)
    SuloSheet(AutoTexts.OFF_ASK, wide, { model.turningOff = null }) { leave ->
        YouWords(line)
        EraseButton(AutoTexts.TURN_OFF) { leave { model.auto.turnOff(account) } }
        PlainButton(AutoTexts.CANCEL, Modifier.padding(top = 6.dp)) { leave {} }
    }
}

// In "Kamu"

/** The page behind "Kunci dan privasi". */
@Composable
fun AutoPage(calls: YouCalls) {
    val state by calls.model.auto.state.collectAsState()
    val rows = state.rows.filter { it.isShown }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(colors.card).padding(horizontal = 14.dp, vertical = 4.dp)) {
        rows.forEachIndexed { i, row ->
            if (i > 0) Spacer(Modifier.padding(start = 55.dp).fillMaxWidth().height(1.dp).background(colors.muted.copy(alpha = 0.18f)))
            Row(Modifier.fillMaxWidth().switchRow(row.on) { calls.model.switchAuto(row.account, it) }.heightIn(min = 66.dp).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically) {
                AccountTile(row.account)
                Column(Modifier.weight(1f)) {
                    Text(row.account.title, style = Type.row, color = colors.text)
                    Text(row.line, style = Type.caption, color = colors.muted)
                }
                SwitchFace(row.on)
            }
        }
    }
    YouWords(AutoTexts.pageLine(thisPhone()), Modifier.padding(top = 14.dp))
    if (rows.any { it.stands != AutoStands.OFF }) RedLine(AutoTexts.ERASE_ALL) { calls.ask(YouSheet.ERASE_PASSWORDS) }
    AutoNotice(calls.model.auto, state)
}

/** A password that could not be deleted is said, and stays on the list to be tapped once more. */
@Composable
private fun AutoNotice(auto: AutoStore, state: AutoState) {
    if (state.notice.isEmpty()) return
    Text(state.notice, Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Assertive }, style = Type.caption, color = colors.late, textAlign = TextAlign.Start)
    LaunchedEffect(state.notice) {
        delay(6_000)
        auto.noticeRead()
    }
}

/** The switch on one account's own page. */
@Composable
fun AutoLines(account: Account, calls: YouCalls) {
    val state by calls.model.auto.state.collectAsState()
    val row = state.row(account)
    if (!row.isShown) return
    SwitchLine(AutoTexts.TITLE, row.line, row.on) { calls.model.switchAuto(account, it) }
    if (row.canChange) ValueRow(AutoTexts.CHANGE, "") { calls.model.auto.open(account) }
    AutoNotice(calls.model.auto, state)
}

/** On "Hari ini": a password was refused and is gone. */
@Composable
fun AutoCard(auto: AutoStore, modifier: Modifier) {
    val state by auto.state.collectAsState()
    val row = state.rows.firstOrNull { it.isAllowed && it.stands == AutoStands.REFUSED } ?: return
    StatusCard(AutoTexts.needsPassword(row.account), AutoTexts.WAS_ERASED, AutoTexts.FILL_IN, ember = true, modifier) { auto.open(row.account) }
}
