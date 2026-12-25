package dev.ikrar.sulo.coba

import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.EntryMotion
import dev.ikrar.sulo.shared.EntryStore
import dev.ikrar.sulo.shared.EntryTexts
import dev.ikrar.sulo.shared.EntryTone
import dev.ikrar.sulo.shared.SkyMood
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val PAGES = 3

/** The three skies of the introduction: this hour's, the afternoon the clock on the second page shows, and the night. */
private fun moods(here: SkyMood, dark: Boolean) = listOf(here, if (dark) SkyMood.AFTERNOON_DARK else SkyMood.AFTERNOON, SkyMood.NIGHT)

/** [playing] false: the opening still covers it. */
@Composable
fun Introduction(entry: EntryStore, page: Int, wide: Boolean, playing: Boolean) {
    val pager = rememberPagerState(page.coerceAtLeast(0)) { PAGES }
    // The button and "Kembali" turn the page; a finger does too, and then the store is told.
    LaunchedEffect(page) { if (page >= 0 && page != pager.settledPage) pager.animateScrollToPage(page, animationSpec = tween(TURN_MS)) }
    LaunchedEffect(pager, playing) { snapshotFlow { pager.settledPage }.collect { if (playing && it != entry.state.value.page) entry.page(it) } }
    val skies = moods(LocalMood.current, isDark())
    Skies(pager, skies, wide)
    val near by remember(pager) { derivedStateOf { pager.currentPage } }
    StatusBarInk(onSky = false, onCamera = skies[near].dark)
    val shown by animateFloatAsState(if (playing) 1f else 0f, tween(260), label = "in")
    // Composed under the opening already, so that nothing has to be built while Sulo is in the air.
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = shown }) {
        if (wide) WideIntroduction(entry, pager, skies, playing) else NarrowIntroduction(entry, pager, skies, playing)
        Box(Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(top = 8.dp, end = 24.dp)) {
            SuloTheme(dark = skies[near].dark) { SkipPill(entry::skip) }
        }
    }
}

private const val TURN_MS = 480

/** The next hour comes up over the one before as the page is drawn aside. The first one is what the opening ended in. */
@Composable
private fun Skies(pager: PagerState, moods: List<SkyMood>, wide: Boolean) {
    for (i in 1 until PAGES) {
        val picture = rememberPicture(wayOf(moods[i], wide).sky) ?: continue
        Image(
            picture, contentDescription = null,
            Modifier.fillMaxSize().graphicsLayer { alpha = (pager.currentPage + pager.currentPageOffsetFraction - (i - 1)).coerceIn(0f, 1f) },
            contentScale = ContentScale.Crop,
        )
    }
}

/** Large, so it is read while the page before it is still being looked at. */
@Composable
private fun rememberPicture(@DrawableRes id: Int): ImageBitmap? {
    val resources = LocalResources.current
    return produceState<ImageBitmap?>(null, id) { value = withContext(Dispatchers.Default) { ImageBitmap.imageResource(resources, id) } }.value
}

@Composable
private fun NarrowIntroduction(entry: EntryStore, pager: PagerState, skies: List<SkyMood>, playing: Boolean) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), beyondViewportPageCount = 1) { i ->
            SuloTheme(dark = skies[i].dark) {
                Column(Modifier.fillMaxSize().padding(top = 44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Art(i, playing && pager.currentPage == i, Modifier.weight(1f))
                    Words(i)
                }
            }
        }
        SuloTheme(dark = skies[pager.currentPage].dark) { Dots(pager.currentPage, Modifier.padding(vertical = 22.dp)) }
        NextButton(entry, pager, Modifier.padding(horizontal = 22.dp).widthIn(max = 420.dp).fillMaxWidth())
    }
}

