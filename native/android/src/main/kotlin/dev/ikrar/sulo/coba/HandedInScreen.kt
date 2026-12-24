package dev.ikrar.sulo.coba

import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import dev.ikrar.sulo.shared.Celebration
import dev.ikrar.sulo.shared.CelebrationCue
import dev.ikrar.sulo.shared.CelebrationMotion
import dev.ikrar.sulo.shared.Flier
import dev.ikrar.sulo.shared.Landing
import dev.ikrar.sulo.shared.Mascot
import dev.ikrar.sulo.shared.Receipt
import dev.ikrar.sulo.shared.SkyMood
import dev.ikrar.sulo.shared.Spark
import dev.ikrar.sulo.shared.StarTone
import dev.ikrar.sulo.shared.SubmitTexts
import dev.ikrar.sulo.shared.TakeOff
import dev.ikrar.sulo.shared.TaskFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

/** On a tablet the ticket is drawn 1.28 times as large, the mascot 1.65 times. */
private const val WIDE_TICKET = 1.28f
private const val WIDE_ART = 1.65f

/** How far under its place the mascot is out of sight, in drawn pixels: behind the ticket, or under the edge of the screen. */
private const val BEHIND = 230.0
private const val BELOW = 700.0

/**
 * "Terkumpul": the whole screen, under the sky of this hour. What happens when is told in [CelebrationMotion]; here it
 * is only drawn, back to front: the sky and its wind, the ticket and all there is to read, and the files over them.
 */
@Composable
fun HandedInScreen(receipt: Receipt, wide: Boolean, onMissing: (String) -> Unit, onNext: (String) -> Unit, onHome: () -> Unit) {
    val dark = isSystemInDarkTheme()
    val mood = remember(receipt, dark) { SkyMood.at(System.currentTimeMillis() / 1_000, dark) }
    val sound = rememberSound()
    val clock = rememberClock(receipt, sound, hides = !wide)
    val now = clock::now
    BackHandler(onBack = onHome)
    // The night looks the same in light mode, so its cards and words are the dark ones.
    SuloTheme(dark = mood.dark) {
        StatusBarOver(mood.dark, dark)
        Box(Modifier.fillMaxSize().skips(clock, sound)) {
            LeavingScrim(now)
            Sky(wayOf(mood, wide), now)
            LeavingSheet(now)
            if (wide) Wide(receipt, now, onMissing, onNext, onHome) else Narrow(receipt, now, onMissing, onNext, onHome)
            val count = receipt.files.size.coerceAtMost(TakeOff.MOST)
            val flying by remember(clock) { derivedStateOf { clock.now() < TakeOff.gone(count) } }
            if (flying) FlyingFiles(receipt.files.take(count), now, if (wide) WIDE_TICKET else 1f)
        }
    }
}

private class StageClock(start: Double) {
    private var ms by mutableDoubleStateOf(start)

    fun now() = ms

    /** The first touch jumps to the landing: everything is there at once, and the best of it is still to be seen. */
    fun skip(): Boolean {
        if (ms >= CelebrationMotion.LAND_MS) return false
        ms = CelebrationMotion.LAND_MS
        return true
    }

    /** Runs until all has come to rest. A frame that takes too long slows it down rather than tearing a hole in it. */
    suspend fun run(slowness: Float, passed: (from: Double, to: Double) -> Unit) {
        var last = 0L
        while (ms < CelebrationMotion.REST_MS) withFrameNanos { frame ->
            val before = ms
            if (last != 0L) ms += min((frame - last) / 1e6, LONGEST_FRAME) / slowness
            last = frame
            passed(before, ms)
        }
    }

    fun rest() {
        ms = CelebrationMotion.REST_MS
    }

    private companion object {
        const val LONGEST_FRAME = 50.0
    }
}

@Composable
private fun rememberSound(): StageSound {
    val context = LocalContext.current.applicationContext
    val sound = remember { StageSound(context) }
    DisposableEffect(sound) { onDispose(sound::release) }
    return sound
}

