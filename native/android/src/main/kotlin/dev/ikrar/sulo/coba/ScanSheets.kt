package dev.ikrar.sulo.coba

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.ScanAction
import dev.ikrar.sulo.shared.ScanButton
import dev.ikrar.sulo.shared.ScanButtonLook
import dev.ikrar.sulo.shared.ScanClass
import dev.ikrar.sulo.shared.ScanMoment
import dev.ikrar.sulo.shared.ScanSheetKind
import dev.ikrar.sulo.shared.ScanStore
import dev.ikrar.sulo.shared.ScanTexts
import dev.ikrar.sulo.shared.Texts
import dev.ikrar.sulo.shared.ScanView

/** "Pindai QR" and "Masukkan kode", wherever they stand. Both are given the course they are for, or nothing. */
class ScanCalls(val scan: (String) -> Unit, val code: (String) -> Unit)

val LocalScan = staticCompositionLocalOf { ScanCalls({}, {}) }

@Composable
fun rememberScanCalls(store: ScanStore, missing: (String) -> Unit): ScanCalls {
    val haptics = LocalHapticFeedback.current
    return remember(store) {
        ScanCalls(
            scan = {
                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                store.scan(it)
            },
            // The page itself comes with SIKOLA's session.
            code = { if (it.isEmpty()) store.askCode() else missing(ScanTexts.PAGE) },
        )
    }
}

/** Everything a scan puts over the page it was started from. */
@Composable
fun ScanSpace(store: ScanStore, wide: Boolean, missing: (String) -> Unit) {
    val state by store.state.collectAsState()
    val context = LocalContext.current
    // Kept for as long as the screen fades away.
    val lastView = remember { arrayOfNulls<ScanView>(1) }.also { if (state.camera != null) it[0] = state.camera }
    AnimatedVisibility(state.camera != null, enter = fadeIn(tween(200)), exit = fadeOut(tween(180))) { lastView[0]?.let { ScanScreen(store, it, wide) } }

    val act: (ScanAction, String) -> Unit = { action, link ->
        when (action) {
            ScanAction.AGREE -> store.proceed()
            ScanAction.SCAN -> store.again()
            ScanAction.CODE -> store.askCode()
            ScanAction.SIKOLA -> if (link.isEmpty() || !context.openPage(link)) missing(Texts.OPEN_SIKOLA)
            ScanAction.SIGN_IN -> missing(ScanTexts.SIGN_IN)
            ScanAction.SETTINGS -> context.openOwnSettings()
            ScanAction.CLOSE -> Unit
        }
    }
    val idle = state.camera == null && state.moment == null
    // Read while the camera looks: at the moment itself they would come too late.
    val heard = remember { booleanArrayOf(false) }.also { if (!idle) it[0] = true }
    val sound = if (heard[0]) rememberSound(ScanSounds) else null
    val lastMoment = remember { arrayOfNulls<ScanMoment>(1) }.also { if (state.moment != null) it[0] = state.moment }
    // It brings itself on, over the camera.
    AnimatedVisibility(state.moment != null, enter = EnterTransition.None, exit = fadeOut(tween(220))) { lastMoment[0]?.let { ScanMomentScreen(it, wide, sound, store::close) } }
    val flight = LocalFlight.current
    LaunchedEffect(idle) { if (idle) flight.pictures = null }
    val sheet = state.sheet ?: return
    key(sheet.kind, sheet.title) {
        SuloSheet(sheet.title, wide, store::close) { leave ->
            when (sheet.kind) {
                ScanSheetKind.INTRO -> Points()
                ScanSheetKind.CLASSES -> Classes(sheet.classes) { leave { missing(ScanTexts.PAGE) } }
                else -> Unit
            }
            Text(sheet.hint, Modifier.padding(bottom = 16.dp), style = Type.emptyHint, color = colors.muted)
            Buttons(sheet.buttons) { action -> leave { act(action, sheet.link) } }
        }
    }
}

private fun Context.openOwnSettings() =
    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

@Composable
private fun Buttons(buttons: List<ScanButton>, onPress: (ScanAction) -> Unit) = buttons.forEachIndexed { i, button ->
    val below = if (i == 0) Modifier else Modifier.padding(top = 10.dp)
    when (button.look) {
        ScanButtonLook.MAIN -> EmberButton(button.label, below.fillMaxWidth()) { onPress(button.action) }
        ScanButtonLook.SOFT -> SoftButton(button.label, below.fillMaxWidth(), ground = colors.sheetCard) { onPress(button.action) }
        ScanButtonLook.PLAIN -> PlainButton(button.label, below) { onPress(button.action) }
    }
}

@Composable
private fun Points() {
    val icons = listOf(Icons.received, Icons.lock, Icons.courses)
    Column(Modifier.padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ScanTexts.points.forEachIndexed { i, words ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(icons[i], contentDescription = null, tint = colors.link, modifier = Modifier.padding(start = 2.dp).size(20.dp))
                Text(words, style = Type.point, color = colors.text)
            }
        }
    }
}

@Composable
private fun Classes(classes: List<ScanClass>, onChoose: (String) -> Unit) {
    Column(Modifier.padding(bottom = 16.dp)) {
        classes.forEach { row ->
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { onChoose(row.id) }.heightIn(min = 54.dp),
                horizontalArrangement = Arrangement.spacedBy(13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CourseTile(row.initials, row.color)
                TwoLines(row.name, row.line, Modifier.weight(1f).padding(vertical = 6.dp))
                if (row.now) {
                    Box(Modifier.clip(CircleShape).background(colors.markGround).heightIn(min = 29.dp).padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
                        Text(ScanTexts.NOW, style = Type.mark, color = colors.markInk)
                    }
                }
            }
        }
    }
}
