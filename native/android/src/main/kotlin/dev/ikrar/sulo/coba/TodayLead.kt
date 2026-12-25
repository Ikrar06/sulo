package dev.ikrar.sulo.coba

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.Hero
import dev.ikrar.sulo.shared.TodayAction
import dev.ikrar.sulo.shared.TodayCard
import dev.ikrar.sulo.shared.TodayIcon

fun artOf(icon: TodayIcon): Int = when (icon) {
    TodayIcon.ATTENDANCE -> R.drawable.attendance_glass
    TodayIcon.MATERIAL -> R.drawable.material_glass
    TodayIcon.TASK -> R.drawable.tasks_glass
    TodayIcon.CLOCK -> R.drawable.clock_glass
    TodayIcon.CALENDAR -> R.drawable.calendar_glass
    TodayIcon.SURVEY -> R.drawable.survey_glass
    TodayIcon.ACTIVITY -> R.drawable.activity_glass
    TodayIcon.GRADE -> R.drawable.grade_glass
    TodayIcon.NOTICE -> R.drawable.notice_glass
    TodayIcon.SULO -> R.drawable.mascot
    TodayIcon.APP -> R.drawable.app_tile
}

@Composable
fun HeroWords(hero: Hero, modifier: Modifier) {
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.clip(CircleShape).background(colors.glass).border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape).heightIn(min = 32.dp).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (hero.progress != null) {
                Box(Modifier.size(17.dp).background(colors.live.copy(alpha = 0.22f), CircleShape), contentAlignment = Alignment.Center) {
                    Spacer(Modifier.size(9.dp).background(colors.live, CircleShape))
                }
            }
            Text(hero.chip, style = Type.time, color = colors.text)
        }
        NameText(
            hero.title, Modifier.padding(top = 11.dp).semantics { heading() }, style = Type.hero, color = colors.text, maxLines = 2,
        )
        if (hero.line.isNotEmpty()) NameText(hero.line, Modifier.padding(top = 7.dp), style = Type.courseLine, color = colors.text, maxLines = 2)
        hero.progress?.let { ClassBar(it, hero.from, hero.left) }
    }
}

@Composable
private fun ClassBar(progress: Float, from: String, left: String) {
    val track = colors.skyTrack
    // In the ink of the words: white on a bright sky could hardly be seen.
    val fill = colors.text
    val done by animateFloatAsState(progress, label = "class")
    // The words under it say the same, so a screen reader skips the bar.
    Spacer(
        Modifier.padding(top = 16.dp).fillMaxWidth().height(8.dp).clearAndSetSemantics {}.drawBehind {
            val round = CornerRadius(size.height / 2)
            drawRoundRect(track, cornerRadius = round)
            drawRoundRect(fill, size = Size(maxOf(size.height, size.width * done), size.height), cornerRadius = round)
        },
    )
    Row(Modifier.fillMaxWidth().padding(top = 7.dp), Arrangement.SpaceBetween) {
        // In large letters only what is left fits; the start is known by now.
        if (!largeText()) Text(from, style = Type.time, color = colors.text)
        Text(left, style = Type.time, color = colors.text)
    }
}

private val CardShape = RoundedCornerShape(28.dp)

@Composable
fun HeroCard(card: TodayCard, calls: TodayCalls, modifier: Modifier) {
    val open = card.open
    val whole = if (open == null) Modifier else Modifier.clickable(role = Role.Button) { calls.press(open) }
    Column(modifier.fillMaxWidth().clip(CardShape).background(colors.cardGlass).then(whole).border(1.dp, colors.momentLine, CardShape).padding(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(artOf(card.icon)), contentDescription = null, modifier = Modifier.size(46.dp))
            Column(Modifier.weight(1f)) {
                NameText(card.title, style = Type.cardTitle, color = colors.text, maxLines = 2)
                if (card.line.isNotEmpty()) NameText(card.line, style = Type.timeDone, color = colors.cardHint, maxLines = 2)
            }
            if (open != null) Icon(Icons.next, contentDescription = null, tint = colors.text, modifier = Modifier.padding(end = 4.dp).size(18.dp))
        }
        card.notice?.let { button -> NoticeButtonView(button, Modifier.padding(top = 13.dp).fillMaxWidth(), height = 50.dp) { calls.press(button) } }
        val main = card.main ?: return@Column
        val lead = @Composable { wide: Modifier -> EmberButton(main.label, wide, if (main.action == TodayAction.SCAN) Icons.scan else null, height = 50.dp) { calls.press(main) } }
        val second = @Composable { wide: Modifier -> card.other?.let { SoftButton(it.label, wide, ground = colors.softGlass, height = 50.dp) { calls.press(it) } } }
        if (largeText()) {
            Column(Modifier.padding(top = 13.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                lead(Modifier.fillMaxWidth())
                second(Modifier.fillMaxWidth())
            }
        } else {
            Row(Modifier.padding(top = 13.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                lead(Modifier.weight(1f))
                second(Modifier.weight(1f))
            }
        }
    }
}

/** The words and the card while nothing has been read yet. */
@Composable
fun HeroBones(edge: Dp = 24.dp) {
    val sheen = rememberSheen()
    val tones = listOf(colors.boneSky, colors.boneSkyLight, colors.boneSky)
    Column(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
        Column(Modifier.padding(horizontal = edge)) {
            Bone(150.dp, 32.dp, sheen, tones)
            Bone(262.dp, 34.dp, sheen, tones, Modifier.padding(top = 16.dp))
            Bone(92.dp, 13.dp, sheen, tones, Modifier.padding(top = 14.dp))
        }
        Column(
            Modifier.padding(horizontal = maxOf(edge - 8.dp, 0.dp)).padding(top = 27.dp).fillMaxWidth().height(137.dp).clip(CardShape).background(colors.cardGlass).padding(14.dp),
        ) {
            Row(Modifier.height(46.dp), horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically) {
                Bone(46.dp, 46.dp, sheen, tones, radius = 14.dp)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Bone(164.dp, 13.dp, sheen, tones)
                    Bone(196.dp, 11.dp, sheen, tones)
                }
            }
            Row(Modifier.padding(top = 13.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Bone(150.dp, 50.dp, sheen, tones)
                Bone(150.dp, 50.dp, sheen, tones)
            }
        }
    }
}
