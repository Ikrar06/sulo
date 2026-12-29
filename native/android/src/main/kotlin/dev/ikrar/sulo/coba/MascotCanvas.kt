package dev.ikrar.sulo.coba

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.Celebration
import dev.ikrar.sulo.shared.Ember
import dev.ikrar.sulo.shared.Mascot
import dev.ikrar.sulo.shared.MascotEye
import dev.ikrar.sulo.shared.MascotGroove
import dev.ikrar.sulo.shared.MascotMoment
import dev.ikrar.sulo.shared.MascotMood
import dev.ikrar.sulo.shared.MascotPose
import dev.ikrar.sulo.shared.Spark
import dev.ikrar.sulo.shared.StarTone
import dev.ikrar.sulo.shared.smoothly
import dev.ikrar.sulo.shared.still
import kotlin.math.max
import kotlin.math.min

/** The colours of the flame, one small picture for each shade; read once, for as long as the app lives. */
private object Skins {
    private var read: List<Bitmap>? = null
    private val all = intArrayOf(R.drawable.flame_normal, R.drawable.flame_bright, R.drawable.flame_alarm, R.drawable.flame_dim, R.drawable.flame_blue)

    fun of(resources: android.content.res.Resources): List<Bitmap> = read ?: all.map { BitmapFactory.decodeResource(resources, it) }.also { read = it }
}

/** Outside a page, for a picture of its own. */
fun mascotPainter(resources: android.content.res.Resources) = MascotPainter(Skins.of(resources))

@Composable
fun rememberMascotPainter(): MascotPainter {
    val resources = LocalResources.current
    return remember { MascotPainter(Skins.of(resources)) }
}

/** Sulo standing still, at [scale] of the size it is drawn in. */
@Composable
fun StillSulo(mood: MascotMood, scale: Float, modifier: Modifier = Modifier) {
    val painter = rememberMascotPainter()
    val moment = remember(mood) { still(mood) }
    Canvas(modifier.size((Celebration.MASCOT_WIDTH * scale).dp, (Celebration.MASCOT_HEIGHT * scale).dp).clearAndSetSemantics {}) {
        val unit = scale * density
        with(painter) { mascot(moment, Offset(Mascot.FOOT_X.toFloat(), Mascot.FOOT_Y.toFloat()) * unit, unit) }
    }
}

/** Draws what the core works out for a moment: the outline is sharp at any size, the soft colours are bent along with it. */
class MascotPainter(private val skins: List<Bitmap>) {
    private val body = Path()
    private val hole = Path()
    private val bit = Path()
    private val colours = Paint(Paint.FILTER_BITMAP_FLAG)

    /** [foot] is where its foot stands at rest, in pixels; [unit] is how many pixels one drawn pixel is. */
    fun DrawScope.mascot(moment: MascotMoment, foot: Offset, unit: Float) {
        val drawn = Mascot.draw(moment.pose, moment.eyes)
        val own = unit * Mascot.DRAWN.toFloat()
        withTransform({
            translate(foot.x + moment.x.toFloat() * unit, foot.y + moment.y.toFloat() * unit)
            scale(own, own, Offset.Zero)
            rotate(moment.tilt.toFloat(), Offset.Zero)
        }) {
            curves(body, drawn.outline)
            clipPath(body) { drawIntoCanvas { lay(it.nativeCanvas, drawn.mesh, moment.pose) } }
            drawn.eyes.forEach { eye(it) }
            drawn.grooves.forEach { groove(it) }
        }
    }

    /** The other shades melt over the first one: the cells do not overlap, so no seam shows. */
    private fun lay(canvas: android.graphics.Canvas, mesh: FloatArray, pose: MascotPose) {
        doubleArrayOf(1.0, pose.bright, pose.alarm, pose.dim, pose.blue).forEachIndexed { i, much ->
            if (much < 0.004) return@forEachIndexed
            colours.alpha = (255 * min(1.0, much)).toInt()
            canvas.drawBitmapMesh(skins[i], Mascot.COLUMNS, Mascot.ROWS, mesh, 0, null, 0, colours)
        }
    }

    /** A hole in the flame, lit from its own outline. */
    private fun DrawScope.eye(eye: MascotEye) {
        rounded(hole, eye.points)
        // The ledge under it catches the light: the same outline, a few times, each a little lower.
        for (i in 5 downTo 1) translate(0f, i * (0.55f + 1.35f * eye.thick)) { drawPath(hole, LEDGE, alpha = 0.13f) }
        val rim = Brush.verticalGradient(0f to RIM.copy(alpha = 0.12f), 0.5f to RIM.copy(alpha = 0.35f), 1f to LIP, startY = eye.top, endY = eye.bottom)
        drawPath(hole, rim, style = Stroke(5f, join = StrokeJoin.Round))
        drawPath(hole, DEEP)
        clipPath(hole) {
            glow(eye, 0.95f * eye.open, -0.7f, 1f, 0.55f, 1.65f)
            glow(eye, 0.95f * eye.star, -0.7f, 1f, 0.35f, 1.65f)
            glow(eye, 0.9f * eye.happy, 1.25f, 1f, 1.75f, 1f)
            glow(eye, 0.9f * eye.sleep, -1f, 1.25f, 1.2f, 2f)
        }
    }

