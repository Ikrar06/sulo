package dev.ikrar.sulo.coba

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.KrsPart
import dev.ikrar.sulo.shared.KrsStep
import dev.ikrar.sulo.shared.NeedRow
import dev.ikrar.sulo.shared.StepState
import dev.ikrar.sulo.shared.TimedKind
import dev.ikrar.sulo.shared.TodayIcon
import dev.ikrar.sulo.shared.TodayState
import dev.ikrar.sulo.shared.TodayTexts
import dev.ikrar.sulo.shared.Upcoming

/** Everything under the lead. A part with nothing to say is not there at all. */
@Composable
fun TodaySections(state: TodayState, calls: TodayCalls, edge: Dp, wide: Boolean, inFour: Boolean = false) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SectionGap)) {
        if (state.held) HeldCard(calls.store::waveHeld, Modifier.padding(horizontal = edge))
        AutoCard(calls.model.auto, Modifier.padding(horizontal = edge))
        state.notice?.let { row -> key(row.id) { NoticeRowView(row, Modifier.padding(horizontal = edge), calls::press) { calls.model.notices.closeRow(row) } } }
        state.krs?.let { Readiness(it, edge) }
        state.upcoming?.let { UpcomingPart(it, calls, edge) }
        when {
            state.noTasks -> Box(Modifier.fillMaxWidth().padding(horizontal = edge, vertical = 14.dp), contentAlignment = Alignment.Center) {
                EmptyWords(R.drawable.tasks_glass, TodayTexts.EMPTY_TITLE, TodayTexts.EMPTY_HINT)
            }
            state.unfinished.isNotEmpty() -> Unfinished(state, calls, edge)
        }
        if (state.needs.isNotEmpty()) Needs(state.needs, calls, edge, wide && inFour)
        if (state.study.isNotEmpty() || (wide && state.semester != null)) StudyPart(state, calls, edge, wide, inFour)
        state.semester?.let { SemesterView(it, edge, tiles = !wide) }
        if (!wide) DaysPart(state, calls, Modifier.padding(horizontal = edge))
        if (state.news.isNotEmpty()) {
            Column {
                LineWithLink(TodayTexts.NEWS, TodayTexts.ALL, edge) { calls.model.openNews() }
                state.news.forEach { row -> key(row.id) { SwipeToRead(row.unread, { calls.model.news.markRead(row.id) }) { moved -> IconRow(row.icon, row.title, row.line, moved.padding(horizontal = edge)) { calls.openNews(row) } } } }
            }
        }
    }
}

private val SectionGap = 22.dp

/** A heading whose quiet words lead to all of it. */
@Composable
fun LineWithLink(title: String, link: String, edge: Dp, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = edge, end = edge - 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).semantics { heading() }, style = Type.section, color = colors.text)
        Box(
            Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onClick).heightIn(min = 40.dp).padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) { Text(link, style = Type.timeDone, color = colors.muted) }
    }
}

@Composable
private fun UpcomingPart(part: Upcoming, calls: TodayCalls, edge: Dp) {
    Column {
        SectionLine(part.title, part.count, Modifier.padding(horizontal = edge).padding(bottom = 2.dp))
        part.rows.forEachIndexed { i, row ->
            key(row.id) {
                TimedLine(row.time, row.title, row.line, row.kind, edge, first = i == 0, last = i == part.rows.lastIndex, onClick = { calls.calendar.open(row.opens, row.target) }, mark = {
                    if (row.kind == TimedKind.DEADLINE) Mark(TodayTexts.DEADLINE, colors.dueGround, colors.dueInk) else Mark(TodayTexts.CLASS, colors.card, colors.body)
                })
            }
        }
    }
}

