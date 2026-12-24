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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.CelebrationMotion
import dev.ikrar.sulo.shared.NextTask
import dev.ikrar.sulo.shared.Receipt
import dev.ikrar.sulo.shared.SubmitTexts
import dev.ikrar.sulo.shared.TaskFile
import dev.ikrar.sulo.shared.Texts

/** Where the ticket is torn, at the drawn text size, and how round the two bites are. */
private const val TEAR = 126f
private const val BITE = 11f

/** A rounded card with a bite out of each side, [tear] pixels down. */
private fun Density.ticket(size: Size, tear: Float, open: Float): Path {
    val card = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(30.dp.toPx()))) }
    if (open <= 0f) return card
    val bites = Path().apply { listOf(0f, size.width).forEach { x -> addOval(Rect(Offset(x, tear), BITE.dp.toPx() * open)) } }
    return Path().apply { op(card, bites, PathOperation.Difference) }
}

private class TicketShape(private val tear: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(density.ticket(size, tear, 1f))
}

/**
 * [now]: milliseconds into [CelebrationMotion]. Read only while drawing, so the page is laid out once.
 * It falls out of the sky as one piece, with everything that is written on it.
 */
@Composable
fun Ticket(receipt: Receipt, now: () -> Double, onMissing: (String) -> Unit) {
    // Follows the words above it, so large text moves the tear instead of crossing it.
    val drawn = with(LocalDensity.current) { TEAR.dp.toPx() }
    var tear by remember { mutableFloatStateOf(drawn) }
    val screen = LocalWindowInfo.current.containerSize.height
    val falls = Modifier.graphicsLayer {
        translationY = CelebrationMotion.ticketDip(now()).dp.toPx() - CelebrationMotion.ticketAbove(now()).toFloat() * screen
        rotationZ = CelebrationMotion.ticketTilt(now()).toFloat()
        // Else the shadow, which lies outside, is cut off.
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
    Box(Modifier.fillMaxWidth().then(falls)) {
        Paper(tear, now, Modifier.matchParentSize())
        Column {
            Column(
                Modifier
                    .fillMaxWidth()
                    .onSizeChanged { tear = it.height.toFloat() }
                    .heightIn(min = TEAR.dp)
                    .padding(start = 22.dp, top = 27.dp, end = 22.dp, bottom = 26.dp)
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(SubmitTexts.DONE, Modifier.semantics { heading() }, style = Type.moment, color = colors.text, textAlign = TextAlign.Center)
                Text(receipt.received, Modifier.padding(top = 9.dp), style = Type.count, color = colors.muted, textAlign = TextAlign.Center)
            }
            Column(Modifier.padding(start = 22.dp, top = 15.dp, end = 22.dp, bottom = 8.dp)) {
                TicketFile(receipt, now)
                Facts(receipt, onMissing)
            }
        }
    }
}

@Composable
private fun Paper(tear: Float, now: () -> Double, modifier: Modifier) {
    val shape = remember(tear) { TicketShape(tear) }
    val page = colors.page
    val dash = colors.dash
    Spacer(
        modifier
            .shade(shape, Fixed.paperShade, 0.22f, 22.dp, 52.dp, 0.dp)
            .drawBehind {
                val open = CelebrationMotion.tear(now()).toFloat()
                drawPath(ticket(size, tear, open), page)
                // Uncovered from the middle, so the dashes themselves stand still.
                val half = (size.width / 2 - 24.dp.toPx()) * open
                val middle = size.width / 2
                clipRect(left = middle - half, right = middle + half) {
                    val ends = 24.dp.toPx()
                    val pattern = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()))
                    drawLine(dash, Offset(ends, tear), Offset(size.width - ends, tear), 2.dp.toPx(), pathEffect = pattern)
                }
            },
    )
}

@Composable
private fun TicketFile(receipt: Receipt, now: () -> Double) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FileStack(receipt.files)
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
            Text(receipt.fileTitle, style = Type.row, color = colors.text, maxLines = 2, overflow = TextOverflow.MiddleEllipsis)
            Text(receipt.fileLine, style = Type.caption, color = colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        // Stamped when the ticket tears open.
        val arrived = Modifier.graphicsLayer {
            val open = CelebrationMotion.tear(now()).toFloat()
            alpha = open
            scaleX = 0.5f + 0.5f * open
            scaleY = scaleX
        }
        Icon(Icons.received, contentDescription = null, tint = colors.received, modifier = arrived.size(26.dp))
    }
}

/** One line for them all, so the ticket is as large as for one: up to three icons in a fan. */
@Composable
private fun FileStack(files: List<TaskFile>) {
    if (files.size == 1) return FileIcon(icon = iconOf(files[0].look))
    Box(Modifier.width(if (files.size == 2) 54.dp else 60.dp)) {
        for (i in minOf(files.size, 3) - 1 downTo 0) FileIcon(Modifier.offset(x = 9.dp * i, y = (-2).dp * i).rotate(8f * i), iconOf(files[i].look))
    }
}

@Composable
private fun Facts(receipt: Receipt, onMissing: (String) -> Unit) {
    val context = LocalContext.current
    Column {
        Column(Modifier.padding(top = 19.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Fact("Tugas", receipt.name)
            Fact(Texts.COURSE, receipt.course)
            Fact(Texts.DUE, receipt.due, if (receipt.onTime) colors.onTime else colors.text)
        }
        Box(
            Modifier
                .padding(top = 6.dp)
                .fillMaxWidth()
                .clip(CircleShape)
                .clickable(role = Role.Button) { if (receipt.link.isEmpty() || !context.openPage(receipt.link)) onMissing(SubmitTexts.SEE) }
                .heightIn(min = 48.dp),
            contentAlignment = Alignment.Center,
        ) { Text(SubmitTexts.SEE, style = Type.link, color = colors.link) }
    }
}

@Composable
private fun Fact(label: String, value: String, ink: Color = colors.text) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(label, style = Type.fact, color = colors.muted)
        Text(value, Modifier.weight(1f), style = Type.factValue, color = ink, textAlign = TextAlign.End)
    }
}

@Composable
fun NextCard(next: NextTask, now: () -> Double, onNext: (String) -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier
            .graphicsLayer {
                val here = CelebrationMotion.next(now()).toFloat()
                alpha = here
                translationY = 12.dp.toPx() * (1 - here)
            }
            .fillMaxWidth()
            .clip(shape)
            .background(colors.momentGlass)
            .border(1.dp, colors.momentLine, shape)
            .clickable(role = Role.Button) { onNext(next.id) }
            .heightIn(min = 66.dp)
            .padding(start = 12.dp, top = 10.dp, end = 14.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(R.drawable.clock_glass), null, Modifier.size(46.dp))
        Column(Modifier.weight(1f)) {
            Text(SubmitTexts.NEXT, style = Type.momentHint, color = colors.momentHint)
            Text(next.line, style = Type.heading, color = colors.text)
        }
        Icon(Icons.next, contentDescription = null, tint = colors.text, modifier = Modifier.size(18.dp))
    }
}
