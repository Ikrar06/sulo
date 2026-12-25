package dev.ikrar.sulo.coba

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.ikrar.sulo.shared.SkyMood
import dev.ikrar.sulo.shared.SkySurface
import dev.ikrar.sulo.shared.SuloClock
import kotlinx.coroutines.delay

/** The sky over every page right now. All of them read it here, so no two can differ. */
val LocalMood = staticCompositionLocalOf { SkyMood.NOON }

/** The phone pages whose sky is scrolled away, so that the clock above them stands on the page's own ground. */
class SkyCovers {
    private val pages = mutableStateListOf<Any>()
    val any get() = pages.isNotEmpty()

    fun add(page: Any) {
        if (page !in pages) pages.add(page)
    }

    fun remove(page: Any) {
        pages.remove(page)
    }
}

/** What lies over the pages says how the phone's own clock stands on it: true in light letters. Null: the pages decide. */
val LocalInk = staticCompositionLocalOf<() -> Boolean?> { { null } }

val LocalCovers = staticCompositionLocalOf { SkyCovers() }

private const val MINUTE = 60_000L
private const val HOUR_FADE_MS = 600

/** Runs [look] at once, at every full minute, and when the app comes back into view: a class begins, a day ends. */
@Composable
fun EveryMinute(key: Any, look: () -> Unit) {
    LaunchedEffect(key) {
        while (true) {
            look()
            delay(MINUTE - System.currentTimeMillis() % MINUTE)
        }
    }
    LifecycleResumeEffect(key) {
        look()
        onPauseOrDispose {}
    }
}

@Composable
fun UnderOneSky(clock: SuloClock, content: @Composable () -> Unit) {
    var now by remember(clock) { mutableLongStateOf(clock.now()) }
    EveryMinute(clock) { now = clock.now() }
    val mood = SkyMood.at(now, isDark())
    CompositionLocalProvider(LocalMood provides mood, LocalCovers provides remember { SkyCovers() }, content = content)
}

/** The system's clock and battery: light on the night sky, also in light mode. [onSky] false: they stand on a page. */
@Composable
fun StatusBarInk(onSky: Boolean, onCamera: Boolean = false) {
    val window = LocalActivity.current?.window ?: return
    val light = LocalInk.current() ?: (onCamera || isDark() || (onSky && LocalMood.current.dark))
    SideEffect { WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !light }
}

/** Tells the status bar that this page has [covered] its sky. */
@Composable
fun CoversSky(covered: Boolean) {
    val covers = LocalCovers.current
    val page = remember { Any() }
    DisposableEffect(covered) {
        if (covered) covers.add(page)
        onDispose { covers.remove(page) }
    }
}

/** Words that stand on the sky itself. The night looks the same in light mode, so they are the light ones there too. */
@Composable
fun OnSky(content: @Composable () -> Unit) = SuloTheme(dark = LocalMood.current.dark, content)

val HeadSheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

/**
 * A list's head: [title] on the sky, [controls] where the page begins. By day the sky fades into the page. At night in light
 * mode a fade from black to white looks like fog, so there the sky stays whole and the page lies over it as a sheet.
 */
@Composable
fun SkyHead(gap: Dp, title: @Composable () -> Unit, hang: Dp = 0.dp, controls: @Composable () -> Unit) {
    val sheet = nightOverWhite()
    Box {
        Sky(SkyShape.HEAD, Modifier.matchParentSize().padding(bottom = if (sheet) 0.dp else hang))
        Column(Modifier.statusBarsPadding().padding(top = 11.dp)) {
            OnSky(title)
            if (sheet) {
                Box(Modifier.padding(top = 14.dp).fillMaxWidth().clip(HeadSheet).background(colors.page).padding(top = 14.dp)) { controls() }
            } else {
                Box(Modifier.padding(top = gap)) { controls() }
            }
        }
    }
}

/** True at night in light mode, where a dark sky meets a white page. */
@Composable
fun nightOverWhite(): Boolean = LocalMood.current == SkyMood.NIGHT && !isDark()

enum class SkyShape {
    /** Behind a list's title; it fades into the page below. */
    HEAD,

    /** Behind a page whose sheet lies over it. */
    TALL,

    /** A phone's whole screen. */
    FULL,

    /** Behind both sheets of a tablet. */
    WIDE,
}

private val SkyShape.tall get() = this == SkyShape.TALL || this == SkyShape.FULL

private val SkyShape.surface get() = when (this) {
    SkyShape.HEAD, SkyShape.TALL -> SkySurface.PAGE
    SkyShape.FULL -> SkySurface.FULL
    SkyShape.WIDE -> SkySurface.TABLET
}