/** The picture is drawn aside, the words and the button stay on their side. */
@Composable
private fun WideIntroduction(entry: EntryStore, pager: PagerState, skies: List<SkyMood>, playing: Boolean) {
    Row(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        HorizontalPager(pager, Modifier.weight(1f).fillMaxHeight(), beyondViewportPageCount = 1) { i ->
            SuloTheme(dark = skies[i].dark) { Art(i, playing && pager.currentPage == i, Modifier.fillMaxSize()) }
        }
        Grown(1.25f, Modifier.weight(1f)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Crossfade(pager.currentPage, animationSpec = tween(TURN_MS / 2), label = "words") { SuloTheme(dark = skies[it].dark) { Words(it) } }
                SuloTheme(dark = skies[pager.currentPage].dark) { Dots(pager.currentPage, Modifier.padding(vertical = 34.dp)) }
                NextButton(entry, pager, Modifier.width(346.dp))
            }
        }
    }
}

/** Everything in it [scale] as large, letters too. */
@Composable
fun Grown(scale: Float, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    Box(modifier, contentAlignment = Alignment.Center) {
        CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale), content = content)
    }
}

@Composable
private fun NextButton(entry: EntryStore, pager: PagerState, modifier: Modifier) =
    EmberButton(if (pager.currentPage == PAGES - 1) EntryTexts.START else EntryTexts.NEXT, modifier) { entry.next() }

@Composable
private fun SkipPill(onSkip: () -> Unit) {
    Box(
        Modifier.clip(CircleShape).background(colors.momentGlass).border(1.dp, colors.momentLine, CircleShape).clickable(role = Role.Button, onClick = onSkip)
            .heightIn(min = 44.dp).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(EntryTexts.SKIP, style = Type.time, color = colors.text) }
}

@Composable
private fun Dots(page: Int, modifier: Modifier) {
    Row(modifier.clearAndSetSemantics { contentDescription = EntryTexts.pageLabel(page) }, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        repeat(PAGES) { i ->
            val long by animateDpAsState(if (i == page) 24.dp else 8.dp, label = "dot")
            Box(Modifier.size(long, 8.dp).background(colors.text.copy(alpha = if (i == page) 1f else 0.3f), CircleShape))
        }
    }
}

@Composable
private fun Words(page: Int) {
    val phone = thisPhone()
    val (title, line) = when (page) {
        0 -> EntryTexts.DEADLINES to EntryTexts.DEADLINES_LINE
        1 -> EntryTexts.REMINDED to EntryTexts.REMINDED_LINE
        else -> EntryTexts.yours(phone) to EntryTexts.YOURS_LINE
    }
    Column(Modifier.padding(horizontal = 24.dp).widthIn(max = 342.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Two lines in all three, so that nothing jumps.
        Text(title, Modifier.widthIn(max = 300.dp).semantics { heading() }, style = Type.entry, color = colors.text, textAlign = TextAlign.Center, minLines = 2)
        Text(line, style = Type.emptyHint, color = colors.text, textAlign = TextAlign.Center, minLines = 1)
    }
}

private const val ART_WIDE = 390f
private const val ART_HIGH = 424f

/** One picture for all sizes: drawn 390 by 424, and as large as its room allows. */
@Composable
private fun Art(page: Int, running: Boolean, modifier: Modifier) {
    val now = rememberPageClock(running, lives = page == 0, beat = (EntryMotion.CLICK_MS to HapticFeedbackType.SegmentTick).takeIf { page == PAGES - 1 })
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val fit = min(min(maxWidth.value / ART_WIDE, maxHeight.value / ART_HIGH), 1.4f)
        val density = LocalDensity.current
        // Inside a picture the letters keep the size they are drawn in; the words under it are the ones to read.
        CompositionLocalProvider(LocalDensity provides Density(density.density * fit, 1f)) {
            Box(Modifier.requiredSize(ART_WIDE.dp, ART_HIGH.dp).clearAndSetSemantics {}, contentAlignment = Alignment.TopCenter) {
                when (page) {
                    0 -> Deadlines(now)
                    1 -> Reminded(now)
                    else -> Yours(now)
                }
            }
        }
    }
}

private val PaperCard = RoundedCornerShape(22.dp)

