package dev.ikrar.sulo.shared

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** How the flame stands: a handful of numbers, all fractions of its height, that move every point of the body at once. */
public data class MascotPose(
    /** Taller or shorter from the foot; it narrows as it grows, so it keeps its volume. */
    val stretch: Double = 0.0,
    /** A bend to the right, small at the face and largest at the tip. */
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
    /** A breath in: the flame above the chin rises, the face stays. */
    val rise: Double = 0.0,
)

public enum class EyeForm { OPEN, WIDE, HAPPY, STAR }

/** What the eyes do. Any form turns into any other by [change], 0 to 1; [lid] is 1 open and 0 shut. */
public data class MascotEyes(
    val from: EyeForm = EyeForm.OPEN,
    val to: EyeForm = from,
    val change: Double = 0.0,
    val lid: Double = 1.0,
    /** Where they look, -1 to 1 of how far they can travel; y goes down. */
    val lookX: Double = 0.0,
    val lookY: Double = 0.0,
    /** Degrees; the two eyes turn against each other. */
    val spin: Double = 0.0,
    val scale: Double = 1.0,
)

public data class Spot(val x: Double, val y: Double)

/**
 * The mascot at one moment, ready to be drawn: closed outlines as x, y pairs (a start, then two control points and an
 * end for every curve), in drawn pixels around the middle of its foot, y going down.
 */
public class MascotDrawing(
    public val back: FloatArray,
    public val front: FloatArray,
    public val face: FloatArray,
    public val leftEye: FloatArray,
    public val rightEye: FloatArray,
    /** How wide a round-jointed line of the eyes' own colour goes around them: the star's points are not sharp. */
    public val eyeRound: Float,
)

/** The bend of the web mascot (packages/ui/src/mascot/warp.ts), number for number. */
public object Mascot {
    /** Its foot, inside the frame of 212 by 216 in which it is drawn on the pages. */
    public const val FOOT_X: Double = 102.6
    public const val FOOT_Y: Double = 205.9

    /** From the foot to the tip at rest, in drawn pixels. */
    public const val TALL: Double = 184.3

    private const val SCALE = 0.36
    private const val HEIGHT = 512.0
    private const val BASE_X = 245.0
    private const val BASE_Y = 512.0
    private const val EYES_X = 244.65
    private const val EYES_Y = 406.07
    private const val EYE_APART = 58.01
    private const val LOOK_X = 50.7
    private const val LOOK_Y = 22.2
    private val TIP = Spot(334.2, 0.0)

    public fun draw(pose: MascotPose, eyes: MascotEyes): MascotDrawing = MascotDrawing(
        bend(MascotShapes.back, pose),
        bend(MascotShapes.front, pose),
        bend(MascotShapes.face, pose),
        eye(pose, eyes, -1),
        eye(pose, eyes, 1),
        (STAR_ROUND * star(eyes) * eyes.scale).toFloat(),
    )

    /** Where the tip of the flame is, from the foot. */
    public fun tip(pose: MascotPose): Spot = bend(TIP.x, TIP.y, pose).let { Spot(drawnX(it.x), drawnY(it.y)) }

    private fun bend(shape: DoubleArray, pose: MascotPose): FloatArray {
        val out = FloatArray(shape.size)
        for (i in shape.indices step 2) {
            val at = bend(shape[i], shape[i + 1], pose)
            out[i] = drawnX(at.x).toFloat()
            out[i + 1] = drawnY(at.y).toFloat()
        }
        return out
    }

    private fun bend(x: Double, y: Double, pose: MascotPose): Spot {
        val h = max(0.0, (BASE_Y - y) / HEIGHT)
        val tall = 1 + pose.stretch
        val top = smooth(0.45, 1.0, h)
        val top2 = top * top
        val above = smooth(0.12, 0.9, h)
        val ripple = pose.wave * h * sin(2 * PI * (1.15 * h - pose.phase))
        val wide = widthFor(tall) * (1 + pose.puff * smooth(0.3, 1.0, h) - 0.3 * pose.rise * above)
        return Spot(
            BASE_X + (x - BASE_X) * wide + HEIGHT * (pose.lean * h.pow(1.6) + pose.tip * top2 + ripple + pose.droop * 0.45 * top2),
            BASE_Y - (BASE_Y - y) * tall + HEIGHT * (pose.droop * top2 - pose.rise * above * h),
        )
    }

    /** The eyes ride with the face, and are squashed half as much as the body, so they stay readable. */
    private fun eye(pose: MascotPose, eyes: MascotEyes, side: Int): FloatArray {
        val face = bend(EYES_X, EYES_Y, pose)
        val tall = 1 + pose.stretch
        val wide = 1 + (widthFor(tall) - 1) * 0.5
        val high = 1 + pose.stretch * 0.5
        val from = form(eyes.from)
        val to = form(eyes.to)
        val lift = (lift(eyes.from) + (lift(eyes.to) - lift(eyes.from)) * eyes.change)
        val turn = eyes.spin * side * PI / 180
        val cos = cos(turn)
        val sin = sin(turn)
        val out = FloatArray(from.size)
        for (i in from.indices step 2) {
            val x = (from[i] + (to[i] - from[i]) * eyes.change) * eyes.scale
            val y = (from[i + 1] + (to[i + 1] - from[i + 1]) * eyes.change) * eyes.scale
            val dx = side * EYE_APART + x * cos - y * sin + eyes.lookX * LOOK_X
            val dy = lift + (x * sin + y * cos) * eyes.lid + eyes.lookY * LOOK_Y
            out[i] = drawnX(face.x + dx * wide).toFloat()
            out[i + 1] = drawnY(face.y + dy * high).toFloat()
        }
        return out
    }

    private fun form(form: EyeForm) = when (form) {
        EyeForm.OPEN -> MascotShapes.open
        EyeForm.WIDE -> MascotShapes.wide
        EyeForm.HAPPY -> MascotShapes.happy
        EyeForm.STAR -> MascotShapes.star
    }

    /** The star eyes sit higher in the face than the others. */
    private fun lift(form: EyeForm) = if (form == EyeForm.STAR) -30.0 else 0.0

    private const val STAR_ROUND = 3.0

    private fun star(eyes: MascotEyes): Double =
        (if (eyes.from == EyeForm.STAR) 1 - eyes.change else 0.0) + (if (eyes.to == EyeForm.STAR) eyes.change else 0.0)

    private fun drawnX(x: Double) = (x - BASE_X) * SCALE

    private fun drawnY(y: Double) = (y - BASE_Y) * SCALE

    /** A little short of exact, so a tall pose is not a needle. */
    private fun widthFor(tall: Double) = tall.pow(-0.85)
}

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
