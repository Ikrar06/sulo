package dev.ikrar.sulo.coba

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.OpeningFilm
import dev.ikrar.sulo.shared.Wordmark
import dev.ikrar.sulo.shared.YouTexts
import kotlin.math.min
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay

/** Kept with the pages, so that turning the phone does not begin it again. */
class OpeningClock(val film: OpeningFilm, hour: OpeningHour?) {
    /** The plain colour the phone began with. */
    val colour = hour?.colour ?: R.color.opening
    val beganDark = hour == OpeningHour.NIGHT

    var ms by mutableDoubleStateOf(0.0)
        private set

    /** Gone from the screen for good. */
    var over by mutableStateOf(false)
        private set

    /** Since there was a sky to show. */
    private var since by mutableDoubleStateOf(0.0)
    val plain get() = film.plain(since, ms)

    /** The phone's own clock still stands on the plain colour. */
    val covers by derivedStateOf { !over && plain > 0.5 }

    /** The sky comes at once, however long the pages under it still take. */
    suspend fun dawn(slowness: Float) {
        if (slowness == 0f) since = OpeningFilm.PLAIN_MS
        var last = 0L
        while (since < OpeningFilm.PLAIN_MS) withFrameNanos { frame ->
            if (last != 0L) since += min((frame - last) / 1e6, LONGEST_FRAME) / slowness
            last = frame
        }
    }

    /** [onHand]: the first page may begin. */
    suspend fun run(slowness: Float, haptics: HapticFeedback, onHand: () -> Unit) {
        if (over) return
        if (slowness == 0f) {
            if (!film.brief) {
                ms = film.standMs
                delay(STANDS_MS)
            }
            return end(onHand)
        }
        if (ms == 0.0) settle()
        var last = 0L
        while (ms < film.endMs) withFrameNanos { frame ->
            val before = ms
            // A frame that takes too long slows it down rather than tearing a hole in it.
            if (last != 0L) ms += min((frame - last) / 1e6, LONGEST_FRAME) / slowness
            last = frame
            if (before < film.handMs && ms >= film.handMs) onHand()
            // Every day a buzz would be too much, and in class at that.
            if (!film.brief) for ((at, feel) in beats) if (before < at && ms >= at) haptics.performHapticFeedback(feel)
        }
        end {}
    }

    /** The page under this is still being built, and nobody sees a picture that stands still wait. So it moves once frames come quickly. */
    private suspend fun settle() {
        var first = 0L
        var last = 0L
        var quick = 0
        while (quick < 2) withFrameNanos { frame ->
            if (first == 0L) first = frame
            quick = if (last != 0L && frame - last < QUICK) quick + 1 else 0
            if (frame - first > LONG_ENOUGH) quick = 2
            last = frame
        }
    }

    /** A touch goes straight to the leap: what leads to the first page is still to be seen. */
    fun skip(): Boolean {
        if (film.brief || ms >= film.leapMs - 200) return false
        ms = film.leapMs - 200
        return true
    }

    private fun end(onHand: () -> Unit) {
        ms = film.endMs
        onHand()
        over = true
    }

    private val beats = listOf(
        film.landMs to HapticFeedbackType.Confirm,
        film.leapMs to HapticFeedbackType.GestureThresholdActivate,
    )

    private companion object {
        const val LONGEST_FRAME = 40.0
        const val STANDS_MS = 900L
        const val QUICK = 26_000_000L
        const val LONG_ENOUGH = 500_000_000L
    }
}

/** A tablet's logo stands larger. */
private const val WIDE_LOGO = 1.5f

/**
 * What the phone began with, carried on: its plain colour, which gives way to what comes after, and Sulo before it.
 */
@Composable
fun Opening(clock: OpeningClock, wide: Boolean, ready: Boolean, onHand: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(clock, ready) {
        // Not one of Compose's animations, so it has to look at the phone's own switch itself.
        if (ready) clock.run(currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f, haptics, onHand)
    }
    LaunchedEffect(clock) { clock.dawn(currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f) }
    if (clock.over) return
    val film = clock.film
    val touch = if (film.brief) Modifier else Modifier.skips(clock)
    val painter = remember { MascotPainter() }
    val name = remember { Wordmark.letters.map { glyph -> outline(glyph.outlines) } }
    val plain = colorResource(clock.colour)
    val resources = LocalResources.current
    val way = wayOf(LocalMood.current, wide)
    // Read right here: a moment later there would be a plain screen first.
    val sky = remember(way) { if (film.brief) null else ImageBitmap.imageResource(resources, way.start) }
    SuloTheme(dark = LocalMood.current.dark) {
        val ink = if (colors.dark) Color.White else Fixed.nameInk
        BoxWithConstraints(Modifier.fillMaxSize().then(touch)) {
            val scale = if (min(maxWidth.value, maxHeight.value) >= 600) WIDE_LOGO else min(1f, maxHeight.value / 420)
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Sulo" }) {
                val ms = clock.ms
                val unit = density * scale
                if (sky != null && film.ground(ms)) climb(sky, emptyList(), listOf(0.0))
                if (clock.plain > 0) drawRect(plain, alpha = clock.plain.toFloat())
                film.letters(ms).forEachIndexed { i, letter ->
                    if (letter.shown <= 0) return@forEachIndexed
                    val glyph = Wordmark.letters[i]
                    withTransform({
                        translate(center.x + (glyph.x + letter.x).toFloat() * unit, center.y + (glyph.y + letter.y).toFloat() * unit)
                        rotate(letter.turn.toFloat(), Offset.Zero)
                        scale(unit * letter.size.toFloat(), unit * letter.size.toFloat(), Offset.Zero)
                    }) { drawPath(name[i], ink, alpha = letter.shown.toFloat()) }
                }
                val at = film.standing(ms, scale.toDouble())
                with(painter) { film.mascot(ms)?.let { mascot(it, center + Offset(at.x.toFloat(), at.y.toFloat()) * density, at.size.toFloat() * density) } }
            }
            if (!film.brief) {
                Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 28.dp).graphicsLayer { alpha = film.line(clock.ms).toFloat() }) {
                    Text(YouTexts.UNOFFICIAL, style = Type.caption, color = colors.text)
                }
            }
        }
    }
}

private fun outline(parts: List<FloatArray>) = Path().apply {
    fillType = PathFillType.EvenOdd
    parts.forEach { p ->
        moveTo(p[0], p[1])
        for (i in 2 until p.size step 6) cubicTo(p[i], p[i + 1], p[i + 2], p[i + 3], p[i + 4], p[i + 5])
        close()
    }
}

/** Nothing under it is touched until the page it leads to has come. */
private fun Modifier.skips(clock: OpeningClock) = pointerInput(clock) {
    awaitEachGesture {
        val touch = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (clock.ms >= clock.film.handMs) return@awaitEachGesture
        clock.skip()
        touch.consume()
        waitForUpOrCancellation(PointerEventPass.Initial)?.consume()
    }
}