private const val MOON_CLEAR = 1.17f

/** From the middle down, along the curve the ordinary pictures were made with (`langit3d/cfg2.mjs`). */
private val HeadFade = (0..12).map { it / 12f }.map { t -> (0.5f + t / 2) to Color.Black.copy(alpha = t * t * (3 - 2 * t)) }.toTypedArray()

private fun Modifier.fadesOut() = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
    val fade = Brush.verticalGradient(*HeadFade, startY = 0f, endY = size.height)
    onDrawWithContent {
        drawContent()
        drawRect(fade, blendMode = BlendMode.DstOut)
    }
}

@Composable
fun Sky(shape: SkyShape, modifier: Modifier = Modifier) {
    val darkPage = isDark()
    val others = LocalSkyPictures.current
    Crossfade(LocalMood.current, modifier, tween(HOUR_FADE_MS), label = "hour") { mood ->
        val other = remember(others, shape, mood) { others.of(shape.surface, mood) }
        if (other != null) {
            // Its upper part, as wide as the page. A head fades out as the ordinary one does, except where the page lies over it as a sheet.
            val fades = shape == SkyShape.HEAD && (mood != SkyMood.NIGHT || darkPage)
            Image(other, contentDescription = null, Modifier.fillMaxSize().then(if (fades) Modifier.fadesOut() else Modifier), if (shape == SkyShape.HEAD) Alignment.TopCenter else Alignment.Center, ContentScale.Crop)
            return@Crossfade
        }
        val picture = when (shape) {
            SkyShape.HEAD -> head(mood, darkPage)
            SkyShape.TALL, SkyShape.FULL -> tall(mood)
            SkyShape.WIDE -> wide(mood)
        }
        // The fade at a head's lower edge must never be cut off, and the night's moon stays above it, clear of the buttons.
        val alignment = when {
            shape == SkyShape.HEAD -> Alignment.BottomCenter
            shape.tall && mood == SkyMood.NIGHT -> Alignment.TopCenter
            else -> Alignment.Center
        }
        // The moon would hide half behind the round button in the corner; drawn a little larger it stands clear below it.
        val moon = if (shape.tall && mood == SkyMood.NIGHT) {
            Modifier.clipToBounds().graphicsLayer {
                // An upright tablet draws the picture larger already.
                val closer = if (size.width < 600.dp.toPx()) MOON_CLEAR else 1f
                scaleX = closer
                scaleY = closer
                transformOrigin = TransformOrigin(1f, 0f)
            }
        } else {
            Modifier
        }
        Image(painterResource(picture), contentDescription = null, Modifier.fillMaxSize().then(moon), alignment, ContentScale.Crop)
    }
}

private fun head(mood: SkyMood, darkPage: Boolean): Int = when (mood) {
    SkyMood.MORNING -> R.drawable.sky_short_morning
    SkyMood.NOON -> R.drawable.sky_short_noon
    SkyMood.AFTERNOON -> R.drawable.sky_short_afternoon
    SkyMood.NIGHT -> if (darkPage) R.drawable.sky_short_night_dark else R.drawable.sky_detail_night
    SkyMood.MORNING_DARK -> R.drawable.sky_short_morning_dark
    SkyMood.NOON_DARK -> R.drawable.sky_short_noon_dark
    SkyMood.AFTERNOON_DARK -> R.drawable.sky_short_afternoon_dark
}

private fun tall(mood: SkyMood): Int = when (mood) {
    SkyMood.MORNING -> R.drawable.sky_detail_morning
    SkyMood.NOON -> R.drawable.sky_detail_noon
    SkyMood.AFTERNOON -> R.drawable.sky_detail_afternoon
    SkyMood.NIGHT -> R.drawable.sky_detail_night
    SkyMood.MORNING_DARK -> R.drawable.sky_detail_morning_dark
    SkyMood.NOON_DARK -> R.drawable.sky_detail_noon_dark
    SkyMood.AFTERNOON_DARK -> R.drawable.sky_detail_afternoon_dark
}

private fun wide(mood: SkyMood): Int = when (mood) {
    SkyMood.MORNING -> R.drawable.sky_wide_morning
    SkyMood.NOON -> R.drawable.sky_wide_noon
    SkyMood.AFTERNOON -> R.drawable.sky_wide_afternoon
    SkyMood.NIGHT -> R.drawable.sky_wide_night
    SkyMood.MORNING_DARK -> R.drawable.sky_wide_morning_dark
    SkyMood.NOON_DARK -> R.drawable.sky_wide_noon_dark
    SkyMood.AFTERNOON_DARK -> R.drawable.sky_wide_afternoon_dark
}