    /** Its floor glows along the lower lip: rings around a point above it, or below it for a smile, whose lip bends the other way. */
    private fun DrawScope.glow(eye: MascotEye, alpha: Float, middle: Float, squeeze: Float, from: Float, to: Float) {
        if (alpha < 0.01f) return
        val reach = max(from, to)
        val stops = Array(17) { i ->
            val at = i / 16f
            val much = if (to > from) smoothly(from, to, at * reach) else 1 - smoothly(to, from, at * reach)
            at to FLOOR.copy(alpha = (alpha * much).coerceIn(0f, 1f))
        }
        withTransform({
            translate((eye.left + eye.right) / 2, (eye.top + eye.bottom) / 2)
            scale(max(0.01f, (eye.right - eye.left) / 2 / squeeze), max(0.01f, (eye.bottom - eye.top) / 2), Offset.Zero)
        }) { drawRect(Brush.radialGradient(*stops, center = Offset(0f, middle), radius = reach), Offset(-4f, -4f), Size(8f, 8f)) }
    }

    private fun DrawScope.groove(groove: MascotGroove) {
        hole.rewind()
        hole.moveTo(groove.points[0], groove.points[1])
        for (i in 2 until groove.points.size step 2) hole.lineTo(groove.points[i], groove.points[i + 1])
        for (i in 4 downTo 1) translate(0f, i * 1.5f) { drawPath(hole, LEDGE, alpha = 0.2f, style = Stroke(groove.width + 1, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        val fades = Brush.verticalGradient(0f to DEEP, 0.45f to Color(0xFF1E0907), 1f to Color(0xFF4A130D), startY = groove.top, endY = groove.bottom)
        drawPath(hole, fades, style = Stroke(groove.width, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }

    /** Bits of fire: round while they float, a drop while they fly. [middle]: of Sulo's box, in pixels. */
    fun DrawScope.embers(embers: List<Ember>, middle: Offset, unit: Float) = embers.forEach { ember ->
        val r = ember.r.toFloat() * unit
        if (r <= 0) return@forEach
        val back = max(r, ember.tail.toFloat() * unit)
        val drop = min(1f, (back / r - 1) / 1.5f)
        val cx = -(r + (back * 0.7f - r) * drop)
        val cy = r * (0.552f + (0.2f - 0.552f) * drop)
        withTransform({
            translate(middle.x + ember.x.toFloat() * unit, middle.y + ember.y.toFloat() * unit)
            rotate(ember.turn.toFloat(), Offset.Zero)
        }) {
            bit.rewind()
            bit.moveTo(0f, -r)
            bit.cubicTo(r * 0.552f, -r, r, -r * 0.552f, r, 0f)
            bit.cubicTo(r, r * 0.552f, r * 0.552f, r, 0f, r)
            bit.cubicTo(-r * 0.552f, r, cx, cy, -back, 0f)
            bit.cubicTo(cx, -cy, -r * 0.552f, -r, 0f, -r)
            bit.close()
            val (light, deep) = EMBERS[ember.colour]
            drawPath(bit, Brush.horizontalGradient(listOf(deep, light), startX = -back, endX = r))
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

    private fun curves(path: Path, points: FloatArray) = path.run {
        rewind()
        moveTo(points[0], points[1])
        for (i in 2 until points.size step 6) cubicTo(points[i], points[i + 1], points[i + 2], points[i + 3], points[i + 4], points[i + 5])
        close()
    }

    /** Through the middles between the points, which bend it there. */
    private fun rounded(path: Path, o: FloatArray) = path.run {
        val n = o.size
        fun middle(i: Int, axis: Int) = (o[(i + axis) % n] + o[(i + 2 + axis) % n]) / 2
        rewind()
        moveTo(middle(0, 0), middle(0, 1))
        for (i in 2..n step 2) quadraticTo(o[i % n], o[(i + 1) % n], middle(i, 0), middle(i, 1))
        close()
    }

    private companion object {
        val DEEP = Color(0xFF160706)
        val FLOOR = Color(0xFF5E1A11)
        val LEDGE = Color(0xFFFFD0A4)
        val RIM = Color(0xFFFFC48C)
        val LIP = Color(0xF2FFD9B4)
        val EMBERS = listOf(Color(0xFFFFE08A) to Color(0xFFFFB52E), Color(0xFFFFC765) to Color(0xFFFF8A3D), Color(0xFFFFAC63) to Color(0xFFF2602E))
        val STAR = Icons.starPath
    }
}

private fun tone(tone: StarTone) = when (tone) {
    StarTone.GOLD -> Fixed.starGold
    StarTone.ORANGE -> Fixed.starOrange
    StarTone.WHITE -> Color.White
}
