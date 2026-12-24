package dev.ikrar.sulo.coba

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import dev.ikrar.sulo.shared.Mascot
import dev.ikrar.sulo.shared.MascotMoment
import dev.ikrar.sulo.shared.Spark
import dev.ikrar.sulo.shared.StarTone

/** Draws what the core works out for a moment. Everything is a path at the screen's own size, so nothing is ever soft. */
class MascotPainter {
    private val path = Path().apply { fillType = PathFillType.NonZero }

    /** [foot] is where its foot stands at rest, in pixels; [unit] is how many pixels one drawn pixel is. */
    fun DrawScope.mascot(moment: MascotMoment, foot: Offset, unit: Float) {
        val drawn = Mascot.draw(moment.pose, moment.eyes)
        withTransform({
            translate(foot.x + moment.x.toFloat() * unit, foot.y + moment.y.toFloat() * unit)
            scale(unit, unit, Offset.Zero)
            rotate(moment.tilt.toFloat(), Offset.Zero)
        }) {
            drawPath(curves(drawn.back), BACK)
            drawPath(curves(drawn.front), FRONT)
            drawPath(curves(drawn.face), FACE)
            for (eye in listOf(drawn.leftEye, drawn.rightEye)) {
                drawPath(curves(eye), Color.White)
                if (drawn.eyeRound > 0f) drawPath(path, Color.White, style = Stroke(drawn.eyeRound, join = StrokeJoin.Round))
            }
        }
    }

    /** [origin] is where the core's zero lies. */
    fun DrawScope.stars(sparks: List<Spark>, origin: Offset, unit: Float) = sparks.forEach { spark ->
        if (spark.shown <= 0 || spark.size <= 0) return@forEach
        withTransform({
            translate(origin.x + spark.x.toFloat() * unit, origin.y + spark.y.toFloat() * unit)
            rotate(spark.turn.toFloat(), Offset.Zero)
            // The star is drawn 22 across, from its corner.
            val size = spark.size.toFloat() * unit / 22f
            scale(size, size, Offset.Zero)
            translate(-11f, -11f)
        }) { drawPath(STAR, tone(spark.tone), alpha = spark.shown.toFloat().coerceIn(0f, 1f)) }
    }

    private fun curves(points: FloatArray): Path = path.apply {
        rewind()
        moveTo(points[0], points[1])
        for (i in 2 until points.size step 6) cubicTo(points[i], points[i + 1], points[i + 2], points[i + 3], points[i + 4], points[i + 5])
        close()
    }

    private companion object {
        val FACE = Color(0xFF0B0B10)
        val BACK = Brush.linearGradient(listOf(Color(0xFFFFD24A), Color(0xFFFF9A1F)), Offset(47.7f, -166.2f), Offset(-29.3f, -19.8f))
        val FRONT = Brush.linearGradient(listOf(Color(0xFFFFD24A), Color(0xFFFF9A1F), Color(0xFFFF4F33)), Offset(45.6f, -196.9f), Offset(-60.1f, 0.6f))
        val STAR = Icons.starPath
    }
}

private fun tone(tone: StarTone) = when (tone) {
    StarTone.GOLD -> Fixed.starGold
    StarTone.ORANGE -> Fixed.starOrange
    StarTone.WHITE -> Color.White
}
