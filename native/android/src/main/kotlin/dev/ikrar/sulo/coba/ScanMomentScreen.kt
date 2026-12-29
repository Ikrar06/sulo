package dev.ikrar.sulo.coba

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.Bit
import dev.ikrar.sulo.shared.Celebration
import dev.ikrar.sulo.shared.Landing
import dev.ikrar.sulo.shared.Mascot
import dev.ikrar.sulo.shared.ScanCue
import dev.ikrar.sulo.shared.ScanFlight
import dev.ikrar.sulo.shared.ScanMoment
import dev.ikrar.sulo.shared.ScanTexts
import dev.ikrar.sulo.shared.StarTone
import dev.ikrar.sulo.shared.TakeOff
import kotlin.math.min
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.first

/** The room it is drawn for, from the mascot's stars to the button. */
private const val DRAWN_HIGH = 590f
private val CardShape = RoundedCornerShape(30.dp)

/** Counts from the taken code, and again from SIKOLA's answer. One that was already seen stands at its end. */
private class FlightClock(seen: Boolean) {
    var ms by mutableDoubleStateOf(if (seen) ScanFlight.CALM_MS else 0.0)
        private set
    var since by mutableDoubleStateOf(if (seen) ScanFlight.LAND_MS + SETTLED else ScanFlight.WAITING)
        private set

    /** A frame that takes too long slows it down rather than tearing a hole in it. */
    suspend fun run(slowness: Float, done: () -> Boolean, haptics: HapticFeedback, sound: StageSound?) {
        var last = 0L
        while (since < ScanFlight.REST_MS) withFrameNanos { frame ->
            val step = if (last == 0L) 0.0 else min((frame - last) / 1e6, LONGEST_FRAME) / slowness
            last = frame
            val (msBefore, before) = ms to since
            ms += step
            if (done()) since = if (since < 0) 0.0 else since + step
            ScanCue.passed(msBefore, before, ms, since).forEach { sound?.play(it.file) }
            for ((at, feel) in BEATS) if (before < at && since >= at) haptics.performHapticFeedback(feel)
        }
    }

    /** Less motion: it stands and waits, and then it stands at the end. */
    suspend fun stand(done: suspend () -> Unit) {
        ms = ScanFlight.CALM_MS
        done()
        since = ScanFlight.REST_MS
    }

    /** A touch on the way up jumps to the landing: the best of it is still to be seen. */
    fun skip(): Boolean {
        if (since < 0 || since >= ScanFlight.LAND_MS - 9) return false
        since = ScanFlight.LAND_MS - 9
        return true
    }

    private companion object {
        const val SETTLED = 3_000.0
        const val LONGEST_FRAME = 50.0
        val BEATS = listOf(
            ScanFlight.LAUNCH_MS to HapticFeedbackType.GestureThresholdActivate,
            ScanFlight.LAND_MS to HapticFeedbackType.Confirm,
            ScanFlight.STAMP_MS to HapticFeedbackType.ContextClick,
        )
    }
}

/**
 * From the taken code to "Presensi berhasil": the whole screen, under the sky of this hour. What happens when is told in
 * [ScanFlight]; here it is only drawn.
 */
@Composable
fun ScanMomentScreen(moment: ScanMoment, wide: Boolean, sound: StageSound?, onClose: () -> Unit) {
    val dark = isDark()
    val here = LocalMood.current
    val mood = remember(dark) { here }
    val clock = remember { FlightClock(seen = moment.done) }
    val done by rememberUpdatedState(moment.done)
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(clock) {
        // Not one of Compose's animations, so it has to look at the phone's own switch itself.
        val slowness = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
        if (slowness > 0f) return@LaunchedEffect clock.run(slowness, { done }, haptics, sound)
        clock.stand { snapshotFlow { done }.first { it } }
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
    }
    // What the card said while it waited, until it is out of sight.
    val waited = remember { arrayOf("") }.also { if (!moment.done) it[0] = moment.title }
    val landed by remember { derivedStateOf { clock.since >= ScanFlight.LAND_MS } }
    BackHandler(onBack = onClose)
    SuloTheme(dark = mood.dark) {
        // The camera's own dark until the sky has come: the page under both must not shine through.
        BoxWithConstraints(Modifier.fillMaxSize().background(Fixed.lensGround).touches(clock, sound)) {
            SkyClimb(wayOf(mood, wide), { ScanFlight.climb(clock.since) }, shown = { ScanFlight.fade(clock.ms) }, glints = false)
            val density = LocalDensity.current
            val scale = min(if (wide) 1.28f else 1f, maxHeight.value / DRAWN_HIGH)
            CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale)) {
                Shaken(clock)
                Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    Box(Modifier.align(Alignment.Center).padding(bottom = 40.dp), contentAlignment = Alignment.TopCenter) {
                        Behind(clock)
                        Card(moment, waited[0], clock)
                        Before(clock)
                    }
                    if (landed) {
                        EmberButton(
                            ScanTexts.DONE,
                            Modifier.align(Alignment.BottomCenter).graphicsLayer { alpha = ScanFlight.home(clock.since).toFloat() }
                                .padding(start = 22.dp, end = 22.dp, bottom = 12.dp).widthIn(max = 420.dp).fillMaxWidth(),
                            onClick = onClose,
                        )
                    }
                    if (!moment.done) {
                        Box(
                            Modifier.padding(start = 24.dp, top = 7.dp).size(44.dp).clip(CircleShape).background(Fixed.lensGlass).clickable(role = Role.Button, onClick = onClose),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.close, ScanTexts.CLOSE, Modifier.size(20.dp), tint = Color.White) }
                    }
                }
            }
        }
    }
}

