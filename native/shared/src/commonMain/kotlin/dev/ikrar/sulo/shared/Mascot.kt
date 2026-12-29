package dev.ikrar.sulo.shared

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** How the flame stands: a handful of numbers, all fractions of its height, that move every point of the body at once. */
public data class MascotPose(
    /** Taller or shorter from the foot; it narrows as it grows, so it keeps its volume. */
    val stretch: Double = 0.0,
    /** A bend to the right, small at the eyes and largest at the tip. */
    val lean: Double = 0.0,
    /** The tip's own throw to the side: what lags behind and swings past. */
    val tip: Double = 0.0,
    /** The tip bowing down, or reaching up when negative. */
    val droop: Double = 0.0,
    /** A fuller or thinner upper flame. */
    val puff: Double = 0.0,
    /** A ripple running up the flame, and where it is, in turns. */
    val wave: Double = 0.0,
    val phase: Double = 0.0,
    /** A breath in: the flame above the eyes rises, the eyes stay. */
    val rise: Double = 0.0,
    /** The two side crests: flickering, and up (startled) or down (sad) like ears. */
    val flick: Double = wave,
    val ear: Double = 0.0,
    /** Its colours, 0 to 1 of each: glad, alarmed, burning low, sad. */
    val bright: Double = 0.0,
    val alarm: Double = 0.0,
    val dim: Double = 0.0,
    val blue: Double = 0.0,
)

/** [WIDE] is the open eye, startled. [DIZZY] is a groove that winds. */
public enum class EyeForm { OPEN, WIDE, HAPPY, STAR, SLEEP, DIZZY }

/** What the eyes do. Any form turns into any other by [change], 0 to 1; [lid] is 1 open and 0 shut. */
public data class MascotEyes(
    val from: EyeForm = EyeForm.OPEN,
    val to: EyeForm = from,
    val change: Double = 0.0,
    val lid: Double = 1.0,
    /** Where they look, -1 to 1 of how far they can travel; y goes down. */
    val lookX: Double = 0.0,
    val lookY: Double = 0.0,
    /** Degrees the stars and grooves have turned; the two eyes turn against each other. */
    val spin: Double = 0.0,
    val scale: Double = 1.0,
    /** The right one alone smiles. */
    val wink: Double = 0.0,
    /** A straight lid over the open eye, how it slants, and how the two lean apart, in degrees. */
    val cut: Double = 0.0,
    val slant: Double = 0.0,
    val brow: Double = 0.0,
)

public data class Spot(val x: Double, val y: Double)

/** One eye: a hole in the flame. [points] are x, y pairs of a closed line, to be rounded through the middles between them. */
public class MascotEye(
    public val points: FloatArray,
    public val left: Float,
    public val top: Float,
    public val right: Float,
    public val bottom: Float,
    /** 0 for a line, 1 for a full eye: how much of the ledge under it shows. */
    public val thick: Float,
    /** How much each form of it is there; its floor glows differently in each. */
    public val open: Float,
    public val star: Float,
    public val happy: Float,
    public val sleep: Float,
)

/** Instead of an eye: a line, as x, y pairs, [width] wide, between [top] and [bottom] of the colours it fades through. */
public class MascotGroove(public val points: FloatArray, public val width: Float, public val top: Float, public val bottom: Float)

/**
 * The mascot at one moment, ready to be drawn. Everything is in units of its frame around the middle of its foot, y going
 * down; [Mascot.DRAWN] of them make a drawn pixel.
 */
public class MascotDrawing(
    /** A start, then two control points and an end for every curve. The colours are laid within it. */
    public val outline: FloatArray,
    /** Where the corners of the colour picture's cells go, row by row: [Mascot.COLUMNS] by [Mascot.ROWS] cells. */
    public val mesh: FloatArray,
    public val eyes: List<MascotEye>,
    public val grooves: List<MascotGroove>,
)

/** The bend of the extension's mascot (components/mascot/pose.ts), number for number. */
public object Mascot {
    /** Its foot, inside the frame of 212 by 216 in which it is drawn on the pages. */
    public const val FOOT_X: Double = 106.0
    public const val FOOT_Y: Double = 205.9

    /** From the foot to the tip at rest, in drawn pixels. */
    public const val TALL: Double = 184.32

    /** How many drawn pixels one unit of its own frame is. */
    public const val DRAWN: Double = TALL / 755

    public const val COLUMNS: Int = 16
    public const val ROWS: Int = 30

    /** The square of its frame the colour pictures cover. */
    private const val SKIN_X = 40.0
    private const val SKIN_Y = 20.0
    private const val SKIN = 920.0

    private const val BASE_X = 500.0
    private const val BASE_Y = 845.0

