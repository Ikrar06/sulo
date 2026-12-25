package dev.ikrar.sulo.coba

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.NewsOpens
import dev.ikrar.sulo.shared.NewsRow
import dev.ikrar.sulo.shared.NewsShow
import dev.ikrar.sulo.shared.NewsSkeleton
import dev.ikrar.sulo.shared.NewsState
import dev.ikrar.sulo.shared.NewsTexts

/** The two filters and the bell. Both filters open the same sheet. */
@Composable
fun NewsControls(state: NewsState, modifier: Modifier, onFilter: () -> Unit, onNotices: () -> Unit) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        // Two long names share the room, so the bell always stays in sight.
        SharedRoom(Modifier.weight(1f), 8.dp, short = {
            Pills(state, if (state.category == null) NewsTexts.KINDS_SHORT else state.categoryLabel, if (state.courseId == null) NewsTexts.COURSES_SHORT else state.courseLabel, onFilter)
        }) { Pills(state, state.categoryLabel, state.courseLabel, onFilter) }
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onNotices), contentAlignment = Alignment.CenterEnd) {
            Box(Modifier.size(40.dp).background(colors.card, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.bell, contentDescription = NewsTexts.NOTICES, tint = colors.text, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun Pills(state: NewsState, kind: String, course: String, onFilter: () -> Unit) {
    DropPill(kind, onFilter)
    if (state.courses.isNotEmpty() || state.shows == NewsShow.LOADING) DropPill(course, onFilter)
}

/**
 * At most two in a row, each as wide as it likes. When that is too much the `short` ones take their place, and when
 * those do not fit either, only the longer one gives way.
 */
@Composable
private fun SharedRoom(modifier: Modifier, gap: Dp, short: @Composable () -> Unit, content: @Composable () -> Unit) = Layout(listOf(content, short), modifier) { (full, brief), room ->
    val space = gap.roundToPx()
    val free = room.maxWidth - space * (full.size - 1)
    val parts = if (full.sumOf { it.maxIntrinsicWidth(room.maxHeight) } <= free) full else brief
    val wished = parts.map { it.maxIntrinsicWidth(room.maxHeight) }
    val half = free / parts.size.coerceAtLeast(1)
    val placed = parts.mapIndexed { i, part ->
        val others = wished.sum() - wished[i]
        part.measure(room.copy(minWidth = 0, maxWidth = maxOf(half, free - others).coerceAtLeast(0)))
    }
    layout(room.maxWidth, placed.maxOfOrNull { it.height } ?: 0) {
        var x = 0
        placed.forEach {
            it.placeRelative(x, 0)
            x += it.width + space
        }
    }
}

@Composable
private fun DropPill(label: String, onClick: () -> Unit) {
    // The pill is 38 high; the touch area around it is 48.
    Box(Modifier.clickable(interactionSource = null, indication = null, role = Role.Button, onClickLabel = NewsTexts.FILTER, onClick = onClick).heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier.clip(CircleShape).background(colors.card).heightIn(min = 38.dp).padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NameText(label, Modifier.weight(1f, fill = false), style = Type.time, color = colors.text, maxLines = 1)
            Icon(Icons.down, contentDescription = null, tint = colors.text, modifier = Modifier.size(16.dp))
        }
    }
}

/** A day's heading. The first one also carries "Tandai dibaca", and keeps its height when that goes. */
@Composable
fun NewsHeading(title: String, edge: Dp, first: Boolean, onMarkAll: (() -> Unit)?, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(start = edge, top = if (first) 11.dp else 14.dp, end = edge - 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f).semantics { heading() }, style = Type.section, color = colors.text)
        if (onMarkAll != null) {
            Box(
                // Reaches past the heading, which stays as tall as the others.
                Modifier.height(22.dp).wrapContentHeight(unbounded = true).clip(CircleShape).clickable(role = Role.Button, onClick = onMarkAll).heightIn(min = 40.dp).padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) { Text(NewsTexts.MARK_ALL, style = Type.timeDone, color = colors.muted) }
        }
    }
}

@Composable
fun NewsLine(row: NewsRow, edge: Dp, chosen: Boolean, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val ground = if (row.opens == NewsOpens.NOTHING) {
        modifier.fillMaxWidth().padding(horizontal = edge).semantics(mergeDescendants = true) { selected = false }
    } else {
        modifier.rowGround(edge, chosen, onOpen)
    }
    Row(ground.heightIn(min = 62.dp), horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(artOf(row.icon)), contentDescription = null, modifier = Modifier.size(46.dp))
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            NameText(row.title, style = Type.row, color = colors.text, maxLines = 2)
            NameText(row.line, style = Type.caption, color = colors.muted, maxLines = 2)
        }
        if (row.unread) Spacer(Modifier.size(10.dp).background(Fixed.due, CircleShape).semantics { contentDescription = NewsTexts.UNREAD })
    }
}

/** Swipe an unread row left to mark it read; a screen reader has the same as an action of the row. */
@Composable
fun SwipeToRead(unread: Boolean, onRead: () -> Unit, modifier: Modifier = Modifier, content: @Composable (Modifier) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val read = {
        haptics.performHapticFeedback(HapticFeedbackType.ToggleOn)
        onRead()
    }
    SwipeAct(NewsTexts.READ, read, modifier, enabled = unread, across = true) { moved ->
        content(
            if (!unread) moved else moved.semantics {
                customActions = listOf(CustomAccessibilityAction(NewsTexts.MARK_ALL) {
                    read()
                    true
                })
            },
        )
    }
}

/** The page's own shape while nothing has been read yet. */
@Composable
fun NewsBones(edge: Dp) {
    val sheen = rememberSheen()
    val tones = listOf(colors.bone, colors.boneLight, colors.bone)
    Column(
        Modifier.fillMaxWidth().clearAndSetSemantics {
            contentDescription = NewsTexts.LOADING
            liveRegion = LiveRegionMode.Polite
        },
    ) {
        NewsSkeleton.groups.forEachIndexed { i, rows ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = edge).padding(top = if (i == 0) 11.dp else 14.dp).height(24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Bone(if (i == 0) 56.dp else 104.dp, 13.dp, sheen, tones)
                if (i == 0) Bone(93.dp, 10.dp, sheen, tones)
            }
            rows.forEach { row ->
                Row(Modifier.fillMaxWidth().height(62.dp).padding(horizontal = edge), verticalAlignment = Alignment.CenterVertically) {
                    Bone(42.dp, 42.dp, sheen, tones, Modifier.padding(start = 2.dp, end = 15.dp), 13.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.5.dp)) {
                        Bone(row.title.dp, 12.dp, sheen, tones)
                        Bone(row.line.dp, 10.dp, sheen, tones)
                    }
                    if (row.dot) Bone(10.dp, 10.dp, sheen, tones)
                }
            }
        }
    }
}

/** Nothing under these filters. */
@Composable
fun NewsNoMatch(hint: String, onClear: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(NewsTexts.NO_MATCH, Modifier.semantics { heading() }, style = Type.emptyTitle, color = colors.text, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Text(hint, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.emptyHint, color = colors.muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Box(
            Modifier.padding(top = 8.dp).clip(RoundedCornerShape(26.dp)).background(colors.card).clickable(role = Role.Button, onClick = onClear).heightIn(min = 48.dp).padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) { Text(NewsTexts.CLEAR, style = Type.row, color = colors.text) }
    }
}