/** Nothing under it is touched. On the way up a touch is one that skips. */
private fun Modifier.touches(clock: FlightClock, sound: StageSound?) = pointerInput(clock) {
    awaitEachGesture {
        val touch = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
        if (clock.skip()) sound?.hush()
        touch.consume()
        waitForUpOrCancellation(PointerEventPass.Final)
    }
}

/** Stars that stay behind on the way up. */
@Composable
private fun Shaken(clock: FlightClock) {
    val painter = rememberMascotPainter()
    Canvas(Modifier.fillMaxSize()) {
        if (clock.since < ScanFlight.LAUNCH_MS) return@Canvas
        with(painter) { stars(TakeOff.sparks(ScanFlight.climb(clock.since), size.height / density.toDouble()), Offset(size.width / 2, 0f), density) }
    }
}

private val Art = Modifier.requiredSize(Celebration.WIDTH.dp, Celebration.HEIGHT.dp).clearAndSetSemantics {}

private fun DrawScope.bits(bits: List<Bit>) = bits.forEach { bit ->
    if (bit.shown <= 0) return@forEach
    val middle = Offset(bit.x.toFloat(), bit.y.toFloat()) * density
    val side = bit.size.toFloat() * density
    rotate(bit.turn.toFloat(), middle) {
        drawRoundRect(toneOf(bit.tone), middle - Offset(side / 2, side / 2), Size(side, side), CornerRadius(side * 0.24f), alpha = bit.shown.toFloat())
    }
}

private fun toneOf(tone: StarTone) = when (tone) {
    StarTone.GOLD -> Fixed.starGold
    StarTone.ORANGE -> Fixed.starOrange
    StarTone.WHITE -> Color.White
}

@Composable
private fun Behind(clock: FlightClock) {
    val painter = rememberMascotPainter()
    Canvas(Art) {
        ScanFlight.waves(clock.since).forEach {
            val across = it.radius.toFloat() * density
            val high = across * 0.42f
            val middle = Offset(Landing.HEART_X.toFloat() * density, size.height)
            drawOval(Color.White, middle - Offset(across, high), Size(2 * across, 2 * high), alpha = it.shown.toFloat(), style = Stroke(it.thick.toFloat() * density))
        }
        bits(ScanFlight.bits(clock.ms, clock.since, front = false))
        with(painter) { embers(ScanFlight.embers(clock.since), Offset(Landing.HEART_X.toFloat(), Landing.EMBERS_Y.toFloat()) * density, density) }
    }
}

@Composable
private fun Before(clock: FlightClock) {
    val painter = rememberMascotPainter()
    Canvas(Art) {
        val foot = Offset((Celebration.MASCOT_X + Mascot.FOOT_X).toFloat(), (Celebration.MASCOT_Y + Mascot.FOOT_Y).toFloat())
        with(painter) { mascot(ScanFlight.mascot(clock.ms, clock.since), foot * density, density) }
        bits(ScanFlight.bits(clock.ms, clock.since, front = true))
    }
}

/** One card, as large as its answer from the start; what it says changes while it is out of sight. */
@Composable
private fun Card(moment: ScanMoment, waited: String, clock: FlightClock) {
    val told by remember { derivedStateOf { ScanFlight.told(clock.since) } }
    val screen = LocalWindowInfo.current.containerSize.height
    val moves = Modifier.graphicsLayer {
        translationY = ScanFlight.cardDip(clock.ms, clock.since).dp.toPx() + ScanFlight.cardBelow(clock.ms, clock.since).toFloat() * screen
        rotationZ = ScanFlight.cardTilt(clock.since).toFloat()
        // Else the shadow, which lies outside, is cut off.
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
    Box(
        Modifier.padding(start = 22.dp, top = 226.dp, end = 22.dp).widthIn(max = 346.dp).fillMaxWidth().then(moves)
            .shade(CardShape, Fixed.paperShade, 0.22f, 22.dp, 52.dp, 0.dp).clip(CardShape).background(colors.page),
        contentAlignment = Alignment.Center,
    ) {
        val answer = if (told) Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite } else Modifier.graphicsLayer { alpha = 0f }.clearAndSetSemantics {}
        Column(answer.fillMaxWidth().padding(start = 22.dp, top = 24.dp, end = 22.dp, bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            val stamped = Modifier.padding(bottom = 9.dp).size(64.dp).graphicsLayer {
                val large = ScanFlight.stamp(clock.since).toFloat()
                scaleX = large
                scaleY = large
                alpha = ScanFlight.stampShown(clock.since).toFloat()
            }
            Image(painterResource(R.drawable.attendance_glass), contentDescription = null, modifier = stamped)
            Text(if (moment.done) moment.title else " ", Modifier.semantics { heading() }, style = Type.sheetTitle, color = colors.text, textAlign = TextAlign.Center)
            NameText(moment.course.ifEmpty { " " }, style = Type.courseLine.copy(textAlign = TextAlign.Center), color = colors.text, maxLines = 2)
            Text(moment.line.ifEmpty { " " }, style = Type.emptyHint, color = colors.muted, textAlign = TextAlign.Center)
        }
        if (!told) {
            Text(
                waited, Modifier.padding(horizontal = 22.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = Type.sheetTitle, color = colors.text, textAlign = TextAlign.Center,
            )
        }
    }
}
