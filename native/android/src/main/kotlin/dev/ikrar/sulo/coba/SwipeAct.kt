package dev.ikrar.sulo.coba

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val ActionWidth = 104.dp
private val ActionInset = 12.dp

private enum class Swipe { CLOSED, OPEN, ACROSS }

/**
 * A row that uncovers one button when swiped left. With [across], swiping all the way does it without the tap.
 * [content] gets the modifier that moves it. A screen reader never hears the button, so the row has to offer the same some other way.
 */
@Composable
fun SwipeAct(label: String, onAct: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, across: Boolean = false, content: @Composable (Modifier) -> Unit) {
    val scope = rememberCoroutineScope()
    val act by rememberUpdatedState(onAct)
    val reach = with(LocalDensity.current) { ActionWidth.toPx() }
    val swipe = remember(reach) {
        AnchoredDraggableState(
            Swipe.CLOSED,
            DraggableAnchors {
                Swipe.CLOSED at 0f
                Swipe.OPEN at -reach
            },
        )
    }
    if (across) {
        LaunchedEffect(swipe) {
            snapshotFlow { swipe.settledValue }.collect {
                if (it == Swipe.ACROSS) {
                    act()
                    swipe.animateTo(Swipe.CLOSED)
                }
            }
        }
    }
    Box(
        modifier.fillMaxWidth().onSizeChanged { size ->
            if (across) {
                swipe.updateAnchors(
                    DraggableAnchors {
                        Swipe.CLOSED at 0f
                        Swipe.OPEN at -reach
                        Swipe.ACROSS at -size.width.toFloat()
                    },
                )
            }
        // On the whole row, so a finger that starts on the button can go on swiping.
        }.anchoredDraggable(swipe, Orientation.Horizontal, enabled = enabled),
    ) {
        Box(
            Modifier.matchParentSize().padding(horizontal = ActionInset, vertical = 5.dp).clearAndSetSemantics {},
            contentAlignment = Alignment.CenterEnd,
        ) {
            Box(
                Modifier
                    .graphicsLayer { alpha = (-swipe.requireOffset() / reach).coerceIn(0f, 1f) }
                    // As wide as the room the row has left, so it never lies under the row's own words.
                    .layout { part, room ->
                        val width = (-swipe.requireOffset() - ActionInset.toPx()).roundToInt().coerceIn(0, room.maxWidth)
                        val placed = part.measure(room.copy(minWidth = width, maxWidth = width))
                        layout(width, placed.height) { placed.place(0, 0) }
                    }
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .background(Fixed.done)
                    .clickable(enabled = swipe.currentValue == Swipe.OPEN) {
                        act()
                        scope.launch { swipe.animateTo(Swipe.CLOSED) }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = Type.time, color = Color.White, maxLines = 1, softWrap = false)
            }
        }
        content(Modifier.offset { IntOffset(swipe.requireOffset().roundToInt(), 0) })
    }
}
