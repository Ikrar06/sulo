package dev.ikrar.sulo.coba

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.Account
import dev.ikrar.sulo.shared.Choice
import dev.ikrar.sulo.shared.Point
import dev.ikrar.sulo.shared.PointIcon
import dev.ikrar.sulo.shared.ReminderStage
import dev.ikrar.sulo.shared.YouTexts

/** The round letter in the corner of every page, and where it leads. */
class YouDoor(val initial: String, val open: () -> Unit)

val LocalYou = staticCompositionLocalOf { YouDoor("") {} }

@Composable
fun YouAvatar(modifier: Modifier = Modifier) = LocalYou.current.run { Avatar(initial, modifier, onClick = open) }

@Composable
fun YouTitle(text: String) = Text(text, Modifier.padding(bottom = 16.dp).semantics { heading() }, style = Type.large, color = colors.text)

@Composable
fun YouSection(title: String, modifier: Modifier = Modifier, top: Dp = 26.dp) =
    Text(title, modifier.padding(top = top).semantics { heading() }, style = Type.section, color = colors.text)

@Composable
fun YouWords(text: String, modifier: Modifier = Modifier) = Text(text, modifier, style = Type.emptyHint, color = colors.muted)

private val CardShape = RoundedCornerShape(22.dp)

/** How it stands, and the one thing to do about it. [ember]: that one thing matters now. */
@Composable
fun StatusCard(title: String, line: String, button: String, ember: Boolean, modifier: Modifier = Modifier, ground: Color = colors.card, ink: Color = colors.text, hint: Color = colors.muted, onClose: (() -> Unit)? = null, onButton: () -> Unit) {
    Row(
        modifier.fillMaxWidth().background(ground, CardShape).heightIn(min = 65.dp).padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = Type.row, color = ink)
            if (line.isNotEmpty()) Text(line, style = Type.caption, color = hint)
        }
        if (button.isNotEmpty()) SmallButton(button, ember, onClick = onButton)
        if (onClose != null) {
            Box(Modifier.size(width = 36.dp, height = 48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClose), contentAlignment = Alignment.Center) {
                Icon(Icons.close, contentDescription = "Tutup", tint = ink, modifier = Modifier.size(15.dp))
            }
        }
    }
}

/** Stands at the end of a row or a card, with words as small as those of a mark. 34 high, with the touch area of 48 around it. */
@Composable
fun SmallButton(label: String, ember: Boolean, ground: Color = colors.pill, onClick: () -> Unit) {
    if (ember) EmberButton(label, height = 34.dp, inRow = true, onClick = onClick) else SoftButton(label, ground = ground, height = 34.dp, inRow = true, onClick = onClick)
}

@Composable
fun SwitchCard(title: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(CardShape).background(colors.card).switchRow(on, onChange).heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), style = Type.change, color = colors.text)
        SwitchFace(on)
    }
}

/** [onWords]: the line under the name can be changed or explained, which its blue says; the switch keeps its own place. */
@Composable
fun SwitchLine(title: String, line: String, on: Boolean, onWords: (() -> Unit)? = null, onChange: (Boolean) -> Unit) {
    val words = @Composable { modifier: Modifier ->
        Column(modifier.heightIn(min = 62.dp).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically)) {
            Text(title, style = Type.row, color = colors.text)
            if (line.isNotEmpty()) Text(line, style = Type.caption, color = if (onWords == null) colors.muted else colors.link)
        }
    }
    val spaced = Arrangement.spacedBy(13.dp)
    if (onWords == null) {
        Row(Modifier.fillMaxWidth().switchRow(on, onChange), horizontalArrangement = spaced, verticalAlignment = Alignment.CenterVertically) {
            words(Modifier.weight(1f))
            SwitchFace(on)
        }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = spaced, verticalAlignment = Alignment.CenterVertically) {
            words(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onWords))
            Box(Modifier.clip(CircleShape).switchRow(on, onChange).heightIn(min = 48.dp).semantics { contentDescription = title }, contentAlignment = Alignment.Center) { SwitchFace(on) }
        }
    }
}