/** Runs once for each receipt: turning or folding the phone shows how it ended, not the whole thing again. */
@Composable
private fun rememberClock(receipt: Receipt, sound: StageSound, hides: Boolean): StageClock {
    val haptics = LocalHapticFeedback.current
    var played by rememberSaveable(receipt.taskId) { mutableStateOf(false) }
    val clock = remember(receipt.taskId) { StageClock(if (played) CelebrationMotion.ALIVE_MS else 0.0) }
    LaunchedEffect(clock) {
        // This clock is not one of Compose's animations, so it has to look at the phone's own switch itself.
        val slowness = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
        if (slowness == 0f) {
            clock.rest()
            if (!played) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            played = true
            return@LaunchedEffect
        }
        played = true
        var landed = clock.now() > CelebrationMotion.LAND_MS
        clock.run(slowness) { from, to ->
            CelebrationCue.passed(from, to, hides).forEach(sound::play)
            if (from < CelebrationMotion.LEAP_MS && to in CelebrationMotion.LEAP_MS..CelebrationMotion.TICKET_MS) {
                haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
            }
            if (!landed && to >= CelebrationMotion.LAND_MS) {
                landed = true
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            }
        }
    }
    return clock
}

/** Seen before anything under it, and kept from it: nobody opens a page with the touch that was meant to skip. */
private fun Modifier.skips(clock: StageClock, sound: StageSound) = pointerInput(clock, sound) {
    awaitEachGesture {
        val touch = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (clock.skip()) {
            sound.hush()
            sound.play(CelebrationCue.LAND)
            touch.consume()
            waitForUpOrCancellation(PointerEventPass.Initial)?.consume()
        }
    }
}

/** The sky the ticket hangs in, and what lies under it on the way up: a deck of cloud, and the sky the files set off from. */
data class Way(val sky: Int, val deck: Int, val start: Int)

class WayPictures(val way: Way, val sky: ImageBitmap, val deck: ImageBitmap, val start: ImageBitmap)

private fun load(resources: Resources, way: Way): WayPictures {
    fun picture(id: Int) = ImageBitmap.imageResource(resources, id)
    return WayPictures(way, picture(way.sky), picture(way.deck), picture(way.start))
}

/** Stands in the sheet while the files are on their way: loaded only at the landing, the pictures would hold up its first frames. */
@Composable
fun LoadSkyAhead(wide: Boolean) {
    val flight = LocalFlight.current
    val resources = LocalResources.current
    val dark = isSystemInDarkTheme()
    LaunchedEffect(wide, dark) {
        val mood = SkyMood.at(System.currentTimeMillis() / 1_000, dark)
        flight.pictures = withContext(Dispatchers.Default) { load(resources, wayOf(mood, wide)) }
    }
}

/** The sky, the way up to it, the wind, and the glint the files leave where they went out of sight. */
@Composable
private fun Sky(way: Way, now: () -> Double) {
    val flight = LocalFlight.current
    val resources = LocalResources.current
    fun ahead() = flight.pictures?.takeIf { it.way == way }
    val sky = remember(way) { ahead()?.sky ?: ImageBitmap.imageResource(resources, way.sky) }
    // Large pictures, kept only for the second they are seen.
    val rises by remember(now) { derivedStateOf { CelebrationMotion.rises(now()) } }
    val under = remember(way, rises) {
        if (rises) (ahead() ?: load(resources, way)).let { listOf(it.deck, it.start) } else emptyList()
    }
    LaunchedEffect(rises) { if (!rises) flight.pictures = null }
    val painter = remember { MascotPainter() }
    val streak = remember { Path() }
    val top = WindowInsets.statusBars.getTop(LocalDensity.current)
    Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = CelebrationMotion.sky(now()).toFloat() }) {
        val ms = now()
        climb(sky, under, CelebrationMotion.skies(ms))
        TakeOff.wind(ms).forEach { wind ->
            val x = wind.x.toFloat() * size.width
            val from = wind.y.toFloat() * size.height
            val long = wind.length.toFloat() * size.height
            val half = 2.6.dp.toPx() * (0.5f + wind.strength.toFloat())
            streak.rewind()
            // To a point at both ends, widest where it is going.
            streak.moveTo(x, from)
            streak.quadraticTo(x + half, from + long * 0.75f, x, from + long)
            streak.quadraticTo(x - half, from + long * 0.75f, x, from)
            drawPath(streak, Color.White, alpha = 0.85f * wind.strength.toFloat())
        }
        val glint = Spark(0.0, 0.0, 64 * TakeOff.glint(ms), TakeOff.glintTurn(ms), 1.0, StarTone.WHITE)
        with(painter) { stars(listOf(glint), Offset(size.width / 2 + 14.dp.toPx(), top + 44.dp.toPx()), density) }
    }
}

