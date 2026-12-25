package dev.ikrar.sulo.coba

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Below the status bar: the buttons with 7 above and below them. */
val PageBarHeight = 58.dp

/**
 * Back and more over a page's sky. Once the sheet has [covered] the sky, the bar gets the page's own ground
 * and its name, so that the text scrolling by never runs through the clock and the buttons.
 */
@Composable
fun PageBar(title: String, more: String, covered: Boolean, onBack: () -> Unit, icon: ImageVector = Icons.more, onMore: (() -> Unit)?) {
    CoversSky(covered)
    Box(Modifier.fillMaxWidth()) {
        AnimatedVisibility(covered, Modifier.matchParentSize(), enter = fadeIn(tween(140)), exit = fadeOut(tween(140))) {
            Box(Modifier.background(colors.page).statusBarsPadding().height(PageBarHeight), contentAlignment = Alignment.Center) {
                // The page's heading already says the name to a screen reader.
                NameText(
                    title,
                    Modifier.fillMaxWidth().padding(horizontal = 80.dp).clearAndSetSemantics {},
                    style = Type.row.copy(textAlign = TextAlign.Center),
                    color = colors.text,
                    maxLines = 1,
                )
            }
        }
        Row(
            Modifier.statusBarsPadding().padding(start = 24.dp, top = 7.dp, end = 20.dp, bottom = 7.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val ink = @Composable { content: @Composable () -> Unit -> if (covered) content() else OnSky(content) }
            ink { GlassButton(Icons.back, "Kembali", onClick = onBack) }
            if (onMore != null) ink { GlassButton(icon, more, onClick = onMore) }
        }
    }
}