/** Two lines that lead somewhere. */
@Composable
fun OpenLine(title: String, line: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 62.dp).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TwoLines(title, line, Modifier.weight(1f))
        Onward()
    }
}

/** Two lines that only tell. */
@Composable
fun TellLine(title: String, line: String) =
    Box(Modifier.fillMaxWidth().heightIn(min = 62.dp).padding(vertical = 8.dp), contentAlignment = Alignment.CenterStart) { TwoLines(title, line) }

@Composable
fun ValueRow(title: String, value: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), style = Type.row, color = colors.text)
        if (value.isNotEmpty()) Text(value, style = Type.timeDone, color = colors.muted)
        Onward()
    }
}

@Composable
private fun Onward() = Icon(Icons.next, contentDescription = null, tint = colors.text, modifier = Modifier.size(17.dp))

@Composable
fun RedLine(text: String, onClick: () -> Unit) {
    Box(Modifier.padding(top = 14.dp).fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
        Text(text, style = Type.row, color = colors.late)
    }
}

/** The one button that erases. */
@Composable
fun EraseButton(label: String, onClick: () -> Unit) =
    SoftButton(label, Modifier.padding(top = 18.dp).fillMaxWidth(), ground = Fixed.erase, ink = Color.White, onClick = onClick)

/** Five as wide as each other; large letters get as much room as they need. */
@Composable
fun StageChips(chosen: Set<ReminderStage>, onToggle: (ReminderStage) -> Unit) {
    val large = largeText()
    val chip = @Composable { stage: ReminderStage, modifier: Modifier ->
        val on = stage in chosen
        Box(
            modifier.clip(CircleShape).background(if (on) colors.chosen else colors.card).toggleable(on, role = Role.Checkbox) { onToggle(stage) }
                .heightIn(min = 45.dp).padding(horizontal = if (large) 18.dp else 2.dp),
            contentAlignment = Alignment.Center,
        ) { PressLabel(stage.label, Type.time, if (on) colors.onChosen else colors.text) }
    }
    if (large) {
        FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            ReminderStage.entries.forEach { chip(it, Modifier) }
        }
    } else {
        Row(Modifier.padding(top = 10.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            ReminderStage.entries.forEach { chip(it, Modifier.weight(1f)) }
        }
    }
}

/** One pill that travels between a few words of one kind. */
@Composable
fun <T : Choice> ChoiceTabs(all: List<T>, chosen: T, modifier: Modifier = Modifier, onChoose: (T) -> Unit) =
    SlidingTabs(all.map { it.label }, all.indexOf(chosen), { onChoose(all[it]) }, modifier.padding(top = 10.dp))

@Composable
fun RadioLine(title: String, line: String, on: Boolean, onChoose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(on, role = Role.RadioButton, onClick = onChoose).heightIn(min = 48.dp).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.row, color = colors.text)
            if (line.isNotEmpty()) Text(line, style = Type.caption, color = colors.muted)
        }
        Radio(on)
    }
}

@Composable
fun Radio(on: Boolean) {
    Box(Modifier.size(24.dp).background(if (on) colors.tick else colors.radio, CircleShape), contentAlignment = Alignment.Center) {
        Box(if (on) Modifier.size(10.dp).background(Color.White, CircleShape) else Modifier.size(20.dp).background(colors.sheet, CircleShape))
    }
}

private fun iconOf(icon: PointIcon) = when (icon) {
    PointIcon.REFRESH -> Icons.refresh
    PointIcon.LOCK -> Icons.lock
    PointIcon.CLOCK -> Icons.clock
    PointIcon.BELL -> Icons.bell
    PointIcon.SHIELD -> Icons.shield
    PointIcon.EYE -> Icons.show
}