/** The highest picture fills the screen with its middle once it has come down; the others hang on under its foot. */
private fun DrawScope.climb(sky: ImageBitmap, under: List<ImageBitmap>, tops: List<Double>) {
    val fit = maxOf(size.width / sky.width, size.height / sky.height)
    val wide = sky.width * fit
    val tall = sky.height * fit
    (listOf(sky) + under).zip(tops).forEach { (picture, at) ->
        val top = (size.height - tall) / 2 + at.toFloat() * tall
        if (top >= size.height || top + tall <= 0) return@forEach
        translate((size.width - wide) / 2, top) {
            // One more than it is high, or a join would show as a line now and then.
            drawImage(picture, dstSize = IntSize(wide.roundToInt(), tall.roundToInt() + 1), filterQuality = FilterQuality.Medium)
        }
    }
}

/** The sheet's window closes in one frame. What it darkened stays dark until the sky has come over it. */
@Composable
private fun LeavingScrim(now: () -> Double) {
    val flight = LocalFlight.current
    Spacer(Modifier.fillMaxSize().drawBehind { if (flight.panel != null && CelebrationMotion.sky(now()) < 1) drawRect(Fixed.scrim) })
}

/** The empty sheet sinks away under the file that leaves it. */
@Composable
private fun LeavingSheet(now: () -> Double) {
    val flight = LocalFlight.current
    var corner by remember { mutableStateOf(Offset.Zero) }
    Spacer(
        Modifier.fillMaxSize().onPlaced { corner = it.positionOnScreen() }.drawBehind {
            val left = CelebrationMotion.sheet(now()).toFloat()
            val panel = flight.panel
            if (panel == null || left == 0f) return@drawBehind
            val sunk = panel.height * 0.6f * (1 - left)
            // Taller than it is drawn: the lower corners of a sheet are never seen.
            val under = if (flight.atEdge) 40.dp.toPx() else 0f
            drawRoundRect(
                flight.sheet,
                Offset(panel.left - corner.x, panel.top - corner.y + sunk),
                Size(panel.width, panel.height + under),
                CornerRadius(36.dp.toPx()),
                alpha = left,
            )
        },
    )
}

/** The clock and battery stay readable on this sky, and go back to what they were. */
@Composable
private fun StatusBarOver(darkSky: Boolean, darkMode: Boolean) {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(darkSky, darkMode) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        bars.isAppearanceLightStatusBars = !darkSky
        onDispose { bars.isAppearanceLightStatusBars = !darkMode }
    }
}

private fun wayOf(mood: SkyMood, wide: Boolean) = if (wide) wideWay(mood) else fullWay(mood)

