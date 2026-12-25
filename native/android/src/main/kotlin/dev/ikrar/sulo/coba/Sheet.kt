@file:OptIn(ExperimentalMaterial3Api::class)

package dev.ikrar.sulo.coba

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch

/** Figma draws a tablet's window as the phone's sheet, this much larger. */
const val WINDOW_SCALE = 1.12f

/** Leaves first, then does what was asked, so two sheets never overlap. */
typealias Leave = (then: () -> Unit) -> Unit

/** From below on a phone, a window in the middle on a tablet. [locked]: stays until it says otherwise. */
@Composable
fun SuloSheet(title: String, wide: Boolean, onClose: () -> Unit, locked: Boolean = false, content: @Composable (Leave) -> Unit) {
    if (wide) SheetWindow(title, onClose, locked, content) else SheetBelow(title, onClose, locked, content)
}

@Composable
private fun SheetBelow(title: String, onClose: () -> Unit, locked: Boolean, content: @Composable (Leave) -> Unit) {
    val held by rememberUpdatedState(locked)
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { it != SheetValue.Hidden || !held })
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val leave: Leave = { then ->
        scope.launch { sheet.hide() }.invokeOnCompletion {
            onClose()
            then()
        }
    }
    val flight = LocalFlight.current
    val ground = colors.sheet
    ModalBottomSheet(
        onDismissRequest = { if (!held) onClose() },
        sheetState = sheet,
        // The clock stands on the darkened sky, the lower bar on the sheet.
        properties = ModalBottomSheetProperties(isAppearanceLightStatusBars = false, isAppearanceLightNavigationBars = !colors.dark, shouldDismissOnBackPress = !locked),
        shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
        containerColor = colors.sheet,
        contentColor = colors.text,
        tonalElevation = 0.dp,
        scrimColor = Fixed.scrim,
        dragHandle = { Spacer(Modifier.padding(top = 12.dp).size(40.dp, 5.dp).clip(CircleShape).background(colors.grab)) },
    ) {
        HidesWithLock()
        val told = Modifier.onGloballyPositioned {
            val from = it.positionOnScreen()
            // 17 above the words stands the handle: that is where the sheet itself begins.
            flight.stands(Rect(Offset(from.x, from.y - with(density) { 17.dp.toPx() }), Size(it.size.width.toFloat(), it.size.height + with(density) { 17.dp.toPx() })), ground, atEdge = true)
        }
        OwnTextSize {
            Column(told.imePadding().verticalScroll(rememberScrollState()).padding(start = 24.dp, top = 20.dp, end = 24.dp, bottom = 12.dp)) {
                SheetTitle(title)
                content(leave)
            }
        }
    }
}

@Composable
private fun SheetWindow(title: String, onClose: () -> Unit, locked: Boolean, content: @Composable (Leave) -> Unit) {
    Dialog(onClose, DialogProperties(dismissOnBackPress = !locked, dismissOnClickOutside = !locked, usePlatformDefaultWidth = false)) {
        HidesWithLock()
        val flight = LocalFlight.current
        val ground = colors.sheet
        OwnTextSize(WINDOW_SCALE) {
            Column(
                Modifier
                    .imePadding()
                    .padding(24.dp)
                    .width(390.dp)
                    .onGloballyPositioned { flight.stands(Rect(it.positionOnScreen(), it.size.toSize()), ground, atEdge = false) }
                    .clip(RoundedCornerShape(32.dp))
                    .background(colors.sheet)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, top = 38.dp, end = 24.dp, bottom = 14.dp),
            ) {
                SheetTitle(title)
                content { then ->
                    onClose()
                    then()
                }
            }
        }
    }
}

@Composable
private fun SheetTitle(title: String) {
    Text(title, Modifier.padding(bottom = 16.dp).semantics { heading() }, style = Type.sheetTitle, color = colors.text)
}

/** The quiet last button: "Batal", "Tutup". */
@Composable
fun PlainButton(label: String, modifier: Modifier = Modifier, color: Color = colors.text, onClick: () -> Unit) {
    Box(
        modifier.fillMaxWidth().clip(CircleShape).clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = Type.button, color = color, textAlign = TextAlign.Center) }
}
