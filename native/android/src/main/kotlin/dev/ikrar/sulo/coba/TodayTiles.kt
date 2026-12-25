package dev.ikrar.sulo.coba

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.DayTile
import dev.ikrar.sulo.shared.SemesterPart
import dev.ikrar.sulo.shared.SemesterTile
import dev.ikrar.sulo.shared.StudyTile
import dev.ikrar.sulo.shared.TodayState
import dev.ikrar.sulo.shared.TodayTexts
import dev.ikrar.sulo.shared.WeekPart

val BoxShape = RoundedCornerShape(26.dp)

/** IPK and MKPK, covered until the student asks. On a tablet the semester's two numbers stand in the same row. */
@Composable
fun StudyPart(state: TodayState, calls: TodayCalls, edge: Dp, wide: Boolean, inFour: Boolean) {
    Column(Modifier.fillMaxWidth()) {
        LineWithLink(TodayTexts.STUDY, TodayTexts.ALL, edge, calls.toStudy)
        val more = if (wide) state.semester?.tiles.orEmpty() else emptyList()
        val tiles = buildList<@Composable (Modifier) -> Unit> {
            state.study.forEachIndexed { i, tile -> add { StudyTileView(tile, it, eye = i == 0, state.studyShown, calls.store::toggleStudy) } }
            more.forEach { tile -> add { SemesterTileView(tile, it) } }
        }
        Tiles(tiles, if (inFour) 4 else 2, Modifier.padding(start = edge, top = 4.dp, end = edge))
    }
}

/** Rows of tiles, all of one row as tall as its tallest. */
@Composable
private fun Tiles(tiles: List<@Composable (Modifier) -> Unit>, columns: Int, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        tiles.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { it(Modifier.weight(1f).fillMaxHeight()) }
            }
        }
    }
}

@Composable
private fun StudyTileView(tile: StudyTile, modifier: Modifier, eye: Boolean, shown: Boolean, onEye: () -> Unit) {
    Box(modifier.clip(BoxShape).background(colors.card)) {
        Column(Modifier.fillMaxHeight().padding(start = 17.dp, top = 15.dp, end = 17.dp, bottom = 17.dp).semantics(mergeDescendants = true) {}) {
            Text(tile.label, style = Type.tileLabel, color = colors.muted, maxLines = 1)
            if (tile.value.isEmpty()) Covered(tile.spoken) else BigNumber(tile.value)
            NameText(tile.line, style = Type.caption, color = colors.muted, maxLines = 2)
            Spacer(Modifier.weight(1f))
            ShareBar(tile.share)
        }
        if (eye) {
            Box(
                Modifier.align(Alignment.TopEnd).size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onEye),
                contentAlignment = Alignment.Center,
            ) { Icon(if (shown) Icons.show else Icons.hide, if (shown) TodayTexts.HIDE else TodayTexts.SHOW, Modifier.size(19.dp), tint = colors.text) }
        }
    }
}

/** Three dots where the number will be, as tall as it is, so nothing moves when it comes. */
@Composable
private fun Covered(spoken: String) {
    Box(Modifier.clearAndSetSemantics { contentDescription = spoken }, contentAlignment = Alignment.CenterStart) {
        Text(" ", Modifier.padding(vertical = 3.dp), style = Type.tileValue)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { repeat(3) { Spacer(Modifier.size(10.dp).background(colors.text, CircleShape)) } }
    }
}

/** "8 SKS": the number large, its unit small beside it. */
@Composable
private fun BigNumber(value: String) {
    val unit = Type.tileUnit.toSpanStyle()
    Text(
        buildAnnotatedString {
            append(value.substringBefore(' '))
            if (' ' in value) withStyle(unit) { append(" " + value.substringAfter(' ')) }
        },
        Modifier.padding(vertical = 3.dp),
        // "Sekarang" is a word, not a number: at this size it would not fit.
        style = if (value.first().isDigit()) Type.tileValue else Type.figure.copy(lineHeight = Type.tileValue.lineHeight),
        color = colors.text,
        maxLines = 1,
        softWrap = false,
    )
}

@Composable
private fun ShareBar(share: Float) {
    val track = colors.dash
    val fill = colors.tileFill
    Spacer(
        Modifier.padding(top = 11.dp).fillMaxWidth().height(7.dp).drawBehind {
            val round = CornerRadius(size.height / 2)
            drawRoundRect(track, cornerRadius = round)
            if (share > 0f) drawRoundRect(fill, size = Size(maxOf(size.height, size.width * share.coerceAtMost(1f)), size.height), cornerRadius = round)
        },
    )
}

