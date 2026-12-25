package dev.ikrar.sulo.coba

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import dev.ikrar.sulo.shared.CourseTexts
import dev.ikrar.sulo.shared.ScanRead
import dev.ikrar.sulo.shared.ScanStore
import dev.ikrar.sulo.shared.ScanTexts
import dev.ikrar.sulo.shared.ScanView
import dev.ikrar.sulo.shared.ScanZoom

/** From this width an upright tablet has room for the panel under the camera. */
private val PanelBelow = 600.dp
private val SidePanel = 394.dp

/** The camera with its frame: alone on a phone, with a panel beside or under it where there is room. */
@Composable
fun ScanScreen(store: ScanStore, view: ScanView, wide: Boolean) {
    val lens = remember { Lens(store.plays) }
    var frame by remember { mutableStateOf(Rect.Zero) }
    BackHandler(onBack = store::close)
    val placed: (Rect) -> Unit = { frame = it }
    BoxWithConstraints(Modifier.fillMaxSize().background(Fixed.lensGround)) {
        Picture(store, lens)
        LoadSkyAhead(wide)
        val ink by animateColorAsState(if (view.refused) Fixed.lensRefused else Fixed.lensFrame, label = "frame")
        Spacer(Modifier.fillMaxSize().drawBehind { if (frame.width > 0) lensFrame(frame, ink) })
        val (w, h) = maxWidth to maxHeight
        Box(Modifier.safeDrawingPadding()) {
            when {
                w > h -> Row(Modifier.fillMaxSize()) {
                    Finder(store, view, lens, min(w * 0.4f, h * 0.48f), placed, Modifier.weight(1f).fillMaxHeight())
                    Panel(store, view, h < PanelBelow, Modifier.width(min(SidePanel, w * 0.42f)).fillMaxHeight())
                }
                w >= PanelBelow -> Column(Modifier.fillMaxSize()) {
                    Finder(store, view, lens, min(w * 0.6f, h * 0.297f), placed, Modifier.weight(1f).fillMaxWidth())
                    Panel(store, view, small = false, Modifier.fillMaxWidth().height(min(528.dp, h * 0.46f)))
                }
                else -> OnPhone(store, view, lens, min(w * 0.728f, h * 0.336f), placed)
            }
        }
    }
}

@Composable
private fun Picture(store: ScanStore, lens: Lens) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var allowed by remember { mutableStateOf(context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) allowed = true else store.refusedPermission() }
    if (!allowed) {
        LaunchedEffect(Unit) { ask.launch(Manifest.permission.CAMERA) }
        return
    }
    LivePicture(
        lens,
        Modifier.fillMaxSize(),
        onRead = { if (store.read(it) == ScanRead.TAKEN) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) },
        onNone = { if (!store.plays) store.noCamera() },
    )
}

/** Dark everywhere but in the frame, and the frame's four corners. */
private fun DrawScope.lensFrame(frame: Rect, ink: Color) {
    val round = frame.width * 0.12f
    val hole = Path().apply { addRoundRect(RoundRect(frame, CornerRadius(round))) }
    clipPath(hole, ClipOp.Difference) { drawRect(Fixed.lensDim) }
    val arm = frame.width * 0.14f
    val corners = Path()
    // Each corner from the end of one arm, around, to the end of the other.
    for ((x, y) in listOf(-1 to -1, 1 to -1, 1 to 1, -1 to 1)) {
        val corner = Offset(if (x < 0) frame.left else frame.right, if (y < 0) frame.top else frame.bottom)
        corners.moveTo(corner.x, corner.y - y * (round + arm))
        corners.lineTo(corner.x, corner.y - y * round)
        val box = Rect(Offset(if (x < 0) corner.x else corner.x - 2 * round, if (y < 0) corner.y else corner.y - 2 * round), Size(2 * round, 2 * round))
        val from = if (x < 0) 180f else 0f
        corners.arcTo(box, from, if (x == y) 90f else -90f, forceMoveTo = false)
        corners.lineTo(corner.x - x * (round + arm), corner.y)
    }
    drawPath(corners, ink, style = Stroke(frame.width * 0.021f, cap = StrokeCap.Round))
}

@Composable
private fun OnPhone(store: ScanStore, view: ScanView, lens: Lens, side: Dp, placed: (Rect) -> Unit) {
    Column(Modifier.fillMaxSize().padding(top = 7.dp, bottom = 12.dp)) {
        Tools(store, lens, Modifier.padding(horizontal = 24.dp))
        Text(ScanTexts.TITLE, Modifier.padding(start = 24.dp, top = 38.dp, end = 24.dp).semantics { heading() }, style = Type.sheetTitle, color = Color.White)
        if (view.course.isNotEmpty()) NameText(view.course, Modifier.padding(start = 24.dp, top = 4.dp, end = 24.dp), style = Type.emptyHint, color = Fixed.lensHint, maxLines = 2)
        Spacer(Modifier.weight(0.37f))
        Hole(side, placed)
        Hint(view, Type.lensHint, Modifier.padding(start = 24.dp, top = 36.dp, end = 24.dp))
        Zoom(lens, Modifier.align(Alignment.CenterHorizontally).padding(top = 20.dp))
        Spacer(Modifier.weight(0.63f))
        Text(ScanTexts.NOT_KEPT, Modifier.fillMaxWidth().padding(horizontal = 24.dp), style = Type.caption, color = Fixed.lensHint, textAlign = TextAlign.Center)
        CodeButton(store, Color.White, Fixed.lensInk, Modifier.padding(start = 22.dp, top = 16.dp, end = 22.dp))
    }
}

