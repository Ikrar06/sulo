package dev.ikrar.sulo.coba

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.DetailSkeleton
import dev.ikrar.sulo.shared.ListShows
import dev.ikrar.sulo.shared.SkeletonRow
import dev.ikrar.sulo.shared.TaskListState
import dev.ikrar.sulo.shared.TaskSkeleton
import dev.ikrar.sulo.shared.Texts

/**
 * What stands where the list would be. In the middle while it fits; with large text it scrolls instead of being cut.
 * [large]: alone on a tablet's one wide sheet, where Figma draws everything a quarter bigger.
 */
@Composable
fun EmptyList(state: TaskListState, large: Boolean, bottom: Dp, modifier: Modifier = Modifier) {
    val scale = if (large) 1.25f else 1f
    BoxWithConstraints(modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = bottom),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier.widthIn(max = 300.dp * scale).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp * scale),
            ) {
                Art(state.shows, scale)
                val title = Texts.emptyTitle(state.shows)
                if (title.isNotEmpty()) {
                    Text(
                        title,
                        Modifier.semantics { heading() },
                        style = if (large) Type.emptyTitleLarge else Type.emptyTitle,
                        color = colors.text,
                        textAlign = TextAlign.Center,
                    )
                }
                Text(
                    Texts.emptyHint(state),
                    style = if (large) Type.emptyHintLarge else Type.emptyHint,
                    color = colors.muted,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun Art(shows: ListShows, scale: Float) {
    when (shows) {
        ListShows.NONE_YET -> Image(painterResource(R.drawable.tasks_glass), null, Modifier.size(92.dp * scale))
        ListShows.ALL_CLEAR -> Image(painterResource(R.drawable.mascot), null, Modifier.size(150.dp * scale, 152.6.dp * scale))
        ListShows.NO_MATCH -> Icon(Icons.search, null, Modifier.size(44.dp * scale), tint = colors.text)
        ListShows.LOADING, ListShows.LIST, ListShows.NOTHING_HERE -> Unit
    }
}

/** From -0.5 to 1.5: where the light is on each bar. Phones with animations off get plain bars. */
@Composable
fun rememberSheen(): State<Float> = rememberInfiniteTransition(label = "sheen").animateFloat(
    initialValue = -0.5f,
    targetValue = 1.5f,
    animationSpec = infiniteRepeatable(tween(SHEEN_MS, easing = LinearEasing)),
    label = "sheen",
)

private const val SHEEN_MS = 1_600

/** The bar on the sky that stands for the line under "Tugas". */
@Composable
fun CountSkeleton(width: Dp = 114.dp) {
    val sheen = rememberSheen()
    // As tall as the line it stands for, so nothing moves when the words come.
    Box(Modifier.height(20.dp), contentAlignment = Alignment.CenterStart) {
        Bone(width, 11.5.dp, sheen, listOf(colors.boneSky, colors.boneSkyLight, colors.boneSky))
    }
}

/** The list's own shape while nothing has been read yet. */
@Composable
fun ListSkeleton(edge: Dp) {
    val sheen = rememberSheen()
    val tones = listOf(colors.bone, colors.boneLight, colors.bone)
    Column(
        Modifier.fillMaxSize().clipToBounds().clearAndSetSemantics {
            contentDescription = Texts.LOADING
            liveRegion = LiveRegionMode.Polite
        },
    ) {
        TaskSkeleton.groups.forEachIndexed { i, rows ->
            Bone(104.dp, 13.dp, sheen, tones, Modifier.padding(start = edge, top = if (i == 0) 13.5.dp else 18.5.dp, bottom = 4.5.dp))
            rows.forEach { SkeletonLine(it, edge, sheen, tones) }
        }
    }
}

/** Only a few rows, for a page that shows more than tasks. */
@Composable
fun TaskBones(edge: Dp, rows: Int) {
    val sheen = rememberSheen()
    val tones = listOf(colors.bone, colors.boneLight, colors.bone)
    Column(Modifier.clearAndSetSemantics {}) { TaskSkeleton.groups.flatten().take(rows).forEach { SkeletonLine(it, edge, sheen, tones) } }
}

/** A tablet's right panel while the list beside it is still being read. */
@Composable
fun DetailBones() {
    val sheen = rememberSheen()
    val tones = listOf(colors.bone, colors.boneLight, colors.bone)
    // The list beside it already says that tasks are being read.
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds().clearAndSetSemantics {}) {
        DetailSkeleton.bars(maxWidth.value.toDouble()).forEach {
            Bone(it.width.dp, it.height.dp, sheen, tones, Modifier.offset(it.x.dp, it.y.dp), it.radius.dp)
        }
    }
}

@Composable
private fun SkeletonLine(row: SkeletonRow, edge: Dp, sheen: State<Float>, tones: List<Color>) {
    Row(Modifier.fillMaxWidth().height(54.dp).padding(horizontal = edge), verticalAlignment = Alignment.CenterVertically) {
        Bone(26.dp, 26.dp, sheen, tones)
        Column(Modifier.weight(1f).padding(start = 13.dp), verticalArrangement = Arrangement.spacedBy(8.5.dp)) {
            Bone(row.name.dp, 11.9.dp, sheen, tones)
            Bone(row.course.dp, 10.1.dp, sheen, tones)
        }
        Bone(row.due.dp, 10.4.dp, sheen, tones)
    }
}

@Composable
fun Bone(width: Dp, height: Dp, sheen: State<Float>, tones: List<Color>, modifier: Modifier = Modifier, radius: Dp = height / 2) {
    // The light is read while drawing, so a moving sheen never lays the page out again.
    Spacer(
        modifier.size(width, height).drawBehind {
            val middle = sheen.value * size.width
            val half = size.width / 2
            val brush = Brush.linearGradient(tones, start = Offset(middle - half, 0f), end = Offset(middle + half, 0f))
            drawRoundRect(brush, cornerRadius = CornerRadius(radius.toPx()))
        },
    )
}