@Composable
private fun SemesterTileView(tile: SemesterTile, modifier: Modifier) {
    Column(modifier.clip(BoxShape).background(colors.card).padding(start = 17.dp, top = 15.dp, end = 17.dp, bottom = 17.dp).semantics(mergeDescendants = true) {}) {
        NameText(tile.label, style = Type.tileLabel, color = colors.muted, maxLines = 1)
        BigNumber(tile.value)
        NameText(tile.line, style = Type.caption, color = colors.muted, maxLines = 3)
        if (tile.more.isNotEmpty()) NameText(tile.more, style = Type.caption, color = colors.muted, maxLines = 2)
    }
}

/** The weeks as blocks: gone, now, to come, with an orange foot under the exam weeks. */
@Composable
fun SemesterView(part: SemesterPart, edge: Dp, tiles: Boolean) {
    Column(Modifier.fillMaxWidth().padding(horizontal = edge)) {
        SectionLine(TodayTexts.SEMESTER, part.count, Modifier.padding(bottom = 10.dp))
        val c = colors
        // The words at the end of the heading say the same.
        Spacer(
            Modifier.fillMaxWidth().height(22.dp).clearAndSetSemantics {}.drawBehind {
                val gap = 4.dp.toPx()
                val block = Size((size.width - gap * (part.weeks.size - 1)) / part.weeks.size, size.height)
                val foot = 6.dp.toPx()
                part.weeks.forEachIndexed { i, week ->
                    val at = Offset(i * (block.width + gap), 0f)
                    val round = CornerRadius(minOf(6.dp.toPx(), block.width / 2))
                    val ground = when (week.part) {
                        WeekPart.PAST -> c.weekPast
                        WeekPart.NOW -> c.weekNow
                        WeekPart.AHEAD -> c.weekAhead
                    }
                    drawRoundRect(ground, at, block, round)
                    if (week.exam) {
                        val shape = Path().apply { addRoundRect(RoundRect(at.x, at.y, at.x + block.width, at.y + block.height, round)) }
                        clipPath(shape) { drawRect(Fixed.due, Offset(at.x, size.height - foot), Size(block.width, foot)) }
                    }
                }
            },
        )
        if (tiles) Tiles(part.tiles.map<SemesterTile, @Composable (Modifier) -> Unit> { tile -> { SemesterTileView(tile, it) } }, 2, Modifier.padding(top = 12.dp))
    }
}

@Composable
fun DaysPart(state: TodayState, calls: TodayCalls, modifier: Modifier) {
    Column(modifier.fillMaxWidth()) {
        SectionLine(TodayTexts.DAYS, state.daysCount, Modifier.padding(bottom = 10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { state.days.forEach { DayTileView(it, Modifier.weight(1f)) { calls.openDay(it.key) } } }
    }
}

/** The same seven days on a glass card, for the tablet's sky. */
@Composable
fun DaysOnSky(state: TodayState, calls: TodayCalls, modifier: Modifier) = OnSky {
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(colors.cardGlass).padding(16.dp)) { DaysPart(state, calls, Modifier) }
}

@Composable
private fun DayTileView(day: DayTile, modifier: Modifier, onClick: () -> Unit) {
    val dot = colors.dayDot
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (day.today) colors.chosen else colors.card)
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = day.spoken
                role = Role.Button
                onClick { onClick(); true }
            }
            .drawBehind {
                val step = 10.dp.toPx()
                val from = size.width / 2 - step * (day.dots - 1) / 2
                repeat(day.dots) { drawCircle(dot, 3.dp.toPx(), Offset(from + it * step, size.height - 13.dp.toPx())) }
            }
            .heightIn(min = 74.dp)
            .padding(top = 11.dp, bottom = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GrowsAtMost(1.25f) { Text(day.name, style = Type.dayName, color = if (day.today) colors.onChosenHint else colors.muted, maxLines = 1, softWrap = false, textAlign = TextAlign.Center) }
        Text(day.number, style = Type.section, color = if (day.today) colors.onChosen else colors.text, maxLines = 1, textAlign = TextAlign.Center)
    }
}
