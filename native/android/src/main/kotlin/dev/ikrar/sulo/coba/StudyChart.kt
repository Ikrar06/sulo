package dev.ikrar.sulo.coba

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.GradeAxis
import dev.ikrar.sulo.shared.SemesterPick
import dev.ikrar.sulo.shared.StudyState
import dev.ikrar.sulo.shared.StudyTexts

private val ChartHeight = 236.dp
private val AxisWidth = 28.dp
private val CardGap = 8.dp
private val CapsuleGap = 4.dp

/** Up to here every semester has its capsule on a phone's width; more of them scroll. */
private const val MOST_CAPSULES = 10
private val CapsuleWidth = 28.4.dp

/** The line of the IPK with the semesters under it. Every point stands over the middle of its semester. */
@Composable
fun GradeChart(state: StudyState, wide: Boolean, onChoose: (String) -> Unit, onShow: () -> Unit) {
    if (state.covered) {
        Column {
            CoveredChart(onShow)
            Spacer(Modifier.height(14.dp))
            SemesterPicker(state, wide, onChoose)
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val room = maxWidth
        val scrolls = state.narrow && state.semesters.size > MOST_CAPSULES && !wide
        if (!scrolls) {
            ChartWithPicker(state, room, wide, onChoose)
        } else {
            val scroll = rememberScrollState()
            // The newest semester is the one people come for.
            LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
            Box(Modifier.horizontalScroll(scroll)) {
                ChartWithPicker(state, AxisWidth + (CapsuleWidth + CapsuleGap) * state.semesters.size, wide, onChoose)
            }
        }
    }
}

@Composable
private fun ChartWithPicker(state: StudyState, width: Dp, wide: Boolean, onChoose: (String) -> Unit) {
    Column(Modifier.width(width)) {
        val capsules = state.narrow && !wide
        val from = if (capsules) AxisWidth else 0.dp
        val gap = if (capsules) CapsuleGap else CardGap
        val each = (width - from - gap * (state.semesters.size - 1)) / state.semesters.size
        Line(state.semesters, state.axis, onlyChosen = state.narrow, middle = { from + each / 2 + (each + gap) * it }, onChoose)
        SemesterPicker(state, wide, onChoose)
    }
}

@Composable
private fun Line(semesters: List<SemesterPick>, axis: GradeAxis, onlyChosen: Boolean, middle: (Int) -> Dp, onChoose: (String) -> Unit) {
    val c = colors
    val measurer = rememberTextMeasurer()
    val fill = rememberFill("study line")
    val all by rememberUpdatedState(semesters)
    val choose by rememberUpdatedState(onChoose)
    val place by rememberUpdatedState(middle)
    Spacer(
        Modifier
            .fillMaxWidth()
            .height(ChartHeight)
            // The semesters under it say every number.
            .clearAndSetSemantics {}
            .pointerInput(Unit) {
                detectTapGestures { at -> all.minByOrNull { kotlin.math.abs(place(all.indexOf(it)).toPx() - at.x) }?.let { choose(it.id) } }
            }
            .drawWithCache {
                val top = 34.dp.toPx()
                val bottom = size.height - 22.dp.toPx()
                fun y(value: Int) = bottom - (bottom - top) * axis.share(value)
                val lines = axis.labels.mapIndexed { i, label -> measurer.measure(label, Type.axis.copy(color = c.muted)) to bottom - (bottom - top) * i / (axis.labels.size - 1) }
                val points = semesters.mapIndexedNotNull { i, s -> s.point?.let { Triple(s, Offset(middle(i).toPx(), y(it.value)), it.label) } }
                val path = Path().apply { points.forEachIndexed { i, (_, at) -> if (i == 0) moveTo(at.x, at.y) else lineTo(at.x, at.y) } }
                val labels = points.filter { it.first.chosen || !onlyChosen }.map { (s, at, label) ->
                    val laid = measurer.measure(label, if (s.chosen) Type.point17.copy(color = c.text) else Type.time.copy(color = c.muted))
                    val x = (at.x - laid.size.width / 2).coerceIn(0f, (size.width - laid.size.width).coerceAtLeast(0f))
                    laid to Offset(x, at.y - laid.size.height - (if (s.chosen) 13.dp else 10.dp).toPx())
                }
                val small = if (onlyChosen) 5.dp.toPx() else 6.dp.toPx()
                val ring = if (onlyChosen) 2.dp.toPx() else 3.dp.toPx()
                onDrawBehind {
                    lines.forEach { (laid, at) ->
                        drawText(laid, topLeft = Offset(0f, at - laid.size.height / 2))
                        drawLine(c.rule, Offset(AxisWidth.toPx(), at), Offset(size.width, at), 1.dp.toPx())
                    }
                    clipRect(right = size.width * fill()) {
                        points.firstOrNull { it.first.chosen }?.let { (_, at) ->
                            drawLine(c.radio, at, Offset(at.x, size.height), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 5.dp.toPx())), alpha = 0.7f)
                        }
                        drawPath(path, c.radio, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        points.forEach { (s, at) ->
                            val r = if (s.chosen) 9.dp.toPx() else small
                            drawCircle(c.page, r + (if (s.chosen) 3.dp.toPx() else ring) / 2, at)
                            drawCircle(c.radio, r - (if (s.chosen) 3.dp.toPx() else ring) / 2, at)
                        }
                        labels.forEach { (laid, at) -> drawText(laid, topLeft = at) }
                    }
                }
            },
    )
}