    /** From the foot to where the crests begin to lean the most. */
    private const val HEIGHT = 725.0
    private const val EYE_APART = 96.0
    private const val EYE_Y = 640.0
    private const val EYE_TILT = -4.0
    private const val LOOK_X = 51.0
    private const val LOOK_Y = 22.0

    public fun draw(pose: MascotPose, eyes: MascotEyes): MascotDrawing {
        val dizzy = amount(eyes, EyeForm.DIZZY)
        val grooved = dizzy > 0.5
        return MascotDrawing(
            outline = FloatArray(MascotShapes.flame.size).also { out ->
                for (i in out.indices step 2) put(out, i, bend(MascotShapes.flame[i], MascotShapes.flame[i + 1], pose))
            },
            mesh = FloatArray((COLUMNS + 1) * (ROWS + 1) * 2).also { out ->
                for (row in 0..ROWS) for (column in 0..COLUMNS) {
                    put(out, (row * (COLUMNS + 1) + column) * 2, bend(SKIN_X + SKIN * column / COLUMNS, SKIN_Y + SKIN * row / ROWS, pose))
                }
            },
            eyes = if (grooved) emptyList() else listOf(eye(pose, eyes, -1), eye(pose, eyes, 1)),
            grooves = if (grooved) listOf(groove(pose, eyes, -1, smooth(0.5, 1.0, dizzy)), groove(pose, eyes, 1, smooth(0.5, 1.0, dizzy))) else emptyList(),
        )
    }

    /** Where the tip of the flame is, from the foot, in drawn pixels. */
    public fun tip(pose: MascotPose): Spot = bend(560.4, 92.0, pose).let { Spot((it.x - BASE_X) * DRAWN, (it.y - BASE_Y) * DRAWN) }

    private fun put(out: FloatArray, at: Int, spot: Spot) {
        out[at] = (spot.x - BASE_X).toFloat()
        out[at + 1] = (spot.y - BASE_Y).toFloat()
    }

    /** Where a pose moves a point of the frame. */
    private fun bend(x: Double, y: Double, p: MascotPose): Spot {
        val h = max(0.0, (BASE_Y - y) / HEIGHT)
        val tall = 1 + p.stretch
        val top = smooth(0.45, 1.0, h).pow(2)
        val above = smooth(0.12, 0.9, h)
        val ripple = p.wave * h * sin(2 * PI * (1.15 * h - p.phase))
        // A little short of exact, so a tall pose is not a needle.
        val wide = tall.pow(-0.85) * (1 + p.puff * smooth(0.3, 1.0, h) - 0.3 * p.rise * above)
        // The two side crests flicker on their own, a little behind the tall one.
        val high = smooth(0.4, 0.74, h)
        val right = smooth(600.0, 750.0, x) * high
        val left = smooth(250.0, 400.0, x).let { 1 - it } * high
        val flick = right * p.flick * sin(2 * PI * (p.phase * 1.3 - 0.35)) + left * p.flick * sin(2 * PI * (p.phase * 1.1 - 0.6))
        return Spot(
            BASE_X + (x - BASE_X) * wide + HEIGHT * (p.lean * h.pow(1.6) + p.tip * top + ripple + p.droop * 0.45 * top + flick - p.ear * 0.04 * (right - left)),
            BASE_Y - (BASE_Y - y) * tall + HEIGHT * (p.droop * top - p.rise * above * h + softAbs(flick) * 0.4 + (p.droop * 0.16 - p.ear * 0.062) * (right + left)),
        )
    }

    /** Like abs, but round at 0: there the crests would stop dead and turn. */
    private fun softAbs(v: Double) = hypot(v, 0.01) - 0.01

    private fun amount(eyes: MascotEyes, form: EyeForm) = (if (eyes.from == form) 1 - eyes.change else 0.0) + (if (eyes.to == form) eyes.change else 0.0)

    private fun lookY(eyes: MascotEyes) = eyes.lookY * LOOK_Y * if (amount(eyes, EyeForm.HAPPY) > 0.5) 0.6 else 1.0

