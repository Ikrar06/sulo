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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.CourseGrade
import dev.ikrar.sulo.shared.MkpkPart
import dev.ikrar.sulo.shared.SemesterGrades
import dev.ikrar.sulo.shared.StudyTexts

/** The large number on the sky, or three dots as tall as it. */
@Composable
fun GradeHero(value: String, spoken: String, modifier: Modifier = Modifier) {
    Box(modifier.clearAndSetSemantics { contentDescription = spoken }, contentAlignment = Alignment.CenterStart) {
        GrowsAtMost(1.15f) { Text(value.ifEmpty { " " }, style = Type.gradeHero, color = colors.text, maxLines = 1, softWrap = false) }
        if (value.isEmpty()) Dots(3, 12.dp, 8.4.dp, colors.text)
    }
}

/** One semester's courses. [columns]: two on a tablet. */
@Composable
fun GradesOf(semester: SemesterGrades, columns: Int = 1) {
    SectionLine(semester.title, if (columns == 1) semester.line else semester.count)
    val half = (semester.rows.size + columns - 1) / columns
    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(34.dp)) {
        semester.rows.chunked(half.coerceAtLeast(1)).forEach { rows ->
            Column(Modifier.weight(1f)) { rows.forEachIndexed { i, row -> GradeRow(row, last = i == rows.lastIndex) } }
        }
    }
}

@Composable
private fun GradeRow(row: CourseGrade, last: Boolean) {
    val ink = if (row.counted) colors.text else colors.muted
    Row(
        Modifier.fillMaxWidth().ruled(!last).heightIn(min = 46.dp).padding(vertical = 8.dp).clearAndSetSemantics { contentDescription = row.spoken },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            NameText(row.name, style = Type.input, color = ink, maxLines = 2)
            if (row.note.isNotEmpty()) Text(row.note, style = Type.caption, color = colors.muted)
        }
        Text(row.credits, Modifier.padding(start = 12.dp), style = Type.timeDone, color = colors.muted, maxLines = 1)
        Box(Modifier.width(44.dp), contentAlignment = Alignment.CenterEnd) {
            if (row.letter.isEmpty()) Dots(2, 6.dp, 4.2.dp, ink) else Text(row.letter, style = Type.heading, color = ink, textAlign = TextAlign.End, maxLines = 1)
        }
    }
}

/** A hairline under a row, but not under the last one. */
@Composable
fun Modifier.ruled(on: Boolean): Modifier {
    val rule = colors.rule
    return if (!on) this else drawBehind { drawLine(rule, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
}

/** [wide]: the ring already says SKS, and beside it a narrow sheet has no room to say it on every line. */
@Composable
fun MkpkView(part: MkpkPart, adviser: String, onOffers: () -> Unit, wide: Boolean = false) {
    SectionLine(StudyTexts.MKPK, part.load)
    Row(Modifier.padding(top = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (wide) 18.dp else 22.dp)) {
        CreditRing(part)
        Column(Modifier.weight(1f)) { part.lines.forEach { ValueLine(it.label, if (wide) it.value.substringBefore(' ') else it.value, tall = false) } }
    }
    if (part.offered.isNotEmpty()) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOffers).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(StudyTexts.OFFERED, Modifier.weight(1f), style = Type.fact, color = colors.muted)
            Text(part.offered, style = Type.small, color = colors.text)
            Icon(Icons.next, contentDescription = null, tint = colors.muted, modifier = Modifier.size(16.dp))
        }
    }
    if (adviser.isNotEmpty()) ValueLine(StudyTexts.ADVISER, adviser, tall = true)
}

@Composable
private fun ValueLine(label: String, value: String, tall: Boolean) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = if (tall) 42.dp else 29.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, Modifier.weight(1f), style = Type.fact, color = colors.muted)
        // A number keeps its own width; a long name gives way.
        if (tall) {
            NameText(value, Modifier.widthIn(max = 220.dp), style = Type.small, color = colors.text, maxLines = 2)
        } else {
            Text(value, style = Type.cardTitle, color = colors.text, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun CreditRing(part: MkpkPart) {
    val track = colors.track
    val fill = rememberFill("mkpk")
    Column(
        Modifier.size(104.dp).clearAndSetSemantics { contentDescription = "${part.done} SKS di transkrip, ${part.load}" }.drawBehind {
            val line = 10.dp.toPx()
            val box = Size(size.width - line, size.height - line)
            val from = Offset(line / 2, line / 2)
            drawArc(track, 0f, 360f, false, from, box, style = Stroke(line))
            if (part.share > 0f) drawArc(Fixed.point, -90f, 360f * part.share * fill(), false, from, box, style = Stroke(line, cap = StrokeCap.Butt))
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        GrowsAtMost(1.1f) {
            Text(part.done, style = Type.ringValue, color = colors.text, maxLines = 1)
            Text(StudyTexts.CREDITS, style = Type.momentHint, color = colors.muted, maxLines = 1)
        }
    }
}

/** Where it comes from and whom to ask, with the way to a newer reading right under it. */
@Composable
fun SourceLines(source: String, onUpdate: () -> Unit) {
    Text(source, Modifier.padding(top = 8.dp), style = Type.caption.copy(lineHeight = Type.body.lineHeight), color = colors.muted)
    Box(Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onUpdate).heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
        Text(StudyTexts.UPDATE, style = Type.small, color = colors.link)
    }
}

@Composable
fun ToolRow(art: Int, title: String, hint: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 66.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        Image(painterResource(art), contentDescription = null, modifier = Modifier.size(46.dp))
        TwoLines(title, hint, Modifier.weight(1f))
        Icon(Icons.next, contentDescription = null, tint = colors.muted, modifier = Modifier.size(16.dp))
    }
}

/** The page's own shape while the grades are read from the phone. */
@Composable
fun StudyBones() {
    val sheen = rememberSheen()
    val tones = listOf(colors.bone, colors.boneLight, colors.bone)
    Column(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = StudyTexts.LOADING }) {
        Bone(150.dp, 13.dp, sheen, tones, Modifier.padding(vertical = 5.dp))
        Row(Modifier.padding(top = 22.dp).fillMaxWidth()) { Bone(346.dp, 200.dp, sheen, tones, Modifier.weight(1f), radius = 22.dp) }
        Row(Modifier.padding(top = 14.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(4) { Bone(80.dp, 68.dp, sheen, tones, Modifier.weight(1f), radius = 18.dp) }
        }
        Spacer(Modifier.height(24.dp))
        listOf(150, 118, 176, 132, 160).forEach { width ->
            Row(Modifier.height(46.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Bone(width.dp, 12.dp, sheen, tones)
                Bone(62.dp, 12.dp, sheen, tones)
            }
        }
    }
}

/** The second sheet on a tablet, silent because the first one already says it is loading. */
@Composable
fun SideBones() {
    val sheen = rememberSheen()
    val tones = listOf(colors.bone, colors.boneLight, colors.bone)
    Column(Modifier.fillMaxWidth().clearAndSetSemantics { }) {
        Bone(118.dp, 13.dp, sheen, tones, Modifier.padding(vertical = 5.dp))
        Spacer(Modifier.height(14.dp))
        listOf(112, 138, 90, 126).forEach { width ->
            Row(Modifier.height(52.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Bone(width.dp, 12.dp, sheen, tones)
                Bone(95.dp, 44.dp, sheen, tones, radius = 22.dp)
            }
        }
        Row(Modifier.padding(top = 10.dp).fillMaxWidth()) { Bone(290.dp, 52.dp, sheen, tones, Modifier.weight(1f), radius = 26.dp) }
    }
}
