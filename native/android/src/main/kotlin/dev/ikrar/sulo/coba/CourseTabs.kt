package dev.ikrar.sulo.coba

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.Attendance
import dev.ikrar.sulo.shared.CourseFile
import dev.ikrar.sulo.shared.CourseGrades
import dev.ikrar.sulo.shared.CourseTab
import dev.ikrar.sulo.shared.CourseTaskRow
import dev.ikrar.sulo.shared.CourseTasks
import dev.ikrar.sulo.shared.CourseTexts
import dev.ikrar.sulo.shared.EntryTexts
import dev.ikrar.sulo.shared.FileEnd
import dev.ikrar.sulo.shared.GradeRow
import dev.ikrar.sulo.shared.MeetingRow
import dev.ikrar.sulo.shared.PartShows
import dev.ikrar.sulo.shared.Texts
import dev.ikrar.sulo.shared.Urgency

@Composable
fun CourseTabBar(tab: CourseTab, onSelect: (CourseTab) -> Unit, modifier: Modifier = Modifier) =
    SlidingTabs(CourseTab.entries.map(CourseTexts::tab), tab.ordinal, { onSelect(CourseTab.entries[it]) }, modifier.fillMaxWidth())

/** One tab's inside: loading, nothing yet, or [content]. */
@Composable
private fun Part(tab: CourseTab, shows: PartShows, onAgain: () -> Unit = {}, action: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    Arriving(shows == PartShows.LOADING, bones = { CourseBodySkeleton() }) { Column { PartInside(tab, shows, onAgain, action, content) } }
}

@Composable
private fun PartInside(tab: CourseTab, shows: PartShows, onAgain: () -> Unit, action: @Composable () -> Unit, content: @Composable () -> Unit) {
    when (shows) {
        PartShows.LOADING -> Unit
        PartShows.READY -> content()
        PartShows.EMPTY, PartShows.OFF, PartShows.FAILED -> Box(Modifier.fillMaxWidth().padding(top = 72.dp, bottom = 24.dp), contentAlignment = Alignment.Center) {
            val art = when (tab) {
                CourseTab.MATERIALS -> R.drawable.material_glass
                CourseTab.TASKS -> R.drawable.tasks_glass
                CourseTab.ATTENDANCE -> R.drawable.attendance_glass
                CourseTab.GRADES -> R.drawable.grade_glass
            }
            EmptyWords(art, CourseTexts.emptyTitle(tab, shows), CourseTexts.emptyHint(tab, shows)) {
                if (shows == PartShows.FAILED) SoftButton(EntryTexts.AGAIN, Modifier.padding(top = 4.dp), onClick = onAgain) else action()
            }
        }
    }
}

@Composable
fun MaterialsTab(calls: CourseCalls) {
    val course = calls.course
    Part(CourseTab.MATERIALS, course.materialsShow, { calls.look(CourseTab.MATERIALS) }, {
        if (course.materialsShow == PartShows.OFF) SoftButton(Texts.OPEN_SIKOLA, Modifier.padding(top = 4.dp), Icons.external) { calls.toSikola(course.link) }
    }) {
        course.weeks.forEachIndexed { i, week ->
            SectionLine(week.title, if (week.fresh) CourseTexts.FRESH else "", Modifier.padding(top = if (i == 0) 18.dp else 14.dp))
            week.files.forEach { file -> key(file.id) { FileRow(calls, file) } }
        }
        course.attendance?.let { AttendanceSummary(null, it) }
    }
}

@Composable
private fun FileRow(calls: CourseCalls, file: CourseFile) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button) { calls.openFile(file) }.heightIn(min = 65.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FileIcon(icon = iconOf(file.kind))
        Column(Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            NameText(file.name, style = Type.row, color = colors.text, maxLines = 2)
            NameText(file.line, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.caption, color = colors.muted, maxLines = 1)
        }
        if (file.end == FileEnd.OPEN_PAGE) {
            Icon(Icons.external, contentDescription = null, tint = colors.muted, modifier = Modifier.size(20.dp))
        } else {
            FileEndButton(file.end, file.name, { calls.store.save(calls.course.id, file.id) }, calls.store::cancelSave)
        }
    }
}

/** [id] of the course where the bar fills the first time. Null at the foot of Materi, where that would pass unseen. */
@Composable
private fun AttendanceSummary(id: String?, attendance: Attendance) {
    SectionLine(attendance.heading, attendance.count, Modifier.padding(top = 14.dp))
    if (attendance.pieces.isEmpty()) return
    val fill = if (id == null) FULL else rememberFill("bar $id")
    val empty = colors.track
    // The legend says the same in words, so the pieces are not read out one by one.
    Row(Modifier.padding(top = 8.dp).fillMaxWidth().clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        attendance.pieces.forEachIndexed { i, status ->
            val ink = pieceColor(status)
            // One light runs along the whole bar, from the first meeting to the last.
            Spacer(
                Modifier.weight(1f).height(24.dp).clip(RoundedCornerShape(8.dp)).background(empty).drawBehind {
                    val mine = (fill() * attendance.pieces.size - i).coerceIn(0f, 1f)
                    drawRect(ink, size = Size(size.width * mine, size.height))
                },
            )
        }
    }
    FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        attendance.legend.forEach {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(pieceColor(it.status)))
                Text(it.label, style = Type.caption, color = colors.muted)
            }
        }
    }
}

