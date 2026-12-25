package dev.ikrar.sulo.coba

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.CourseSkeleton
import dev.ikrar.sulo.shared.CourseTexts

/** An empty list: in the middle of the free space while it fits, scrolling when the text is large. */
@Composable
fun EmptyPart(art: Int, title: String, hint: String, bottom: Dp, action: @Composable () -> Unit = {}) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(start = 24.dp, top = 16.dp, end = 24.dp, bottom = bottom),
            contentAlignment = Alignment.Center,
        ) { EmptyWords(art, title, hint, action = action) }
    }
}

@Composable
fun EmptyWords(art: Int, title: String, hint: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Column(modifier.widthIn(max = 300.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Image(painterResource(art), contentDescription = null, modifier = Modifier.size(92.dp))
        Text(title, Modifier.semantics { heading() }, style = Type.emptyTitle, color = colors.text, textAlign = TextAlign.Center)
        Text(hint, style = Type.emptyHint.copy(lineBreak = LineBreak.Heading), color = colors.muted, textAlign = TextAlign.Center)
        action()
    }
}

@Composable
fun ChooseButton(onClick: () -> Unit) = EmberButton(CourseTexts.CHOOSE, Modifier.padding(top = 4.dp), height = 47.dp, onClick = onClick)

@Composable
fun CourseRowsSkeleton(edge: Dp, modifier: Modifier = Modifier) {
    val sheen = rememberSheen()
    val tones = listOf(colors.bone, colors.boneLight, colors.bone)
    Column(
        modifier.clearAndSetSemantics {
            contentDescription = CourseTexts.LOADING
            liveRegion = LiveRegionMode.Polite
        },
    ) {
        CourseSkeleton.rows.forEach { row ->
            Row(
                Modifier.fillMaxWidth().height(65.dp).padding(horizontal = edge),
                horizontalArrangement = Arrangement.spacedBy(13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Bone(42.dp, 42.dp, sheen, tones, radius = 12.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.5.dp)) {
                    Bone(row.name.dp, 11.9.dp, sheen, tones)
                    Bone(row.line.dp, 10.1.dp, sheen, tones)
                }
                if (row.fresh) Bone(52.dp, 29.dp, sheen, tones)
                Bone(44.dp, 44.dp, sheen, tones)
            }
        }
        Box(Modifier.height(48.dp).padding(horizontal = edge), contentAlignment = Alignment.CenterStart) { Bone(104.dp, 11.9.dp, sheen, tones) }
    }
}

/** The inside of a course page while SIKOLA has not answered yet. */
@Composable
fun CourseBodySkeleton() {
    val sheen = rememberSheen()
    val tones = listOf(colors.bone, colors.boneLight, colors.bone)
    Column(
        Modifier.fillMaxWidth().clearAndSetSemantics {
            contentDescription = CourseTexts.LOADING_PART
            liveRegion = LiveRegionMode.Polite
        },
    ) {
        CourseSkeleton.files.forEachIndexed { i, files ->
            Row(Modifier.fillMaxWidth().padding(top = if (i == 0) 22.dp else 18.dp, bottom = 4.5.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Bone(if (i == 0) 96.dp else 104.dp, 13.dp, sheen, tones)
                if (i == 0) Bone(32.dp, 10.4.dp, sheen, tones)
            }
            files.forEach { file ->
                Row(Modifier.fillMaxWidth().height(65.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { Bone(40.dp, 40.dp, sheen, tones, radius = 12.dp) }
                    // The bars may not push the pill out on a narrow phone.
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.5.dp)) {
                        Bone(file.name.dp, 11.9.dp, sheen, tones)
                        Bone(file.line.dp, 10.1.dp, sheen, tones)
                    }
                    Bone(file.pill.dp, file.pillHeight.dp, sheen, tones)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Bone(108.dp, 13.dp, sheen, tones)
            Bone(90.dp, 10.4.dp, sheen, tones)
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val gap = 5.dp
            val piece = (maxWidth - gap * (CourseSkeleton.PIECES - 1)) / CourseSkeleton.PIECES
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                repeat(CourseSkeleton.PIECES) { Bone(piece, 24.dp, sheen, tones, radius = 8.dp) }
            }
        }
        Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(16.dp)) {
            CourseSkeleton.legend.forEach { Bone(it.dp, 10.1.dp, sheen, tones) }
        }
    }
}
