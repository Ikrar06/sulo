package dev.ikrar.sulo.coba

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.TaskRow
import dev.ikrar.sulo.shared.Urgency
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val ActionWidth = 104.dp

private enum class Swipe { CLOSED, OPEN }

/**
 * Tap the ring to tick, tap the row to open, swipe left for the same tick as a button.
 * [edge] is the margin of the page or panel; [chosen] marks the task open in the panel beside the list.
 */
@Composable
fun TaskRowItem(row: TaskRow, edge: Dp, chosen: Boolean, onToggle: () -> Unit, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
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
    val inset = if (chosen) 12.dp else 0.dp
    val toggle = {
        haptics.performHapticFeedback(if (row.done) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
        onToggle()
    }
    Box(modifier.fillMaxWidth()) {
        // The same action is on the ring, so a screen reader hears it once.
        Box(
            Modifier.matchParentSize().padding(horizontal = 12.dp, vertical = 5.dp).clearAndSetSemantics {},
            contentAlignment = Alignment.CenterEnd,
        ) {
            Box(
                Modifier
                    .graphicsLayer { alpha = (-swipe.requireOffset() / reach).coerceIn(0f, 1f) }
                    .width(ActionWidth - 12.dp)
                    .matchHeight()
                    .clip(CircleShape)
                    .background(Fixed.done)
                    .clickable(enabled = swipe.currentValue == Swipe.OPEN) {
                        toggle()
                        scope.launch { swipe.animateTo(Swipe.CLOSED) }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(if (row.done) "Belum" else "Selesai", style = Type.time, color = Color.White)
            }
        }
        Row(
            Modifier
                .offset { IntOffset(swipe.requireOffset().roundToInt(), 0) }
                .anchoredDraggable(swipe, Orientation.Horizontal)
                .fillMaxWidth()
                .padding(horizontal = inset)
                .clip(RoundedCornerShape(if (chosen) 16.dp else 0.dp))
                .background(if (chosen) colors.card else Color.Transparent)
                .clickable(onClickLabel = "Buka rincian", onClick = onOpen)
                .semantics { selected = chosen }
                .heightIn(min = 54.dp)
                .padding(start = edge - 11.dp - inset, end = edge - inset),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TickRing(row.done, row.name, toggle)
            Column(Modifier.weight(1f).padding(start = 2.dp, top = 8.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    row.name,
                    style = Type.row,
                    color = colors.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(row.course, style = Type.caption, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (row.due.isNotEmpty()) {
                val ink = when {
                    row.done -> colors.muted
                    row.urgency == Urgency.LATE -> colors.late
                    row.urgency == Urgency.SOON -> colors.soon
                    else -> colors.text
                }
                Text(row.due, Modifier.padding(start = 12.dp), style = if (row.done) Type.timeDone else Type.time, color = ink)
            }
        }
    }
}

private fun Modifier.matchHeight() = this.heightIn(min = 48.dp)

/** The round tick of a task, 48 to touch and 26 to look at. */
@Composable
fun TickRing(done: Boolean, name: String, onToggle: () -> Unit) {
    val fill by animateColorAsState(if (done) Fixed.done else colors.ringFill, label = "ring fill")
    val tick by animateFloatAsState(if (done) 1f else 0f, label = "ring tick")
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .toggleable(done, role = Role.Checkbox) { onToggle() }
            .semantics { contentDescription = "Tandai $name selesai" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(26.dp).background(fill, CircleShape).border(2.dp, if (done) Fixed.done else colors.ring, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp).graphicsLayer {
                    alpha = tick
                    scaleX = 0.6f + 0.4f * tick
                    scaleY = 0.6f + 0.4f * tick
                },
            )
        }
    }
}
