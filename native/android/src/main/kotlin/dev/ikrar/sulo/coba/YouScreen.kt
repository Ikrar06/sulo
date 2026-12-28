package dev.ikrar.sulo.coba

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.Account
import dev.ikrar.sulo.shared.AccountRow
import dev.ikrar.sulo.shared.AccountStatus
import dev.ikrar.sulo.shared.LanguageChoice
import dev.ikrar.sulo.shared.ThemeChoice
import dev.ikrar.sulo.shared.YouState
import dev.ikrar.sulo.shared.YouTexts

/** The pages behind "Kamu". */
enum class YouPage { REMINDERS, LOCK, SEND, CAMPUS, MORE, HELP, ABOUT, PRIVACY, SIKOLA, NEOSIA, SIPAKAMASE, AUTO }

fun pageOf(account: Account) = when (account) {
    Account.SIKOLA -> YouPage.SIKOLA
    Account.NEOSIA -> YouPage.NEOSIA
    Account.SIPAKAMASE -> YouPage.SIPAKAMASE
}

/** What a row or a button does, the same on every one of these pages. */
class YouCalls(val model: TrialModel, val wide: Boolean, val ask: (YouSheet) -> Unit, val missing: (String) -> Unit) {
    val store = model.you

    fun open(page: YouPage) = if (wide) model.showYouPage(page) else model.openYouPage(page)

    /** The card's button of an account: SIKOLA is read right here, the others need their own page. */
    fun press(row: AccountRow) = when {
        row.status == AccountStatus.CONNECTED && (row.account == Account.SIKOLA || model.auto.current().row(row.account).on) -> store.refresh()
        else -> model.signIn(row.account)
    }
}

/** The sheets of these pages stand here, so each page only has to name one. */
@Composable
private fun WithSheets(model: TrialModel, wide: Boolean, missing: (String) -> Unit, content: @Composable (YouCalls) -> Unit) {
    var sheet by rememberSaveable { mutableStateOf<YouSheet?>(null) }
    val calls = YouCalls(model, wide, { sheet = it }, missing)
    content(calls)
    sheet?.let { open -> key(open) { YouSheetOf(open, calls) { if (sheet == open) sheet = null } } }
}

@Composable
fun YouScreen(model: TrialModel, missing: (String) -> Unit) = WithSheets(model, wide = false, missing) { calls ->
    val state by model.you.state.collectAsState()
    Box(Modifier.fillMaxSize()) {
        UnderTallSky(
            // The sheet starts at 224 as drawn.
            least = 211.dp,
            edge = 0.dp,
            bar = { covered -> PageBar(state.name, "", covered, model::back, onMore = null) },
            head = { YouHead(state, calls) },
        ) { YouRows(state, calls, edge = 22.dp, chosen = null) }
        Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(20.dp)) { NoticeBar(state.notice, canUndo = false, onUndo = {}) }
    }
}

@Composable
private fun YouHead(state: YouState, calls: YouCalls, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(15.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(66.dp)
                .shade(CircleShape, Fixed.avatarShade, 0.6f, 12.dp, 24.dp, (-10).dp)
                .shade(CircleShape, Color.White, 0.75f, 0.dp, 0.dp, 2.dp)
                .clip(CircleShape)
                .background(Fixed.avatar)
                .topLight(CircleShape, 0.45f, 1.5.dp)
                .clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) { GrowsAtMost(1.15f) { Text(state.initial, style = Type.pageTitle, color = Color.White) } }
        Column(Modifier.weight(1f)) {
            NameText(state.name, Modifier.semantics { heading() }, style = Type.youName, color = colors.text, maxLines = 1)
            if (state.updated.isNotEmpty()) Text(state.updated, style = Type.point, color = colors.text)
        }
        GlassButton(Icons.edit, YouTexts.EDIT) { calls.ask(YouSheet.PROFILE) }
    }
}

