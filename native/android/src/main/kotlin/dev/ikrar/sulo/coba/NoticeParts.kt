package dev.ikrar.sulo.coba

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.Account
import dev.ikrar.sulo.shared.NewThing
import dev.ikrar.sulo.shared.NoticeAct
import dev.ikrar.sulo.shared.NoticeButton
import dev.ikrar.sulo.shared.NoticeRow
import dev.ikrar.sulo.shared.NoticeStore
import dev.ikrar.sulo.shared.NoticeTexts
import dev.ikrar.sulo.shared.TodayIcon
import dev.ikrar.sulo.shared.UpdateGate
import dev.ikrar.sulo.shared.YouTexts

/** What any of these buttons does: the store's part first, then whatever leaves the page. */
fun TrialModel.press(button: NoticeButton, context: Context, wide: Boolean) {
    val link = notices.state.value.updateLink
    notices.press(button)
    when (button.act) {
        NoticeAct.OPEN_SIKOLA -> context.openInBrowser(NoticeTexts.SIKOLA_LINK)
        NoticeAct.SIGN_IN -> entry.openSignIn(Account.SIKOLA)
        NoticeAct.DOWNLOAD, NoticeAct.SEND_LINK -> context.openInBrowser(link)
        NoticeAct.SHOW_HOW -> context.openInBrowser(NoticeTexts.GUIDE_LINK)
        NoticeAct.OPEN_COURSES -> if (wide) showTab(Tab.COURSES) else switchTo(Tab.COURSES)
        NoticeAct.OPEN_FORM -> context.openInBrowser(YouTexts.LINK_FEEDBACK)
        NoticeAct.OPEN_ALL_NEW -> context.openInBrowser(YouTexts.LINK_NEW)
        else -> Unit
    }
}

@Composable
fun NoticeButtonView(button: NoticeButton, modifier: Modifier, height: Dp = 55.dp, onClick: () -> Unit) {
    if (button.main) EmberButton(button.label, modifier, height = height, onClick = onClick) else SoftButton(button.label, modifier, ground = colors.softGlass, height = height, onClick = onClick)
}

/** The one row over "Nanti hari ini". */
@Composable
fun NoticeRowView(row: NoticeRow, modifier: Modifier, onPress: (NoticeButton) -> Unit, onClose: () -> Unit) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        val open = row.open
        Row(
            Modifier.weight(1f).then(if (open == null) Modifier else Modifier.clickable(interactionSource = null, indication = null, role = Role.Button) { onPress(open) }).heightIn(min = 62.dp),
            horizontalArrangement = Arrangement.spacedBy(13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(painterResource(artOf(row.icon)), contentDescription = null, modifier = Modifier.size(46.dp))
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                Text(row.title, style = Type.row, color = colors.text)
                if (row.line.isNotEmpty()) Text(row.line, style = Type.caption, color = colors.muted)
            }
        }
        val button = row.button
        if (button != null) {
            SmallButton(button.label, button.main, ground = colors.card) { onPress(button) }
        } else if (row.closes) {
            // 48 to touch; the cross itself ends where the buttons of other rows do.
            Box(Modifier.size(width = 36.dp, height = 48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClose), contentAlignment = Alignment.Center) {
                Icon(Icons.close, contentDescription = NoticeTexts.CLOSE_ROW, tint = colors.muted, modifier = Modifier.size(15.dp))
            }
        }
    }
}

@Composable
fun NewThings(things: List<NewThing>) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        things.forEach {
            Row(horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassPicture(if (it.icon == TodayIcon.TASK) R.drawable.send_glass else artOf(it.icon))
                TwoLines(it.title, it.line, Modifier.weight(1f))
            }
        }
    }
}

/** The sheet of a message, a version or "Yang baru", over whichever page is open. */
@Composable
fun NoticeSheets(notices: NoticeStore, wide: Boolean, onPress: (NoticeButton) -> Unit) {
    val state by notices.state.collectAsState()
    val sheet = state.sheet ?: return
    key(sheet.id) {
        SuloSheet(sheet.title, wide, notices::leave) { leave ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (sheet.line.isNotEmpty()) Text(sheet.line, style = Type.caption, color = colors.muted)
                sheet.body.forEach { Text(it, style = Type.emptyHint, color = colors.body) }
            }
            if (sheet.things.isNotEmpty()) NewThings(sheet.things)
            Spacer(Modifier.size(14.dp))
            sheet.buttons.forEach { button ->
                if (button.main) EmberButton(button.label, Modifier.padding(top = 6.dp).fillMaxWidth()) { leave { onPress(button) } }
                else PlainButton(button.label, Modifier.padding(top = 6.dp)) { leave { onPress(button) } }
            }
        }
    }
}

/** This version must go: over everything but the lock. */
@Composable
fun UpdateGateScreen(gate: UpdateGate, wide: Boolean, onPress: (NoticeButton) -> Unit) {
    val activity = LocalActivity.current
    BackHandler { activity?.moveTaskToBack(true) }
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures {} }) {
        Sky(if (wide) SkyShape.WIDE else SkyShape.FULL, Modifier.fillMaxSize())
        SkyPage(
            wide,
            picture = { Image(painterResource(R.drawable.mascot_sleepy), contentDescription = null, Modifier.padding(top = if (wide) 0.dp else 96.dp).size(150.dp, 152.5.dp)) },
            title = { SkyTitle(gate.title, gate.line) },
            buttons = {
                gate.buttons.forEach { button ->
                    if (button.main) EmberButton(button.label, Modifier.fillMaxWidth()) { onPress(button) } else PlainButton(button.label) { onPress(button) }
                }
                Text(YouTexts.UNOFFICIAL, Modifier.padding(top = 10.dp), style = Type.caption, color = colors.text)
            },
        ) { Spacer(Modifier) }
    }
}

@Composable
fun rememberNoticePress(model: TrialModel, wide: Boolean): (NoticeButton) -> Unit {
    val context = LocalContext.current
    return { model.press(it, context, wide) }
}
