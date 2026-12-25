package dev.ikrar.sulo.coba

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ikrar.sulo.shared.CalendarSkeleton
import dev.ikrar.sulo.shared.CalendarTexts
import dev.ikrar.sulo.shared.DatedRow
import dev.ikrar.sulo.shared.DaySection
import dev.ikrar.sulo.shared.TimedKind
import dev.ikrar.sulo.shared.TimedRow

@Composable
fun DayHeading(title: String, modifier: Modifier = Modifier) {
    Text(title, modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite }, style = Type.section, color = colors.text)
}

/** A day's classes and deadlines on their line, then what lasts the whole day. */
@Composable
fun DayRows(calls: CalendarCalls, day: DaySection, emptyHint: String, edge: Dp) {
    Column(Modifier.padding(top = 8.dp)) {
        if (day.empty && emptyHint.isNotEmpty()) Nothing(emptyHint)
        day.timed.forEachIndexed { i, row -> Timed(calls, row, edge, first = i == 0, last = i == day.timed.lastIndex) }
        day.dated.forEach { Dated(it, edge) }
        day.ahead?.let {
            SectionLine(CalendarTexts.AHEAD, day.aheadIn, Modifier.padding(start = edge, top = 20.dp, end = edge, bottom = 4.dp))
            Dated(it, edge)
        }
    }
}

@Composable
private fun Nothing(hint: String) {
    Column(
        Modifier.fillMaxWidth().padding(start = 24.dp, top = 44.dp, end = 24.dp, bottom = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(CalendarTexts.NOTHING, style = Type.emptyTitle, color = colors.text, textAlign = TextAlign.Center)
        Text(hint, style = Type.emptyHint, color = colors.muted, textAlign = TextAlign.Center)
    }
}

/** The time column grows with the words in it; the dot and the title keep their distance to it. */
@Composable
private fun timeWidth(): Dp = with(LocalDensity.current) { 15.sp.toDp() * (50f / 15f) }

@Composable
private fun Timed(calls: CalendarCalls, row: TimedRow, edge: Dp, first: Boolean, last: Boolean) {
    TimedLine(row.time, row.title, row.line, row.kind, edge, first, last, row.now, { calls.open(row) }, mark = { if (row.now) Mark(CalendarTexts.NOW, colors.tick, Color.White) }) {
        if (row.kind == TimedKind.DEADLINE) AddToCalendar(row) { calls.ask(CalendarSheet.Add(row.target)) }
    }
}

/** One moment on the line of a day: its time, its dot, its words, and what stands at the [end]. [mark]: beside the words, or under them when the letters are large. */
@Composable
fun TimedLine(
    clock: String, title: String, words: String, kind: TimedKind, edge: Dp, first: Boolean, last: Boolean, now: Boolean = false, onClick: () -> Unit,
    mark: @Composable () -> Unit, end: @Composable () -> Unit = {},
) {
    val large = largeText()
    val inset = 12.dp
    val time = timeWidth()
    val line = colors.dash
    val ring = colors.page
    val dot = if (kind == TimedKind.CLASS) Fixed.point else Fixed.due
    // Read while drawing: the middle of the dot, counted from the row's own ground.
    val at = inset + time + 13.dp
    Row(
        Modifier
            .padding(horizontal = edge - inset)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .then(if (now) Modifier.background(colors.nowGround) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .drawBehind {
                val x = at.toPx()
                val middle = size.height / 2
                if (!first) drawLine(line, Offset(x, 0f), Offset(x, middle), 2.dp.toPx())
                if (!last) drawLine(line, Offset(x, middle), Offset(x, size.height), 2.dp.toPx())
                drawCircle(ring, 10.dp.toPx(), Offset(x, middle))
                drawCircle(dot, 6.dp.toPx(), Offset(x, middle))
            }
            .heightIn(min = 56.dp)
            .padding(horizontal = inset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(clock, Modifier.width(time), style = Type.tab, color = colors.text, maxLines = 1, softWrap = false)
        Column(Modifier.weight(1f).padding(start = 34.dp, end = 10.dp, top = 6.dp, bottom = 6.dp)) {
            NameText(title, style = Type.row, color = colors.text, maxLines = if (large) 3 else 2)
            if (words.isNotEmpty()) NameText(words, style = Type.caption, color = colors.muted, maxLines = if (large) 2 else 1)
            if (large) mark()
        }
        if (!large) mark()
        end()
    }
}

/** 40 to look at, 48 to touch. */
@Composable
private fun AddToCalendar(row: TimedRow, onClick: () -> Unit) {
    Box(
        // The larger touch area reaches past the edge, so the circle itself stays on it.
        Modifier.offset(x = 4.dp).size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Tambah ${row.title} ke kalender" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(40.dp).background(colors.card, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.calendarAdd, contentDescription = null, tint = colors.text, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
fun Dated(row: DatedRow, edge: Dp) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 62.dp).padding(horizontal = edge).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(R.drawable.calendar_glass), contentDescription = null, modifier = Modifier.size(46.dp))
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(row.title, style = Type.row, color = colors.text)
            Text(row.line, style = Type.caption, color = colors.muted)
        }
    }
}

/** The shape of [days] days while nothing has been read yet. */
@Composable
fun DayBones(modifier: Modifier, edge: Dp, days: Int, spoken: Boolean) {
    val sheen = rememberSheen()
    val tones = listOf(colors.bone, colors.boneLight, colors.bone)
    val time = timeWidth()
    Column(
        modifier.fillMaxWidth().clipToBounds().clearAndSetSemantics {
            if (spoken) {
                contentDescription = CalendarTexts.LOADING
                liveRegion = LiveRegionMode.Polite
            }
        },
    ) {
        CalendarSkeleton.days.take(days).forEachIndexed { i, day ->
            Row(
                Modifier.fillMaxWidth().padding(start = edge, top = if (i == 0) 0.dp else 14.dp, end = edge).height(22.dp),
                Arrangement.SpaceBetween, Alignment.CenterVertically,
            ) {
                Bone(day.title.dp, 13.dp, sheen, tones)
                Bone(day.date.dp, 10.4.dp, sheen, tones)
            }
            Column(Modifier.padding(top = 8.dp)) {
                day.rows.forEach { row ->
                    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = edge), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(time + 7.dp)) { Bone(38.dp, 10.8.dp, sheen, tones) }
                        Bone(12.dp, 12.dp, sheen, tones)
                        Column(Modifier.weight(1f).padding(start = 15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Bone(row.name.dp, 11.9.dp, sheen, tones)
                            Bone(row.line.dp, 10.1.dp, sheen, tones)
                        }
                        if (row.pill) Bone(83.dp, 29.dp, sheen, tones)
                        if (row.button) Bone(40.dp, 40.dp, sheen, tones)
                    }
                }
            }
        }
    }
}