private fun fullWay(mood: SkyMood) = when (mood) {
    SkyMood.MORNING -> Way(R.drawable.sky_full_morning, R.drawable.deck_full_morning, R.drawable.start_full_morning)
    SkyMood.NOON -> Way(R.drawable.sky_full_noon, R.drawable.deck_full_noon, R.drawable.start_full_noon)
    SkyMood.AFTERNOON -> Way(R.drawable.sky_full_afternoon, R.drawable.deck_full_afternoon, R.drawable.start_full_afternoon)
    SkyMood.NIGHT -> Way(R.drawable.sky_full_night, R.drawable.deck_full_night, R.drawable.start_full_night)
    SkyMood.MORNING_DARK -> Way(R.drawable.sky_full_morning_dark, R.drawable.deck_full_morning_dark, R.drawable.start_full_morning_dark)
    SkyMood.NOON_DARK -> Way(R.drawable.sky_full_noon_dark, R.drawable.deck_full_noon_dark, R.drawable.start_full_noon_dark)
    SkyMood.AFTERNOON_DARK -> Way(R.drawable.sky_full_afternoon_dark, R.drawable.deck_full_afternoon_dark, R.drawable.start_full_afternoon_dark)
}

private fun wideWay(mood: SkyMood) = when (mood) {
    SkyMood.MORNING -> Way(R.drawable.sky_wide_morning, R.drawable.deck_wide_morning, R.drawable.start_wide_morning)
    SkyMood.NOON -> Way(R.drawable.sky_wide_noon, R.drawable.deck_wide_noon, R.drawable.start_wide_noon)
    SkyMood.AFTERNOON -> Way(R.drawable.sky_wide_afternoon, R.drawable.deck_wide_afternoon, R.drawable.start_wide_afternoon)
    SkyMood.NIGHT -> Way(R.drawable.sky_wide_night, R.drawable.deck_wide_night, R.drawable.start_wide_night)
    SkyMood.MORNING_DARK -> Way(R.drawable.sky_wide_morning_dark, R.drawable.deck_wide_morning_dark, R.drawable.start_wide_morning_dark)
    SkyMood.NOON_DARK -> Way(R.drawable.sky_top_wide_noon_dark, R.drawable.deck_wide_noon_dark, R.drawable.start_wide_noon_dark)
    SkyMood.AFTERNOON_DARK -> Way(R.drawable.sky_wide_afternoon_dark, R.drawable.deck_wide_afternoon_dark, R.drawable.start_wide_afternoon_dark)
}

@Composable
private fun Narrow(receipt: Receipt, now: () -> Double, onMissing: (String) -> Unit, onNext: (String) -> Unit, onHome: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Column(
            // The status bar is inside: what falls in from above must not be cut off under it.
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).statusBarsPadding().navigationBarsPadding().padding(top = 8.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            // The button keeps to the lower edge while there is room.
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(contentAlignment = Alignment.TopCenter) {
                Stars(1f, now)
                // Behind the ticket until it has jumped out from there, before it from then on.
                Sulo(1f, BEHIND, now) { Landing.behind(it) }
                Column(Modifier.padding(start = 22.dp, top = 226.dp, end = 22.dp).widthIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Ticket(receipt, now, onMissing)
                    receipt.next?.let { NextCard(it, now, onNext) }
                }
                Sulo(1f, BEHIND, now) { !Landing.behind(it) }
            }
            EmberButton(SubmitTexts.HOME, Modifier.appears(now).padding(start = 22.dp, top = 24.dp, end = 22.dp).widthIn(max = 420.dp).fillMaxWidth(), onClick = onHome)
        }
    }
}

/** The mascot on the left, the ticket on the right, as large as the window allows. */
@Composable
private fun Wide(receipt: Receipt, now: () -> Double, onMissing: (String) -> Unit, onNext: (String) -> Unit, onHome: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val fit = minOf(1f, maxWidth / 1_280.dp, maxHeight / 740.dp).coerceAtLeast(0.72f)
        val tall = maxHeight
        Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = tall).safeDrawingPadding(), contentAlignment = Alignment.Center) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Box {
                    Stars(WIDE_ART * fit, now)
                    Sulo(WIDE_ART * fit, BELOW, now) { true }
                }
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density * WIDE_TICKET * fit, density.fontScale)) {
                    Column(Modifier.padding(vertical = 16.dp).width(346.dp)) {
                        Ticket(receipt, now, onMissing)
                        receipt.next?.let { Box(Modifier.padding(top = 18.dp)) { NextCard(it, now, onNext) } }
                        EmberButton(SubmitTexts.HOME, Modifier.appears(now).padding(top = 32.dp).fillMaxWidth(), onClick = onHome)
                    }
                }
            }
        }
    }
}

