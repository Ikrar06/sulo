package dev.ikrar.sulo.coba

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import dev.ikrar.sulo.shared.cutMiddle
import kotlin.math.roundToInt

/**
 * Any text that may be longer than its place. It is cut in the middle, on any number of lines, which Android's own text can
 * only do on one. A screen reader still gets all of it.
 */
@Composable
fun NameText(words: String, modifier: Modifier = Modifier, style: TextStyle, color: Color, maxLines: Int) {
    val measurer = rememberTextMeasurer()
    val face = style.copy(color = color)
    var laid by remember { mutableStateOf<TextLayoutResult?>(null) }
    val policy = remember(words, face, maxLines, measurer) { NamePolicy(words, face, maxLines, measurer) { laid = it } }
    Layout(modifier.semantics { text = AnnotatedString(words) }.drawBehind { laid?.let { drawText(it) } }, policy)
}

private val DASH = Regex("[-_]")
private const val BREAKS_AFTER = " \u00a0\u200b-_/\n"

private class NamePolicy(
    private val words: String,
    private val face: TextStyle,
    private val maxLines: Int,
    private val measurer: TextMeasurer,
    private val onLaid: (TextLayoutResult) -> Unit,
) : MeasurePolicy {
    private fun lay(text: String, room: Constraints) = measurer.measure(text, face, maxLines = maxLines, constraints = room)

    /** "laporan-hidrolika.pd" over "f" reads as two names. */
    private fun splitsWord(laid: TextLayoutResult): Boolean {
        val text = laid.layoutInput.text
        return (0 until laid.lineCount - 1).any { line ->
            val end = laid.getLineEnd(line)
            end in 1 until text.length && text[end - 1] !in BREAKS_AFTER && !text[end].isWhitespace()
        }
    }

    private fun shown(room: Constraints): TextLayoutResult {
        val whole = lay(words, room)
        if (whole.hasVisualOverflow) return lay(cutMiddle(words) { !lay(it, room).hasVisualOverflow }, room)
        if (!splitsWord(whole)) return whole
        // File names have no spaces: they may go on after their own dashes.
        val softer = lay(words.replace(DASH, "$0\u200b"), room)
        return if (softer.hasVisualOverflow || splitsWord(softer)) whole else softer
    }

    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val result = shown(Constraints(constraints.minWidth, constraints.maxWidth))
        onLaid(result)
        val width = constraints.constrainWidth(result.size.width)
        return layout(width, constraints.constrainHeight(result.size.height), mapOf(FirstBaseline to result.firstBaseline.roundToInt())) {}
    }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) = shown(Constraints(maxWidth = width)).size.height

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) = shown(Constraints(maxWidth = width)).size.height

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int) = 0

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int) = lay(words, Constraints()).size.width
}