/** A semester each: a card with its IPS while there is room, otherwise only its number. */
@Composable
private fun SemesterPicker(state: StudyState, wide: Boolean, onChoose: (String) -> Unit) {
    val capsules = state.narrow && !wide
    Row(Modifier.fillMaxWidth().selectableGroup(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (capsules) CapsuleGap else CardGap)) {
        if (capsules) GrowsAtMost(1f) { Text(StudyTexts.SEMESTER_SHORT, Modifier.width(AxisWidth - CapsuleGap).clearAndSetSemantics {}, style = Type.rail, color = colors.muted, maxLines = 1, softWrap = false) }
        state.semesters.forEach { semester ->
            val ground = if (semester.chosen) colors.chosen else colors.card
            val face = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(if (capsules) 13.dp else 18.dp))
                .background(ground)
                .selectable(semester.chosen, role = Role.RadioButton) { onChoose(semester.id) }
                .clearAndSetSemantics {
                    contentDescription = semester.spoken
                    selected = semester.chosen
                    role = Role.RadioButton
                    onClick { onChoose(semester.id); true }
                }
            when {
                capsules || state.narrow -> Box(face.height(48.dp), contentAlignment = Alignment.Center) {
                    GrowsAtMost(1.1f) { Text(semester.number, style = Type.heading, color = if (semester.chosen) colors.onChosen else colors.text, maxLines = 1, softWrap = false) }
                }
                wide -> WideCard(semester, face)
                else -> Card(semester, face)
            }
        }
    }
}

@Composable
private fun Card(semester: SemesterPick, modifier: Modifier) {
    Column(modifier.heightIn(min = 68.dp).padding(vertical = 11.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        GrowsAtMost(1.15f) { Text(semester.short, style = Type.dayName, color = if (semester.chosen) colors.onChosenHint else colors.muted, maxLines = 1, softWrap = false) }
        CardValue(semester)
    }
}

@Composable
private fun WideCard(semester: SemesterPick, modifier: Modifier) {
    val hint = if (semester.chosen) colors.onChosenHint else colors.muted
    Row(modifier.heightIn(min = 77.dp).padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(semester.name, style = Type.pill, color = if (semester.chosen) colors.onChosen else colors.text, maxLines = 1, softWrap = false)
            Text(semester.credits, style = Type.axis, color = hint, maxLines = 1)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(StudyTexts.AVERAGE, style = Type.axis, color = hint, maxLines = 1)
            CardValue(semester)
        }
    }
}

@Composable
private fun CardValue(semester: SemesterPick) {
    val ink = if (semester.chosen) colors.onChosen else colors.text
    Box(contentAlignment = Alignment.Center) {
        // As tall as the number, so nothing moves when it comes.
        Text(semester.average.ifEmpty { " " }, style = Type.section, color = ink, maxLines = 1, softWrap = false)
        if (semester.average.isEmpty()) Dots(2, 6.dp, 4.2.dp, ink)
    }
}

/** What stands for a number that is covered. */
@Composable
fun Dots(count: Int, size: Dp, gap: Dp, ink: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(gap)) { repeat(count) { Spacer(Modifier.size(size).background(ink, CircleShape)) } }
}

@Composable
private fun CoveredChart(onShow: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(colors.veil).heightIn(min = ChartHeight).padding(horizontal = 20.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(painterResource(R.drawable.lock_glass), contentDescription = null, modifier = Modifier.size(54.dp))
        Text(StudyTexts.COVERED_TITLE, Modifier.padding(top = 10.dp), style = Type.section, color = colors.text, textAlign = TextAlign.Center)
        Text(StudyTexts.COVERED_HINT, Modifier.padding(top = 3.dp, bottom = 12.dp), style = Type.fact, color = colors.muted, textAlign = TextAlign.Center)
        ShowButton(onShow)
    }
}

/** Uncovers every grade in Sulo. */
@Composable
fun ShowButton(onShow: () -> Unit) = Box { SoftButton(StudyTexts.SHOW, Modifier.width(172.dp), ground = colors.chosen, ink = colors.onChosen, height = 47.dp, onClick = onShow) }
