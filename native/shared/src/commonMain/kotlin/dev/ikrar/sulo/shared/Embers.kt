package dev.ikrar.sulo.shared

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** One bit of fire, around the middle of Sulo's box, in drawn pixels. [colour]: 0 the lightest, 2 the deepest. */
public class Ember(
    public val x: Double,
    public val y: Double,
    public val r: Double,
    /** Behind it, along its way; none once it only floats. */
    public val tail: Double,
    /** Degrees. */
    public val turn: Double,
    public val colour: Int,
)

/**
 * What a cheer throws off, as in the extension (components/mascot/embers.ts): thrown wide, slowed by the air, carried up a
 * little, and burnt out by getting smaller.
 */
public object Embers {
    public const val COUNT: Int = 24

    /** The side of Sulo's box in drawn pixels: it stands 85 percent as tall. */
    internal const val SIDE = 888 * Mascot.DRAWN

    /** The body, which hides the start, a little under the middle of the box. */
    private const val FROM_Y = 0.08

    /** From the middle of its box to its foot. */
    public const val FOOT: Double = (845 + 1 - 444) * Mascot.DRAWN

    /** All that fly [seconds] after the burst began. [power]: how far they are thrown. */
    public fun at(seconds: Double, power: Double = 1.0, count: Int = COUNT): List<Ember> = (0 until count).mapNotNull { one(it, seconds, power) }

    /** The same scatter each time, without looking like a pattern. */
    private fun scatter(i: Int, step: Double) = (i * step + 0.37) % 1

    private fun place(i: Int, u: Double): Spot {
        val angle = (-202 + (i + 0.8 * scatter(i, 0.618)) * 224 / COUNT) * PI / 180
        val far = (0.62 + 0.6 * scatter(i, 0.7549)) * (1 - (1 - u).pow(3.4))
        val sway = 0.045 * u * sin(u * 5 + i * 2.4)
        return Spot(cos(angle) * far + sway, FROM_Y + sin(angle) * far * 0.94 - 0.17 * u * u)
    }

    private fun one(i: Int, seconds: Double, power: Double): Ember? {
        val u = (seconds - 0.1 * scatter(i, 0.4142)) / (0.95 + 0.6 * scatter(i, 0.5698))
        if (u <= 0 || u >= 1) return null
        val at = place(i, u)
        val next = place(i, min(1.0, u + 0.01))
        val dx = next.x - at.x
        val dy = next.y - at.y
        // Few large ones among many small.
        val r = (0.016 + 0.034 * scatter(i, 0.8191).pow(2)) * smooth(0.0, 0.1, u) * (1 - smooth(0.55, 1.0, u))
        val side = SIDE * power
        return Ember(at.x * side, at.y * side, r * SIDE, min(r * 5.5, hypot(dx, dy) * 5) * SIDE, atan2(dy, dx) * 180 / PI, i % 3)
    }
}
