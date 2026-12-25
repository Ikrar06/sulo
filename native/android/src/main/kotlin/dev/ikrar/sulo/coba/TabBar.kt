package dev.ikrar.sulo.coba

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

enum class Tab(val label: String, private val outline: ImageVector, private val filled: ImageVector) {
    TODAY("Hari ini", Icons.today, Icons.todayFilled),
    TASKS("Tugas", Icons.tasks, Icons.tasksFilled),
    CALENDAR("Kalender", Icons.calendar, Icons.calendarFilled),
    COURSES("Kuliah", Icons.courses, Icons.coursesFilled),
    ;

    fun icon(open: Boolean): ImageVector = if (open) filled else outline
}

/**
 * One pill for all places, wherever they stand and however wide they are. Each place holds a share of it, and the pill lies between
 * them by those shares, so a second tap on the way turns it around without a jump.
 */
private class GlidingPill(private val shares: List<State<Float>>) {
    private val spots = Array(shares.size) { Rect.Zero }

    fun share(i: Int): Float = shares[i].value

    fun placed(i: Int, spot: Rect) {
        spots[i] = spot
    }

    private fun spot(): Rect {
        val all = shares.fold(0f) { sum, it -> sum + it.value }
        if (all <= 0.01f) return Rect.Zero
        return spots.foldIndexed(Rect.Zero) { i, sum, it ->
            val part = share(i) / all
            Rect(sum.left + it.left * part, sum.top + it.top * part, sum.right + it.right * part, sum.bottom + it.bottom * part)
        }
    }

    /** How much of a mark lies on the pill, so a place the pill only passes keeps a mark that can be seen. */
    fun under(i: Int, mark: Rect): Float {
        val at = mark.translate(spots[i].topLeft)
        val both = at.intersect(spot())
        if (at.isEmpty || both.width <= 0f || both.height <= 0f) return 0f
        return both.width * both.height / (at.width * at.height)
    }

    fun DrawScope.draw(color: Color, round: Dp) {
        val spot = spot()
        // On "Kabar" no tab is open, so the pill fades where it stood.
        drawRoundRect(color, spot.topLeft, spot.size, CornerRadius(round.toPx()), alpha = shares.fold(0f) { sum, it -> sum + it.value }.coerceIn(0f, 1f))
    }
}

/** No bounce and about a quarter of a second: this is tapped all day. With animations off in the phone's settings it is simply there. */
@Composable
private fun rememberPill(tab: Tab?): GlidingPill {
    val shares = Tab.entries.map { animateFloatAsState(if (it == tab) 1f else 0f, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow), label = "tab") }
    return remember { GlidingPill(shares) }
}

/** The mark takes its colour while it is drawn, from where the pill is at that moment. */
@Composable
private fun Mark(item: Tab, chosen: Boolean, name: String?, resting: Color, share: () -> Float) {
    val open = colors.onChosen
    Icon(rememberVectorPainter(item.icon(chosen)), tint = { lerp(resting, open, share()) }, contentDescription = name, modifier = Modifier.size(24.dp))
}

/** Phone: icons in a floating pill, the open tab also by name. */
@Composable
fun TabBar(tab: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val pill = RoundedCornerShape(31.dp)
    val glide = rememberPill(tab)
    val ground = colors.chosen
    val icon = with(LocalDensity.current) { Rect(Offset(15.dp.toPx(), 12.dp.toPx()), Size(24.dp.toPx(), 24.dp.toPx())) }
    Row(
        modifier
            .shade(pill, Fixed.shade, 0.28f, 12.dp, 26.dp, (-10).dp)
            .clip(pill)
            .background(colors.bar)
            .border(1.dp, colors.barLine, pill)
            .padding(7.dp)
            .selectableGroup()
            .drawBehind { with(glide) { draw(ground, 24.dp) } },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Tab.entries.forEachIndexed { i, item ->
            val chosen = item == tab
            Row(
                Modifier
                    .onPlaced { glide.placed(i, it.boundsInParent()) }
                    .clip(RoundedCornerShape(24.dp))
                    .selectable(chosen, interactionSource = null, indication = null, role = Role.Tab) { onSelect(item) }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 15.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Mark(item, chosen, item.label, colors.body) { glide.under(i, icon) }
                // The icon says the name already, so the word that opens beside it is only for the eye.
                Text(item.label, Modifier.clearAndSetSemantics {}.opensWith { glide.share(i) }, style = Type.tab, color = colors.onChosen, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** Takes only a share of its width, and shows only that share. */
private fun Modifier.opensWith(share: () -> Float): Modifier = clipToBounds().layout { measurable, constraints ->
    val word = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
    val gap = 8.dp.roundToPx()
    layout(((word.width + gap) * share()).roundToInt(), word.height) { word.placeWithLayer(gap, 0) { alpha = share() } }
}

/** Tablet: the same four places, standing at the left edge with every name shown. */
@Composable
fun Rail(tab: Tab?, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val pill = RoundedCornerShape(40.dp)
    val glide = rememberPill(tab)
    val ground = colors.chosen
    val density = LocalDensity.current
    val icon = with(density) { Rect(Offset(16.dp.toPx(), 6.dp.toPx()), Size(24.dp.toPx(), 24.dp.toPx())) }
    Column(
        modifier
            .width(80.dp)
            .shade(pill, Fixed.railShade, 0.14f, 8.dp, 24.dp, 0.dp)
            .clip(pill)
            .background(colors.bar)
            .border(1.dp, colors.railLine, pill)
            .padding(vertical = 8.dp)
            .selectableGroup()
            .drawBehind { with(glide) { draw(ground, 18.dp) } },
    ) {
        Tab.entries.forEachIndexed { i, item ->
            val chosen = item == tab
            Column(
                Modifier
                    .width(80.dp)
                    .onPlaced { with(density) { glide.placed(i, Rect(Offset(12.dp.toPx(), it.positionInParent().y + 8.dp.toPx()), Size(56.dp.toPx(), 36.dp.toPx()))) } }
                    .selectable(chosen, interactionSource = null, indication = null, role = Role.Tab) { onSelect(item) }
                    .heightIn(min = 72.dp)
                    .padding(top = 8.dp, bottom = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(Modifier.size(56.dp, 36.dp), contentAlignment = Alignment.Center) {
                    Mark(item, chosen, null, colors.text) { glide.under(i, icon) }
                }
                GrowsAtMost(1.15f) {
                    Text(
                        item.label,
                        style = if (chosen) Type.railChosen else Type.rail,
                        color = if (chosen) colors.text else colors.muted,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
