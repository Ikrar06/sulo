package dev.ikrar.sulo.coba

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** One pill that travels between the words; what stands under them changes at once, so nobody waits for it. */
@Composable
fun SlidingTabs(labels: List<String>, chosen: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val round = RoundedCornerShape(18.dp)
    val at by animateFloatAsState(chosen.toFloat(), spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow), label = "tab pill")
    Box(modifier.clip(RoundedCornerShape(22.dp)).background(colors.card)) {
        Box(Modifier.matchParentSize().padding(4.dp)) {
            Spacer(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(1f / labels.size)
                    .graphicsLayer { translationX = at * size.width }
                    .shade(round, Fixed.shade, 0.35f, 4.dp, 10.dp, (-4).dp)
                    .background(colors.pill, round),
            )
        }
        Row(Modifier.padding(horizontal = 4.dp).selectableGroup()) {
            labels.forEachIndexed { i, label ->
                val ink by animateColorAsState(if (i == chosen) colors.text else colors.muted, tween(150), label = "tab ink")
                Box(
                    Modifier.weight(1f).selectable(i == chosen, interactionSource = null, indication = null, role = Role.Tab) { onSelect(i) }.heightIn(min = 44.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(label, style = Type.tab, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}
