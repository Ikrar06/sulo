package dev.ikrar.sulo.coba

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.CourseColor
import dev.ikrar.sulo.shared.FileKind
import dev.ikrar.sulo.shared.MeetingStatus

/** Square at one corner only, like the folded sheet of Sulo's icons. */
// Its shadow keeps four equal corners: Compose cuts the shadow of an uneven shape off at a square.
private val TileShape = RoundedCornerShape(topStart = 15.dp, topEnd = 5.dp, bottomEnd = 15.dp, bottomStart = 15.dp)

/** The initials only decorate: the whole name always stands beside them, so a screen reader skips them. */
@Composable
fun CourseTile(initials: String, color: CourseColor) {
    Box(
        Modifier
            .size(42.dp)
            .shade(RoundedCornerShape(15.dp), Fixed.shade, 0.5f, 8.dp, 14.dp, (-7).dp)
            .clip(TileShape)
            .background(Fixed.tile(color))
            .topLight(TileShape, 0.5f, 1.5.dp)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) { GrowsAtMost(1.15f) { Text(initials, style = Type.tile, color = Color.White, maxLines = 1) } }
}

/** The quiet tile of a course that is not followed. */
@Composable
fun PlainTile(initials: String) {
    Box(
        Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(colors.card).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) { GrowsAtMost(1.15f) { Text(initials, style = Type.time, color = colors.muted, maxLines = 1) } }
}

@Composable
fun PercentRing(id: String, percent: Int) {
    val track = colors.track
    val fill = rememberFill("ring $id")
    Box(
        Modifier
            .size(44.dp)
            .clearAndSetSemantics { contentDescription = "Presensi $percent persen" }
            .drawBehind {
                val line = 5.dp.toPx()
                val box = Size(size.width - line, size.height - line)
                val from = Offset(line / 2, line / 2)
                drawArc(track, 0f, 360f, false, from, box, style = Stroke(line))
                drawArc(Fixed.point, -90f, 3.6f * percent.coerceIn(0, 100) * fill(), false, from, box, style = Stroke(line))
            },
        contentAlignment = Alignment.Center,
    ) { GrowsAtMost(1.1f) { Text("$percent", style = Type.mark, color = colors.text, maxLines = 1) } }
}

/** A small word in a pill: "Baru", "Tersimpan", "Hadir". */
@Composable
fun Mark(label: String, ground: Color, ink: Color, modifier: Modifier = Modifier, ticked: Boolean = false) {
    Row(
        modifier.clip(CircleShape).background(ground).heightIn(min = 29.dp).padding(horizontal = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (ticked) Icon(Icons.check, contentDescription = null, tint = ink, modifier = Modifier.size(14.dp))
        Text(label, style = Type.mark, color = ink, maxLines = 1)
    }
}

@Composable
fun FreshMark(label: String) = Mark(label, colors.tick, Color.White)

@Composable
fun StatusMark(status: MeetingStatus, label: String) {
    val c = colors
    val (ground, ink) = when (status) {
        MeetingStatus.PRESENT -> c.goodGround to c.goodInk
        MeetingStatus.LATE -> c.lateGround to c.lateInk
        MeetingStatus.ABSENT -> c.badGround to c.badInk
        MeetingStatus.EXCUSED -> c.card to c.link
        MeetingStatus.UNKNOWN, MeetingStatus.NOT_YET -> c.card to c.muted
    }
    Mark(label, ground, ink)
}

/** The colour of one piece of the attendance bar. Its words stand in the legend under it. */
@Composable
fun pieceColor(status: MeetingStatus): Color = when (status) {
    MeetingStatus.PRESENT -> Fixed.present
    MeetingStatus.LATE -> Fixed.late
    MeetingStatus.ABSENT -> Fixed.absent
    MeetingStatus.EXCUSED -> Fixed.point
    MeetingStatus.UNKNOWN, MeetingStatus.NOT_YET -> colors.ring
}

/** Only the picture of a switch: the whole row around it is what one touches. */
@Composable
fun SwitchFace(on: Boolean) {
    val ground by animateColorAsState(if (on) colors.tick else colors.switchOff, label = "switch ground")
    val x by animateDpAsState(if (on) 23.dp else 3.dp, label = "switch knob")
    Box(Modifier.size(52.dp, 32.dp).clip(CircleShape).background(ground)) {
        Spacer(Modifier.offset(x, 3.dp).size(26.dp).shade(CircleShape, Fixed.knobShade, 0.3f, 2.dp, 5.dp, 0.dp).background(Color.White, CircleShape))
    }
}

/** The row a [SwitchFace] stands in. */
fun Modifier.switchRow(on: Boolean, onChange: (Boolean) -> Unit): Modifier = toggleable(on, role = Role.Switch, onValueChange = onChange)

/** A heading with a quiet word at its end. */
@Composable
fun SectionLine(title: String, end: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, Modifier.weight(1f).semantics { heading() }, style = Type.section, color = colors.text)
        if (end.isNotEmpty()) Text(end, style = Type.timeDone, color = colors.muted)
    }
}

fun iconOf(kind: FileKind) = when (kind) {
    FileKind.PDF -> Icons.file
    FileKind.SLIDES -> FileIcons.slides
    FileKind.SPREADSHEET -> FileIcons.spreadsheet
    FileKind.DOCUMENT -> FileIcons.document
    FileKind.PICTURE -> FileIcons.picture
    FileKind.OTHER, FileKind.LINK, FileKind.QUIZ -> FileIcons.other
}