/** Sulo behind three cards that are dealt in front of it. */
@Composable
private fun Deadlines(now: () -> Double) {
    LiveSulo(0.83f, Modifier.padding(top = 4.dp)) { EntryMotion.sulo(now()) }
    EntryTexts.cards.forEachIndexed { i, card ->
        val x = listOf(-3, 7, -5)[i].dp
        Row(
            Modifier.padding(top = (166 + 86 * i).dp).offset(x = x).arrives { EntryMotion.card(i, now()) }.width(318.dp)
                .shade(PaperCard, Fixed.paperShade, 0.3f, 16.dp, 32.dp, (-12).dp).clip(PaperCard).background(colors.sheet).heightIn(min = 74.dp).padding(start = 20.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(card.title, style = Type.row, color = colors.text, maxLines = 1)
                Text(card.course, style = Type.caption, color = colors.muted, maxLines = 1)
            }
            val (ground, ink) = when (card.tone) {
                EntryTone.RED -> colors.badGround to colors.badInk
                EntryTone.ORANGE -> colors.dueGround to colors.dueInk
                EntryTone.BLUE -> colors.markGround to colors.markInk
            }
            Text(card.due, Modifier.background(ground, RoundedCornerShape(14.dp)).padding(horizontal = 11.dp, vertical = 7.dp), style = Type.time, color = ink, maxLines = 1)
        }
    }
}

/** A phone's lock screen, on which the clock turns and the notices drop in. */
@Composable
private fun Reminded(now: () -> Double) {
    val clock by remember { derivedStateOf { EntryMotion.clock(now()) } }
    Column(Modifier.padding(top = 14.dp).arrives { EntryMotion.rise(0, now()) }, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(EntryTexts.CLOCK_DAY, style = Type.link, color = colors.text)
        Text(clock, style = Type.entryClock, color = colors.text)
    }
    EntryTexts.notices.forEachIndexed { i, notice ->
        val art = listOf(R.drawable.reminder_glass, R.drawable.grade_glass, R.drawable.calendar_glass)[i]
        NoticeCard(notice.title, notice.line, art, colors.sheet, Modifier.padding(top = (156 + 80 * i).dp).arrives { EntryMotion.notice(i, now()) }.width(346.dp))
    }
}

@Composable
fun NoticeCard(title: String, line: String, @DrawableRes art: Int, ground: Color, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier.clip(shape).background(ground).heightIn(min = 70.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassPicture(art)
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.row, color = colors.text)
            Text(line, style = Type.caption, color = colors.muted)
        }
    }
}

/** The lock falls in and clicks shut over what it keeps. */
@Composable
private fun Yours(now: () -> Double) {
    LockArt(now, Modifier.padding(top = 18.dp))
    val shape = RoundedCornerShape(26.dp)
    Column(
        Modifier.padding(top = 186.dp).arrives { EntryMotion.rise(1, now()) }.width(310.dp).clip(shape).background(colors.momentGlass)
            .border(1.dp, colors.momentLine, shape).padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        EntryTexts.kept.forEachIndexed { i, kept ->
            val art = listOf(R.drawable.tasks_glass, R.drawable.grade_glass, R.drawable.attendance_glass)[i]
            Row(Modifier.fillMaxWidth().height(56.dp).arrives { EntryMotion.rise(3 + 2 * i, now()) }, verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(art), contentDescription = null, Modifier.size(40.dp))
                Text(kept, Modifier.padding(start = 12.dp).weight(1f), style = Type.row, color = colors.text)
                Text(EntryTexts.keptHere(thisPhone()), style = Type.caption, color = colors.momentHint)
                Icon(Icons.received, contentDescription = null, Modifier.padding(start = 12.dp).size(22.dp), tint = colors.received)
            }
        }
    }
}

@Composable
fun LockArt(now: () -> Double, modifier: Modifier = Modifier) {
    Box(modifier.size(132.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            EntryMotion.rings(now()).forEach {
                drawCircle(Color.White, it.radius.toFloat() * density, center + Offset(0f, 8.dp.toPx()), alpha = it.shown.toFloat(), style = Stroke(it.thick.toFloat() * density))
            }
        }
        Image(painterResource(R.drawable.lock_glass), contentDescription = null, Modifier.fillMaxSize().arrives { EntryMotion.lock(now()) })
    }
}
