package dev.ikrar.sulo.coba

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.Band
import dev.ikrar.sulo.shared.CalendarState
import dev.ikrar.sulo.shared.CalendarStore
import dev.ikrar.sulo.shared.CalendarTexts
import dev.ikrar.sulo.shared.DayCell
import kotlinx.coroutines.launch

/** Figma's two sizes of the same grid. */
private enum class GridSize(val cell: Dp, val top: Dp, val gap: Dp, val dot: Dp, val dotGap: Dp, val end: Dp, val round: Dp, val tile: Dp) {
    PHONE(45.dp, 9.dp, 5.5.dp, 5.dp, 3.dp, 6.dp, 15.dp, 42.dp),
    TABLET(78.dp, 21.dp, 16.4.dp, 8.7.dp, 5.dp, 6.dp, 26.dp, 72.8.dp),
}

/** The months side by side, so the next one can be pulled in with a finger. */
@Composable
fun MonthPager(store: CalendarStore, state: CalendarState, edge: Dp, large: Boolean) {
    val size = if (large) GridSize.TABLET else GridSize.PHONE
    // Far more months than anyone turns, with the one that is open in the middle.
    val base = remember { state.month - REACH }
    val pager = rememberPagerState(REACH) { 2 * REACH + 1 }
    LaunchedEffect(state.month) {
        val page = state.month - base
        if (page != pager.settledPage) pager.animateScrollToPage(page)
    }
    // Only a swipe tells the store. The arrows told it already, and answering them would undo a second tap.
    LaunchedEffect(pager) {
        var byHand = false
        launch { pager.interactionSource.interactions.collect { if (it is DragInteraction.Start) byHand = true } }
        // Asked only once the page rests: while it still glides, the finger's month is not decided yet.
        snapshotFlow { pager.isScrollInProgress to pager.settledPage }.collect { (moving, page) ->
            if (!moving && byHand) {
                byHand = false
                store.turnTo(base + page)
            }
        }
    }
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = edge).clearAndSetSemantics {}) {
            CalendarTexts.weekdays.forEach {
                Text(it, Modifier.weight(1f).padding(bottom = if (large) 20.dp else 8.dp), style = if (large) Type.tab else Type.mark, color = colors.muted, textAlign = TextAlign.Center, maxLines = 1)
            }
        }
        HorizontalPager(pager, Modifier.fillMaxWidth().animateContentSize(), verticalAlignment = Alignment.Top, key = { it }) { page ->
            val weeks = if (base + page == state.month) state.weeks else remember(state, page) { store.month(base + page) }
            Column(Modifier.padding(horizontal = edge)) {
                weeks.forEach { week ->
                    Row { week.forEach { day -> Day(day, size, Modifier.weight(1f)) { store.choose(day.key) } } }
                }
            }
        }
    }
}

private const val REACH = 240

@Composable
private fun Day(day: DayCell, size: GridSize, modifier: Modifier, onChoose: () -> Unit) {
    val round = RoundedCornerShape(size.round)
    Box(
        modifier
            .then(bandShape(day.band, size.round)?.let { Modifier.background(colors.examGround, it) } ?: Modifier)
            .heightIn(min = size.cell)
            .semantics(mergeDescendants = true) { contentDescription = day.spoken }
            .selectable(day.chosen, interactionSource = null, indication = null, role = Role.Button, onClick = onChoose),
        contentAlignment = Alignment.TopCenter,
    ) {
        val ground = when {
            day.chosen -> Modifier.clip(round).background(Fixed.chosenDay)
            day.today -> Modifier.border(1.5.dp, Fixed.point, round)
            else -> Modifier
        }
        Column(
            Modifier.widthIn(max = size.tile).fillMaxWidth().then(ground).heightIn(min = size.cell).padding(top = size.top, bottom = size.end).clearAndSetSemantics {},
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(day.number, style = if (size == GridSize.TABLET) Type.dayWide else Type.heading, color = ink(day), maxLines = 1)
            if (day.dots > 0) {
                Row(Modifier.padding(top = size.gap), horizontalArrangement = Arrangement.spacedBy(size.dotGap)) {
                    repeat(day.dots) { Spacer(Modifier.size(size.dot).background(if (day.chosen) Color.White else Fixed.due, CircleShape)) }
                }
            }
        }
    }
}

@Composable
private fun ink(day: DayCell): Color = when {
    day.chosen -> Color.White
    day.today -> colors.link
    day.band != Band.NONE -> colors.examInk
    day.holiday -> colors.late
    day.inMonth -> colors.text
    else -> colors.muted
}

private fun bandShape(band: Band, round: Dp): RoundedCornerShape? = when (band) {
    Band.NONE -> null
    Band.ALONE -> RoundedCornerShape(round)
    Band.FIRST -> RoundedCornerShape(topStart = round, bottomStart = round)
    Band.MIDDLE -> RoundedCornerShape(0.dp)
    Band.LAST -> RoundedCornerShape(topEnd = round, bottomEnd = round)
}
