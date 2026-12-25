package dev.ikrar.sulo.coba

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.Arrival
import dev.ikrar.sulo.shared.Celebration
import dev.ikrar.sulo.shared.EntryMotion
import dev.ikrar.sulo.shared.Mascot
import dev.ikrar.sulo.shared.MascotMoment
import kotlin.math.min
import kotlinx.coroutines.currentCoroutineContext

private const val LONGEST_FRAME = 50.0

/**
 * The milliseconds of one page, from when it is first [running]. What arrives arrives once: turning the phone or coming
 * back shows it in its place. [lives]: Sulo is on it, so it never stops while it is seen.
 */
@Composable
fun rememberPageClock(running: Boolean, lives: Boolean, beat: Pair<Double, HapticFeedbackType>? = null, onBeat: () -> Unit = {}): () -> Double {
    val haptics = LocalHapticFeedback.current
    var seen by rememberSaveable { mutableStateOf(false) }
    var ms by remember { mutableDoubleStateOf(if (seen) EntryMotion.THERE_MS else 0.0) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        seen = true
        // Not one of Compose's animations, so it has to look at the phone's own switch itself.
        val slowness = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
        if (slowness == 0f) {
            ms = EntryMotion.THERE_MS
            return@LaunchedEffect
        }
        var last = 0L
        while (lives || ms < EntryMotion.THERE_MS) withFrameNanos { frame ->
            val before = ms
            if (last != 0L) ms += min((frame - last) / 1e6, LONGEST_FRAME) / slowness
            last = frame
            if (beat != null && before < beat.first && ms >= beat.first) {
                haptics.performHapticFeedback(beat.second)
                onBeat()
            }
        }
    }
    return { ms }
}

fun Modifier.arrives(how: () -> Arrival) = graphicsLayer {
    val at = how()
    translationX = at.x.dp.toPx()
    translationY = at.y.dp.toPx()
    rotationZ = at.turn.toFloat()
    scaleX = at.size.toFloat()
    scaleY = at.size.toFloat()
    alpha = at.shown.toFloat().coerceIn(0f, 1f)
    // Else the shadow, which lies outside, is cut off.
    compositingStrategy = CompositingStrategy.ModulateAlpha
}

/** Sulo at [scale] of the size it is drawn in. It may leave its own room: nothing cuts it off. */
@Composable
fun LiveSulo(scale: Float, modifier: Modifier = Modifier, moment: () -> MascotMoment) {
    val painter = remember { MascotPainter() }
    Canvas(modifier.size((Celebration.MASCOT_WIDTH * scale).dp, (Celebration.MASCOT_HEIGHT * scale).dp).clearAndSetSemantics {}) {
        val unit = scale * density
        with(painter) {
            mascot(moment(), Offset(Mascot.FOOT_X.toFloat(), Mascot.FOOT_Y.toFloat()) * unit, unit)
        }
    }
}