private fun Modifier.appears(now: () -> Double) = graphicsLayer { alpha = CelebrationMotion.home(now()).toFloat() }

private fun Modifier.art(scale: Float) = size((Celebration.WIDTH * scale).dp, (Celebration.HEIGHT * scale).dp).clearAndSetSemantics {}

/** Behind the ticket, so that no star ever lies on something to read. */
@Composable
private fun Stars(scale: Float, now: () -> Double) {
    val painter = remember { MascotPainter() }
    Canvas(Modifier.art(scale)) {
        val ms = now()
        with(painter) {
            stars(Celebration.stars.indices.map { Landing.star(it, ms) }, Offset.Zero, scale * density)
            stars(Landing.burst(ms), Offset.Zero, scale * density)
        }
    }
}

/** Sulo itself, while it is [here]. */
@Composable
private fun Sulo(scale: Float, deep: Double, now: () -> Double, here: (Double) -> Boolean) {
    val painter = remember { MascotPainter() }
    Canvas(Modifier.art(scale)) {
        val ms = now()
        if (ms < CelebrationMotion.TICKET_MS || !here(ms)) return@Canvas
        val foot = Offset((Celebration.MASCOT_X + Mascot.FOOT_X).toFloat(), (Celebration.MASCOT_Y + Mascot.FOOT_Y).toFloat())
        with(painter) { mascot(Landing.mascot(ms, deep, hides = deep == BEHIND), foot * (scale * density), scale * density) }
    }
}

/** The files on their way out of the sheet and into the sky, over everything else, stars falling from them. */
@Composable
private fun FlyingFiles(files: List<TaskFile>, now: () -> Double, scale: Float) {
    val count = files.size
    val flight = LocalFlight.current
    val plain = LocalDensity.current
    val unit = scale * plain.density
    val painter = remember { MascotPainter() }
    var corner by remember { mutableStateOf(Offset.Zero) }
    var root by remember { mutableStateOf(IntSize.Zero) }

    /** On its way from its own line in the sheet to where it flies. */
    fun place(i: Int, file: Flier, ms: Double): Offset {
        val there = Offset(root.width / 2f + file.x.toFloat() * unit, file.y.toFloat() * unit)
        val from = flight.icons[i]?.let { it - corner } ?: there
        return from + (there - from) * TakeOff.taken(i, ms).toFloat()
    }

    val placed = Modifier.onPlaced {
        corner = it.positionOnScreen()
        root = it.size
    }
    val behind = Modifier.drawBehind {
        val ms = now()
        with(painter) { stars(TakeOff.sparks(ms, size.height / unit.toDouble()), Offset(size.width / 2, 0f), unit) }
    }
    Box(Modifier.fillMaxSize().then(placed).then(behind).clearAndSetSemantics {}) {
        // The first one last, so that it is over the others.
        for (i in count - 1 downTo 0) {
            // Laid out at its largest, so it is drawn sharp.
            val large = (TakeOff.FILE_SCALE * TakeOff.file(i, count, 0.0, 0.0).size).toFloat() * scale
            val flies = Modifier.graphicsLayer {
                val ms = now()
                val file = TakeOff.file(i, count, ms, root.height / unit.toDouble())
                val at = place(i, file, ms)
                val grown = (1 + (large - 1) * TakeOff.taken(i, ms).toFloat()) / large
                val stretch = file.stretch.toFloat()
                translationX = at.x - size.width / 2
                translationY = at.y - size.height / 2
                rotationZ = file.tilt.toFloat()
                scaleX = grown * (1 - 0.7f * stretch)
                scaleY = grown * (1 + stretch)
            }
            CompositionLocalProvider(LocalDensity provides Density(plain.density * large, plain.fontScale)) { FileIcon(flies, iconOf(files[i].look)) }
        }
    }
}
