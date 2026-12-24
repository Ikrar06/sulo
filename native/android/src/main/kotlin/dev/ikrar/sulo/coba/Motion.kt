package dev.ikrar.sulo.coba

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.navigation3.ui.LocalNavAnimatedContentScope

// Everything here follows the phone's own switch: with animations off, Compose jumps to the end by itself.

/** Bones give way to what they stood for. Any other change of what is inside shows at once. */
@Composable
fun Arriving(loading: Boolean, modifier: Modifier = Modifier, bones: @Composable () -> Unit, content: @Composable () -> Unit) {
    AnimatedContent(
        loading,
        modifier,
        transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(160)) using SizeTransform(clip = false) { _, _ -> snap() } },
        contentAlignment = Alignment.TopStart,
        label = "arriving",
    ) { if (it) bones() else content() }
}

/** What has been filled since the app was opened: a ring that fills on every visit soon feels slow. */
private val filled = mutableSetOf<String>()

/** 0 to 1 the first time [key] is shown, 1 ever after. Read it while drawing. */
@Composable
fun rememberFill(key: String): () -> Float {
    val fill = remember(key) { Animatable(if (key in filled) 1f else 0f) }
    LaunchedEffect(key) {
        filled += key
        fill.animateTo(1f, tween(FILL_MS, delayMillis = 80, easing = LinearOutSlowInEasing))
    }
    return fill::value
}

private const val FILL_MS = 700

/** Where the hand-in sheet stood when the files arrived, on the screen: "Terkumpul" takes them over from there. */
class Flight {
    /** The middle of each file's icon, by its place in the list. */
    val icons = mutableMapOf<Int, Offset>()
    var panel: Rect? = null

    /** A phone's sheet stands on the lower edge, a tablet's window in the middle. */
    var atEdge = true
    var sheet = Color.Transparent

    /** Loaded while the files are being sent, and let go once the way up is over. */
    var pictures: WayPictures? = null

    fun stands(at: Rect, ground: Color, atEdge: Boolean) {
        panel = at
        sheet = ground
        this.atEdge = atEdge
    }
}

val LocalFlight = staticCompositionLocalOf { Flight() }

/** Null on a tablet, where list and page stand side by side and nothing has to travel. */
val LocalShared = staticCompositionLocalOf<SharedTransitionScope?> { null }

/** Stays where it is, while the pages under it slide. */
@Composable
fun Modifier.staysOver(key: String): Modifier {
    val scope = LocalShared.current ?: return this
    val page = LocalNavAnimatedContentScope.current
    return with(scope) { this@staysOver.sharedElement(rememberSharedContentState(key), page, zIndexInOverlay = 1f) }
}