    private fun eye(pose: MascotPose, eyes: MascotEyes, side: Int): MascotEye {
        val happy = min(1.0, amount(eyes, EyeForm.HAPPY) + if (side > 0) eyes.wink else 0.0)
        val star = amount(eyes, EyeForm.STAR)
        val sleep = amount(eyes, EyeForm.SLEEP)
        val open = max(0.0, 1 - happy - star - sleep)
        val round = 0.8 * amount(eyes, EyeForm.WIDE)
        val dizzy = amount(eyes, EyeForm.DIZZY)
        val size = eyes.scale * (1 - 0.83 * smooth(0.0, 0.5, dizzy))
        val at = bend(BASE_X + side * EYE_APART, EYE_Y, pose)
        val tilt = side * EYE_TILT
        val angle = ((tilt + eyes.brow * side) * (1 - happy - star) + tilt * happy + eyes.spin * side * star) * PI / 180
        val cos = cos(angle)
        val sin = sin(angle)
        val wide = MascotShapes.RX * size * (1 + 0.3 * round)
        val high = MascotShapes.RY * size * (1 + 0.04 * round)
        val slope = tan(eyes.slant * PI / 180)
        val cut = open * min(1.0, eyes.cut * 8)
        val middleX = at.x + eyes.lookX * LOOK_X + side * 6 * (star + round + dizzy) - BASE_X
        val middleY = at.y + lookY(eyes) - BASE_Y
        val out = FloatArray(MascotShapes.POINTS * 2)
        for (i in 0 until MascotShapes.POINTS) {
            fun mixed(axis: (Spot) -> Double) =
                open * axis(MascotShapes.open[i]) + happy * axis(MascotShapes.happy[i]) + star * axis(MascotShapes.star[i]) + sleep * axis(MascotShapes.sleep[i])
            val x = mixed(Spot::x) * wide
            var y = mixed(Spot::y) * high
            // The lid: a slanted line that cuts the top of the open eye, with a soft corner.
            if (cut > 0) {
                val lid = high * (2 * eyes.cut - 1) - side * x * slope - 0.13 * wide * (1 - 2 * (x / wide).pow(2))
                y += ((y + lid + sqrt((y - lid).pow(2) + 520)) / 2 - y) * cut
            }
            out[2 * i] = (middleX + x * cos - y * sin).toFloat()
            out[2 * i + 1] = (middleY + (x * sin + y * cos) * eyes.lid).toFloat()
        }
        return measured(out, open, star, happy, sleep)
    }

    private fun measured(points: FloatArray, open: Double, star: Double, happy: Double, sleep: Double): MascotEye {
        var left = Float.MAX_VALUE
        var top = Float.MAX_VALUE
        var right = -Float.MAX_VALUE
        var bottom = -Float.MAX_VALUE
        var area = 0f
        for (i in points.indices step 2) {
            val j = (i + 2) % points.size
            left = min(left, points[i])
            right = max(right, points[i])
            top = min(top, points[i + 1])
            bottom = max(bottom, points[i + 1])
            area += (points[i] * points[j + 1] - points[j] * points[i + 1]) / 2
        }
        val thick = min(1f, abs(area) / max(1f, right - left) / 100)
        return MascotEye(points, left, top, right, bottom, thick, open.toFloat(), star.toFloat(), happy.toFloat(), sleep.toFloat())
    }

    private const val GROOVE_POINTS = 80

    /** Dizzy: a groove that winds outwards as it [grow]s. */
    private fun groove(pose: MascotPose, eyes: MascotEyes, side: Int, grow: Double): MascotGroove {
        val at = bend(BASE_X + side * EYE_APART, EYE_Y, pose)
        val x = at.x + side * 6 + eyes.lookX * LOOK_X - BASE_X
        val y = at.y + lookY(eyes) - BASE_Y
        val r = 68 * eyes.scale
        val out = FloatArray((GROOVE_POINTS + 1) * 2)
        for (i in 0..GROOVE_POINTS) {
            val s = i / GROOVE_POINTS.toDouble() * grow
            val a = side * (s * 2 * PI * 1.55 + eyes.spin * PI / 180) + if (side < 0) PI else 0.0
            val far = r * (0.02 + 0.98 * s.pow(0.92))
            out[2 * i] = (x + far * cos(a)).toFloat()
            out[2 * i + 1] = (y + far * 1.12 * sin(a)).toFloat()
        }
        return MascotGroove(out, (22 * eyes.scale).toFloat(), (y - r).toFloat(), (y + r * 1.2).toFloat())
    }
}

/** 0 before [from], 1 after [to], and soft between. */
public fun smoothly(from: Float, to: Float, at: Float): Float = smooth(from.toDouble(), to.toDouble(), at.toDouble()).toFloat()

internal fun smooth(from: Double, to: Double, at: Double): Double {
    val t = ((at - from) / (to - from)).coerceIn(0.0, 1.0)
    return t * t * (3 - 2 * t)
}

/** A spring from [from] to [to] that starts at rest: where it is after [t] seconds. Less [damping] swings past further. */
internal fun spring(t: Double, from: Double, to: Double, hz: Double, damping: Double): Double {
    if (t <= 0) return from
    val w = 2 * PI * hz
    val wd = w * sqrt(1 - damping * damping)
    return to + (from - to) * exp(-damping * w * t) * (cos(wd * t) + damping * w / wd * sin(wd * t))
}