/** On a tablet the settings come before the looks, so the row of the open page is in sight. */
@Composable
private fun YouRows(state: YouState, calls: YouCalls, edge: Dp, chosen: YouPage?) {
    val inside = Modifier.padding(horizontal = edge)
    YouSection(YouTexts.ACCOUNTS, inside, top = 0.dp)
    state.accounts.forEach { row ->
        val page = pageOf(row.account)
        PictureRow(row.account.title, row.line, edge, chosen == page, end = { ConnectedMark() }, button = accountButton(row, calls), below = true, onClick = { calls.open(page) }) { AccountTile(row.account) }
    }
    if (chosen == null) {
        Looks(state, calls, inside)
        Pages(state, calls, edge, null)
    } else {
        Pages(state, calls, edge, chosen)
        Looks(state, calls, inside)
    }
    YouSection(YouTexts.HELP_SECTION, inside)
    val context = LocalContext.current
    PictureRow(YouTexts.HELP, "", edge, chosen == YouPage.HELP, onClick = { calls.open(YouPage.HELP) }) { GlassPicture(R.drawable.help_glass) }
    PictureRow(YouTexts.FEEDBACK, "", edge, onClick = { context.openInBrowser(YouTexts.LINK_FEEDBACK) }) { GlassPicture(R.drawable.feedback_glass) }
    PictureRow(YouTexts.ABOUT, YouTexts.VERSION_LINE, edge, chosen == YouPage.ABOUT || chosen == YouPage.PRIVACY, onClick = { calls.open(YouPage.ABOUT) }) {
        Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) { SuloTile() }
    }
    SoftButton(YouTexts.LEAVE, inside.padding(top = 14.dp).fillMaxWidth(), ink = colors.late, height = 52.dp) { calls.ask(YouSheet.LEAVE) }
    Text(YouTexts.UNOFFICIAL, inside.padding(top = 12.dp, bottom = 8.dp).fillMaxWidth(), style = Type.note, color = colors.muted, textAlign = TextAlign.Center)
}

/** Null: nothing to do about it, so it only says that it is connected. */
private fun accountButton(row: AccountRow, calls: YouCalls): (@Composable () -> Unit)? = when {
    row.button.isEmpty() -> null
    row.status == AccountStatus.ENDED -> { { EmberButton(row.button, height = 42.dp) { calls.press(row) } } }
    else -> { { SoftButton(row.button, height = 42.dp) { calls.press(row) } } }
}

@Composable
private fun Looks(state: YouState, calls: YouCalls, inside: Modifier) {
    YouSection(YouTexts.LOOK, inside)
    ChoiceTabs(ThemeChoice.entries, state.settings.theme, inside, calls.store::theme)
    ValueRow(YouTexts.TEXT_SIZE, state.settings.textSize.label, inside.padding(top = 8.dp)) { calls.ask(YouSheet.TEXT_SIZE) }
    YouSection(YouTexts.LANGUAGE, inside, top = 18.dp)
    ChoiceTabs(LanguageChoice.entries, state.settings.language, inside) {
        if (it == LanguageChoice.ENGLISH) calls.missing("Bahasa Inggris") else calls.store.language(it)
    }
}

@Composable
private fun Pages(state: YouState, calls: YouCalls, edge: Dp, chosen: YouPage?) {
    YouSection(YouTexts.SETTINGS, Modifier.padding(horizontal = edge).padding(bottom = if (chosen == null) 0.dp else 6.dp))
    @Composable
    fun row(page: YouPage, title: String, line: String, art: Int) =
        PictureRow(title, line, edge, chosen == page, onClick = { calls.open(page) }) { GlassPicture(art) }
    row(YouPage.REMINDERS, YouTexts.REMINDERS, state.remindersLine, R.drawable.reminder_glass)
    row(YouPage.LOCK, YouTexts.LOCK, state.lockLine, R.drawable.lock_glass)
    row(YouPage.SEND, YouTexts.SEND, YouTexts.SEND_LINE, R.drawable.send_glass)
    row(YouPage.CAMPUS, YouTexts.CAMPUS, YouTexts.CAMPUS_LINE, R.drawable.calendar_glass)
    row(YouPage.MORE, YouTexts.MORE, YouTexts.MORE_LINE, R.drawable.settings_glass)
}

@Composable
fun YouPageScreen(model: TrialModel, page: YouPage, missing: (String) -> Unit) = WithSheets(model, wide = false, missing) { calls ->
    HeadPage(titleOf(page), model::back) { YouPageOf(page, calls) }
}

/** Tablet: everything one can open at the left, the open page beside it. */
@Composable
fun RowScope.YouSpace(model: TrialModel, listWidth: Dp, missing: (String) -> Unit) = WithSheets(model, wide = true, missing) { calls ->
    val state by model.you.state.collectAsState()
    val chosen = model.youPage ?: YouPage.REMINDERS
    BackHandler(onBack = model::closeYou)
    TwoSheets(
        listWidth,
        title = { Box(Modifier.padding(start = 12.dp, end = 4.dp).heightIn(min = 70.dp), contentAlignment = Alignment.Center) { YouHead(state, calls) } },
        list = {
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 28.dp, bottom = 16.dp)) { YouRows(state, calls, edge = 24.dp, chosen) }
                Box(Modifier.align(Alignment.BottomCenter).padding(20.dp)) { NoticeBar(state.notice, canUndo = false, onUndo = {}) }
            }
        },
        // Each page starts at its own top.
        page = { key(chosen) { SidePage { YouPageOf(chosen, calls) } } },
    )
}