@Composable
fun AttendanceTab(calls: CourseCalls, scanOn: Boolean) {
    val attendance = calls.course.attendance
    Part(CourseTab.ATTENDANCE, calls.course.attendanceShows, { calls.look(CourseTab.ATTENDANCE) }) {
        if (attendance == null) return@Part
        AttendanceSummary(calls.course.id, attendance)
        if (scanOn) ScanButtons(Modifier.padding(top = 16.dp), calls.course.id)
        SectionLine(CourseTexts.MEETINGS, "", Modifier.padding(top = 18.dp, bottom = 4.dp))
        attendance.meetings.forEach { key(it.id) { MeetingLine(it) } }
    }
}

@Composable
private fun MeetingLine(meeting: MeetingRow) {
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.heightIn(min = 52.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(meeting.title, style = Type.row, color = colors.text)
            Text(meeting.line, style = Type.caption, color = colors.muted)
            if (meeting.remark.isNotEmpty()) Text(meeting.remark, style = Type.caption, color = colors.muted)
        }
        StatusMark(meeting.status, meeting.label)
    }
}

@Composable
fun TasksTab(tasks: CourseTasks, onToggle: (String) -> Unit, onOpen: (String) -> Unit) {
    Part(CourseTab.TASKS, tasks.shows) {
        if (tasks.open.isNotEmpty()) {
            SectionLine(CourseTexts.TASKS_OPEN, tasks.openCount, Modifier.padding(top = 18.dp))
            tasks.open.forEach { key(it.id) { TaskLine(it, onToggle, onOpen) } }
        }
        if (tasks.done.isNotEmpty()) {
            SectionLine(CourseTexts.TASKS_DONE, tasks.doneCount, Modifier.padding(top = if (tasks.open.isEmpty()) 18.dp else 14.dp))
            tasks.done.forEach { key(it.id) { TaskLine(it, onToggle, onOpen) } }
        }
    }
}

@Composable
private fun TaskLine(task: CourseTaskRow, onToggle: (String) -> Unit, onOpen: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Buka rincian") { onOpen(task.id) }.heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
        // The touch area is 48, the ring 26: moved out so the ring itself stands on the margin.
        Box(Modifier.size(39.dp, 48.dp)) { Box(Modifier.wrapContentWidth(Alignment.Start, unbounded = true).offset((-11).dp)) { TickRing(task.done, task.name) { onToggle(task.id) } } }
        Column(Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            NameText(task.name, style = Type.row, color = colors.text, maxLines = 2)
            Text(task.line, style = Type.caption, color = colors.muted)
        }
        if (task.graded) Mark(CourseTexts.GRADED, colors.goodGround, colors.goodInk, Modifier.padding(start = 12.dp))
        if (task.end.isNotEmpty()) {
            val ink = when (task.urgency) {
                Urgency.LATE -> colors.late
                Urgency.SOON -> colors.soon
                Urgency.CALM -> colors.text
            }
            Text(task.end, Modifier.padding(start = 12.dp), style = Type.time, color = ink)
        }
    }
}

/** Covered each time the page opens: shown only for as long as someone chose to look. */
@Composable
fun GradesTab(id: String, shows: PartShows, grades: CourseGrades?, onAgain: () -> Unit) {
    val open = LocalSettings.current.run { showsGrades && !privacy }
    var shown by remember(id, open) { mutableStateOf(open) }
    Part(CourseTab.GRADES, shows, onAgain) {
        if (grades == null) return@Part
        Row(
            Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(colors.card).heightIn(min = 63.dp).padding(start = 16.dp, end = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (shown) CourseTexts.GRADES_SHOWN else CourseTexts.GRADES_HIDDEN,
                Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                style = Type.time,
                color = colors.text,
            )
            Box(Modifier.clip(CircleShape).clickable(role = Role.Button) { shown = !shown }.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.clip(CircleShape).background(colors.pill).heightIn(min = 41.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    Text(if (shown) Texts.GRADE_HIDE else CourseTexts.GRADES_SHOW, style = Type.time, color = colors.text)
                }
            }
        }
        SectionLine(CourseTexts.GRADES, grades.count, Modifier.padding(top = 18.dp, bottom = 2.dp))
        grades.rows.forEach { GradeLine(it, shown) }
        Text(grades.source, Modifier.padding(top = 10.dp), style = Type.caption, color = colors.muted)
    }
}

@Composable
private fun GradeLine(row: GradeRow, shown: Boolean) {
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.heightIn(min = 56.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            NameText(row.name, style = Type.row, color = colors.text, maxLines = 2)
            Text(row.line, style = Type.caption, color = colors.muted)
        }
        when {
            row.grade.isEmpty() -> Text(CourseTexts.NOT_GRADED, style = Type.timeDone, color = colors.muted)
            shown -> Text(row.grade, style = Type.row, color = colors.text)
            else -> Row(Modifier.height(20.dp).clearAndSetSemantics { contentDescription = CourseTexts.GRADES_HIDDEN }, Arrangement.spacedBy(3.5.dp), Alignment.CenterVertically) {
                repeat(3) { Spacer(Modifier.size(5.dp).background(colors.muted, CircleShape)) }
            }
        }
    }
}

private val FULL = { 1f }