@Composable
private fun Unfinished(state: TodayState, calls: TodayCalls, edge: Dp) {
    Column {
        LineWithLink(TodayTexts.UNFINISHED, state.allLabel, edge) { calls.toTab(Tab.TASKS) }
        state.unfinished.forEach { row ->
            key(row.id) { TaskRowItem(row, edge, chosen = false, { calls.store.finish(row.id) }, { calls.calendar.toTask(row.id) }) }
        }
    }
}

@Composable
private fun Needs(rows: List<NeedRow>, calls: TodayCalls, edge: Dp, inTwo: Boolean) {
    Column(Modifier.padding(horizontal = edge)) {
        SectionLine(TodayTexts.NEEDS, "", Modifier.padding(bottom = 4.dp))
        rows.chunked(if (inTwo) 2 else 1).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                pair.forEach { row -> IconRow(row.icon, row.title, row.line, Modifier.weight(1f)) { calls.act(row.action) } }
            }
        }
    }
}

/** A glass icon with a name and a line: something to look after, or something new. */
@Composable
private fun IconRow(icon: TodayIcon, title: String, line: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick).heightIn(min = 62.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(artOf(icon)), contentDescription = null, modifier = Modifier.size(46.dp))
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            NameText(title, style = Type.row, color = colors.text, maxLines = 2)
            NameText(line, style = Type.caption, color = colors.muted, maxLines = 2)
        }
    }
}

/** The way to an approved KRS, and the dates around it. */
@Composable
private fun Readiness(part: KrsPart, edge: Dp) {
    Column(Modifier.padding(horizontal = edge)) {
        SectionLine(TodayTexts.KRS, part.read, Modifier.padding(bottom = 6.dp))
        part.steps.forEach { Step(it) }
        Text(TodayTexts.KRS_NOTE, Modifier.padding(top = 8.dp), style = Type.note, color = colors.muted)
        if (part.dates.isNotEmpty()) {
            SectionLine(TodayTexts.DATES, "", Modifier.padding(top = SectionGap, bottom = 4.dp))
            part.dates.forEach { Dated(it, 0.dp) }
        }
    }
}

@Composable
private fun Step(step: KrsStep) {
    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        when (step.state) {
            StepState.DONE -> Box(Modifier.size(28.dp).background(Fixed.stepDone, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.check, contentDescription = "Beres", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(15.dp))
            }
            StepState.ACTION -> Spacer(Modifier.size(28.dp).border(2.5.dp, Fixed.due, CircleShape))
            StepState.WAITING -> Spacer(Modifier.size(28.dp).background(colors.card, CircleShape))
        }
        Column(Modifier.weight(1f).padding(start = 14.dp, top = 6.dp, bottom = 6.dp)) {
            Text(step.title, style = Type.row, color = colors.text)
            val urgent = step.state == StepState.ACTION
            Text(step.line, style = if (urgent) Type.pill else Type.caption, color = if (urgent) colors.soon else colors.muted)
        }
    }
}

/** The sheet's own shape while nothing has been read yet. The headings are known, so they stand there already. */
@Composable
fun SectionBones(edge: Dp) {
    Column(Modifier.fillMaxWidth()) {
        DayBones(Modifier, edge, days = 1, spoken = true)
        SectionLine(TodayTexts.UNFINISHED, "", Modifier.padding(start = edge, top = SectionGap, end = edge, bottom = 6.dp))
        TaskBones(edge, rows = 3)
        SectionLine(TodayTexts.STUDY, "", Modifier.padding(start = edge, top = SectionGap, end = edge, bottom = 10.dp))
        val sheen = rememberSheen()
        val tones = listOf(colors.bone, colors.boneLight, colors.bone)
        Row(Modifier.fillMaxWidth().padding(horizontal = edge), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(2) {
                Column(Modifier.weight(1f).clip(BoxShape).background(colors.card).padding(horizontal = 17.dp, vertical = 17.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Bone(44.dp, 10.dp, sheen, tones)
                    Bone(74.dp, 28.dp, sheen, tones)
                    Bone(112.dp, 10.dp, sheen, tones)
                }
            }
        }
    }
}