/** The camera's own part of a wide screen. */
@Composable
private fun Finder(store: ScanStore, view: ScanView, lens: Lens, side: Dp, placed: (Rect) -> Unit, modifier: Modifier) {
    Box(modifier.padding(start = 24.dp, top = 12.dp, end = 8.dp, bottom = 12.dp)) {
        Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
            Hole(side, placed)
            Hint(view, Type.courseLine, Modifier.padding(top = side * 0.13f))
        }
        Tools(store, lens, Modifier.align(Alignment.TopCenter))
        Zoom(lens, Modifier.align(Alignment.BottomCenter))
    }
}

/** The empty place the frame is drawn around. */
@Composable
private fun ColumnScope.Hole(side: Dp, placed: (Rect) -> Unit) {
    Spacer(Modifier.align(Alignment.CenterHorizontally).size(side).onGloballyPositioned { placed(it.boundsInRoot()) })
}

@Composable
private fun Hint(view: ScanView, style: TextStyle, modifier: Modifier) {
    Text(
        view.hint, modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        style = style, color = if (view.refused) Fixed.lensRefusedInk else Color.White, textAlign = TextAlign.Center,
    )
}

/** 1×, 2×, 3× and on, as far as this camera goes. Its place is kept, so that nothing moves once the camera is open. */
@Composable
private fun Zoom(lens: Lens, modifier: Modifier) {
    val choices = ScanZoom.choices(lens.most, lens.zoom)
    Row(modifier.height(48.dp).then(if (choices.isEmpty()) Modifier else Modifier.clip(CircleShape).background(Fixed.lensGlass)).padding(horizontal = 2.dp)) {
        choices.forEach { choice ->
            Box(
                Modifier.size(48.dp).clip(CircleShape).selectable(choice.lit, role = Role.RadioButton) { lens.zoomTo(choice.ratio) }
                    .semantics { contentDescription = ScanTexts.zoomSpoken(if (choice.lit) lens.zoom else choice.ratio) },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(40.dp).background(if (choice.lit) Color.White else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
                    GrowsAtMost(1f) { Text(choice.label, style = Type.time, color = if (choice.lit) Fixed.lensInk else Color.White, maxLines = 1, softWrap = false) }
                }
            }
        }
    }
}

/** Close at the left; the light at the right, where the camera has one. */
@Composable
private fun Tools(store: ScanStore, lens: Lens, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).glass(store::close), contentAlignment = Alignment.Center) {
            Icon(Icons.close, ScanTexts.CLOSE, Modifier.size(20.dp), tint = Color.White)
        }
        Spacer(Modifier.weight(1f))
        if (lens.hasTorch) {
            Box(Modifier.heightIn(min = 44.dp).glass(lens::toggleTorch).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                Text(if (lens.torch) ScanTexts.TORCH_OFF else ScanTexts.TORCH_ON, style = Type.time, color = Color.White, maxLines = 1)
            }
        }
    }
}

private fun Modifier.glass(onClick: () -> Unit) = clip(CircleShape).background(Fixed.lensGlass).clickable(role = Role.Button, onClick = onClick)

/** What to do, beside or under the camera. [small]: a phone on its side has room for the name and the button only. */
@Composable
private fun Panel(store: ScanStore, view: ScanView, small: Boolean, modifier: Modifier) {
    Box(modifier.padding(if (small) 12.dp else 24.dp)) {
        Column(Modifier.fillMaxSize().clip(RoundedCornerShape(32.dp)).background(colors.page).padding(if (small) 20.dp else 28.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                if (!small) Image(painterResource(R.drawable.attendance_glass), contentDescription = null, modifier = Modifier.padding(bottom = 20.dp).size(64.dp))
                Text(ScanTexts.TITLE, Modifier.semantics { heading() }, style = if (small) Type.emptyTitle else Type.panelTitle, color = colors.text)
                if (view.course.isNotEmpty()) NameText(view.course, Modifier.padding(top = 5.dp), style = Type.courseLine, color = colors.muted, maxLines = 2)
                if (!small) Column(Modifier.padding(top = 25.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) { ScanTexts.steps.forEachIndexed { i, step -> Step(i + 1, step) } }
            }
            CodeButton(store, colors.card, colors.text, Modifier.padding(top = 14.dp))
            if (!small) Text(ScanTexts.NOT_KEPT, Modifier.fillMaxWidth().padding(top = 16.dp), style = Type.caption, color = colors.muted, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun Step(number: Int, words: String) {
    Row(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).background(colors.markGround, CircleShape), contentAlignment = Alignment.Center) {
            GrowsAtMost(1.15f) { Text("$number", style = Type.pill, color = colors.markInk) }
        }
        Text(words, style = Type.body, color = colors.body)
    }
}

@Composable
private fun CodeButton(store: ScanStore, ground: Color, ink: Color, modifier: Modifier) =
    SoftButton(CourseTexts.CODE, modifier.fillMaxWidth(), Icons.code, ground, ink, onClick = store::askCode)
