package dev.ikrar.sulo.coba

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.CourseTexts
import dev.ikrar.sulo.shared.FileEnd

private enum class Face { WORD, RING, SAVED }

/**
 * One pill for the whole way of a file: "Simpan", a ring with a stop in it, then the tick.
 * The ring only turns: SIKOLA does not always say how large a file is, and a made-up share would be a lie.
 */
@Composable
fun FileEndButton(end: FileEnd, name: String, onSave: () -> Unit, onCancel: () -> Unit) {
    val label = CourseTexts.button(end)
    val face = when (end) {
        FileEnd.SAVED -> Face.SAVED
        FileEnd.CANCEL -> Face.RING
        else -> Face.WORD
    }
    val ground by animateColorAsState(if (face == Face.SAVED) colors.goodGround else colors.card, tween(240), label = "end ground")
    val shown by animateFloatAsState(if (end == FileEnd.WAIT) 0.45f else 1f, tween(150), label = "end shown")
    val press = if (face == Face.SAVED) {
        Modifier
    } else {
        Modifier
            .clickable(end != FileEnd.WAIT, role = Role.Button) { if (face == Face.RING) onCancel() else onSave() }
            .semantics { contentDescription = "$label, $name" }
    }
    Box(Modifier.clip(CircleShape).then(press).heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.alpha(shown).clip(CircleShape).background(ground)) {
            AnimatedContent(
                face,
                transitionSpec = {
                    fadeIn(tween(180, delayMillis = 70)) togetherWith fadeOut(tween(90)) using
                        SizeTransform(clip = false) { _, _ -> spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow) }
                },
                contentAlignment = Alignment.Center,
                label = "file end",
            ) {
                when (it) {
                    // While waiting the word is still "Simpan", only fainter.
                    Face.WORD -> Box(Modifier.heightIn(min = 42.dp).widthIn(min = 88.dp).padding(horizontal = 17.dp), contentAlignment = Alignment.Center) {
                        Text(CourseTexts.button(FileEnd.SAVE), style = Type.small, color = colors.text, maxLines = 1)
                    }
                    Face.RING -> Ring()
                    Face.SAVED -> Saved()
                }
            }
        }
    }
}

@Composable
private fun Ring() {
    Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(26.dp), color = colors.tick, trackColor = colors.track, strokeWidth = 3.dp)
        Spacer(Modifier.size(9.dp).background(colors.text, RoundedCornerShape(2.5.dp)))
    }
}

@Composable
private fun AnimatedVisibilityScope.Saved() {
    Row(
        Modifier.heightIn(min = 29.dp).padding(horizontal = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val pops = Modifier.animateEnterExit(enter = scaleIn(spring(0.6f, Spring.StiffnessMedium), initialScale = 0.25f))
        Icon(Icons.check, contentDescription = null, tint = colors.goodInk, modifier = pops.size(14.dp))
        Text(CourseTexts.button(FileEnd.SAVED), style = Type.mark, color = colors.goodInk, maxLines = 1)
    }
}