@Composable
fun Points(points: List<Point>, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        points.forEach {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(iconOf(it.icon), contentDescription = null, tint = colors.link, modifier = Modifier.size(21.dp))
                Text(it.text, Modifier.weight(1f), style = Type.point, color = colors.body)
            }
        }
    }
}

private val AccountShape = RoundedCornerShape(15.dp)

private fun groundOf(account: Account): Brush = when (account) {
    Account.SIKOLA -> Brush.verticalGradient(listOf(Color(0xFF6DB3FF), Color(0xFF2F74EC)))
    Account.NEOSIA -> Brush.verticalGradient(listOf(Color(0xFFFF8A50), Color(0xFFE0450F)))
    Account.SIPAKAMASE -> Brush.verticalGradient(listOf(Color(0xFFA98BFF), Color(0xFF6C48E0)))
}

@Composable
fun AccountTile(account: Account) {
    Box(
        Modifier.size(42.dp).shade(AccountShape, Fixed.shade, 0.5f, 8.dp, 14.dp, (-7).dp).clip(AccountShape).background(groundOf(account)).topLight(AccountShape, 0.5f, 1.5.dp),
        contentAlignment = Alignment.Center,
    ) { GrowsAtMost(1.15f) { Text(account.letter, style = Type.tile, color = Color.White) } }
}

/** Sulo's own icon, as it stands on the home screen. */
@Composable
fun SuloTile(modifier: Modifier = Modifier) {
    // The picture carries 4 dp of air on every side, for the rows that show it as an icon.
    Box(modifier.size(38.dp).shade(RoundedCornerShape(8.72.dp), Fixed.shade, 0.4f, 6.dp, 12.dp, (-6).dp), contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.app_tile), contentDescription = null, modifier = Modifier.requiredSize(46.dp))
    }
}

/** The narrowest row that holds the longest account name and its button side by side. One number for every row, so they all stand alike. */
private val SideBySide = 300.dp

/** A row with a picture, over the whole width. [chosen]: its page is open beside the list on a tablet. [button] stands beside the row, not in it, so a tap never means both. [below]: what ends the row is wide, so in a narrow column or under large letters it moves under the words. */
@Composable
fun PictureRow(
    title: String, line: String, edge: Dp, chosen: Boolean = false, end: @Composable () -> Unit = { Onward() }, button: (@Composable () -> Unit)? = null,
    below: Boolean = false, onClick: () -> Unit, picture: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    // With large letters the words need the whole width, so what stood beside them comes under them.
    val large = largeText()
    val row = @Composable { modifier: Modifier, ended: Boolean ->
        Row(
            modifier.clip(shape).clickable(role = Role.Button, onClick = onClick).heightIn(min = 60.dp).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            picture()
            Column(Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(title, style = Type.row, color = colors.text)
                if (line.isNotEmpty()) Text(line, style = Type.caption, color = colors.muted)
            }
            if (ended && button == null) end()
        }
    }
    val ground = Modifier.padding(horizontal = edge - 12.dp).fillMaxWidth().background(if (chosen) colors.rowChosen else Color.Transparent, shape)
    val beside = @Composable {
        Row(ground.padding(end = if (button == null) 0.dp else 12.dp), verticalAlignment = Alignment.CenterVertically) {
            row(Modifier.weight(1f), true)
            button?.invoke()
        }
    }
    if (!below) return beside()
    BoxWithConstraints {
        if (!large && maxWidth - edge * 2 >= SideBySide) return@BoxWithConstraints beside()
        Column(ground.padding(bottom = 8.dp)) {
            row(Modifier.fillMaxWidth(), false)
            Box(Modifier.padding(start = 67.dp)) { if (button == null) end() else button() }
        }
    }
}

@Composable
fun GlassPicture(@DrawableRes art: Int) = Image(painterResource(art), contentDescription = null, modifier = Modifier.size(46.dp))

@Composable
fun ConnectedMark() = Mark(YouTexts.CONNECTED, colors.goodGround, colors.goodInk, ticked = true)
