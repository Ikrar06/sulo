package dev.ikrar.sulo.shared

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The flame with three crests and the forms of its eyes, as in the extension (components/mascot/flame.ts and eyes.ts).
 * The frame is 1000 by 1000: its foot at (500, 845), the crest at 90.
 */
internal object MascotShapes {
    /** One closed outline: where it starts, then two control points and an end for every curve, as x, y pairs. */
    val flame: DoubleArray = doubleArrayOf(
        566.0, 96.0,
        567.9, 98.3, 568.9, 101.2, 569.6, 104.1, 573.7, 122.9, 568.4, 142.4, 567.4, 161.6,
        566.0, 189.8, 568.4, 218.2, 575.4, 245.5, 581.9, 271.0, 591.7, 295.9, 605.7, 318.3,
        612.2, 328.7, 619.4, 339.0, 629.5, 345.8, 633.1, 348.3, 637.1, 350.2, 641.4, 350.6,
        644.5, 350.9, 647.7, 350.4, 650.5, 349.3, 656.4, 346.9, 661.2, 342.3, 665.4, 337.5,
        682.5, 318.4, 695.8, 296.0, 715.1, 279.2, 725.3, 270.3, 736.8, 262.5, 749.7, 258.3,
        755.3, 256.5, 761.2, 255.3, 767.0, 256.1, 769.9, 256.5, 772.7, 257.5, 775.1, 259.2,
        777.4, 260.9, 779.2, 263.3, 780.4, 265.9, 783.9, 273.5, 783.8, 282.3, 783.7, 290.7,
        783.4, 325.6, 781.2, 360.7, 786.6, 395.2, 793.5, 440.0, 808.1, 483.2, 815.8, 527.8,
        820.9, 557.4, 823.1, 587.7, 819.6, 617.6, 816.7, 642.1, 810.0, 666.3, 799.2, 688.6,
        788.3, 710.9, 773.5, 731.1, 756.0, 748.7, 736.0, 768.7, 712.6, 785.2, 687.5, 798.4,
        658.1, 813.8, 626.4, 824.7, 594.0, 831.8, 559.1, 839.5, 523.4, 842.7, 487.7, 841.7,
        452.1, 840.8, 416.5, 835.6, 382.2, 825.9, 351.6, 817.2, 321.9, 804.9, 294.7, 788.3,
        271.2, 773.9, 249.5, 756.3, 231.6, 735.3, 215.9, 717.0, 203.2, 696.2, 194.3, 673.8,
        185.0, 650.1, 180.1, 624.8, 179.0, 599.3, 177.5, 566.2, 182.4, 533.1, 189.6, 500.8,
        199.1, 458.0, 212.3, 415.8, 216.2, 372.2, 219.0, 341.6, 214.3, 310.6, 216.6, 280.0,
        217.0, 274.4, 217.8, 268.6, 220.8, 263.8, 222.2, 261.5, 224.1, 259.6, 226.4, 258.3,
        229.1, 256.7, 232.4, 256.0, 235.5, 255.9, 242.9, 255.5, 250.1, 257.8, 256.8, 260.7,
        271.2, 267.1, 283.7, 277.2, 294.7, 288.5, 310.5, 304.9, 321.3, 325.6, 337.6, 341.6,
        340.3, 344.2, 343.3, 346.7, 346.9, 347.7, 348.5, 348.2, 350.2, 348.3, 351.8, 347.9,
        354.0, 347.4, 356.0, 346.2, 357.6, 344.7, 363.1, 339.7, 366.2, 332.6, 369.1, 325.8,
        383.0, 293.0, 390.7, 257.8, 406.1, 225.6, 419.0, 198.6, 435.9, 173.4, 456.1, 151.3,
        473.2, 132.7, 492.5, 116.0, 514.5, 103.7, 525.2, 97.6, 536.6, 92.1, 548.9, 90.9,
        552.8, 90.5, 556.8, 90.5, 560.4, 92.0, 562.6, 92.8, 564.5, 94.2, 566.0, 96.0,
    )

    /** An eye's radii in the frame. The forms below are given in these. */
    const val RX: Double = 54.0
    const val RY: Double = 82.0

    /** Every form has this many points: left, over the top, right, under. So any form turns into any other. */
    const val POINTS: Int = 120
    private const val STEPS = 200

    val open: List<Spot> = List(POINTS) { Spot(-cos(it * PI / 60), -sin(it * PI / 60)) }
    val happy: List<Spot> = grown(
        curve(
            -1.2, 0.34, -1.12, -0.36, -0.6, -0.68, 0.0, -0.68, 0.6, -0.68, 1.12, -0.36, 1.2, 0.34,
            0.92, 0.3, 0.62, -0.12, 0.0, -0.12, -0.62, -0.12, -0.92, 0.3, -1.2, 0.34,
        ),
        7.0,
    )
    val sleep: List<Spot> = grown(
        curve(
            -1.16, -0.12, -0.78, 0.13, -0.45, 0.21, 0.0, 0.21, 0.45, 0.21, 0.78, 0.13, 1.16, -0.12,
            0.98, 0.28, 0.55, 0.47, 0.0, 0.47, -0.55, 0.47, -0.98, 0.28, -1.16, -0.12,
        ),
        7.0,
    )
    val star: List<Spot> = fourPoints(68.0, 82.0, 0.27, 12.0)

    /** Walks along a drawn outline, given in eye radii. */
    private fun curve(vararg q: Double): List<Spot> = buildList {
        var x = q[0]
        var y = q[1]
        for (i in 2 until q.size step 6) {
            for (j in 0 until STEPS) {
                val t = j / STEPS.toDouble()
                val u = 1 - t
                fun at(from: Double, a: Double, b: Double, to: Double) = u * u * u * from + 3 * u * u * t * a + 3 * u * t * t * b + t * t * t * to
                add(Spot(RX * at(x, q[i], q[i + 2], q[i + 4]), RY * at(y, q[i + 1], q[i + 3], q[i + 5])))
            }
            x = q[i + 4]
            y = q[i + 5]
        }
    }

    /** Four points with hollow sides. [hollow]: 1 straight, 0 all the way to the middle. */
    private fun fourPoints(rx: Double, ry: Double, hollow: Double, tip: Double): List<Spot> {
        val p = listOf(Spot(-rx, 0.0), Spot(0.0, -ry), Spot(rx, 0.0), Spot(0.0, ry))
        val line = p.indices.flatMap { s ->
            val a = p[s]
            val b = p[(s + 1) % 4]
            List(STEPS) { j ->
                val t = j / STEPS.toDouble()
                val u = 1 - t
                fun at(from: Double, to: Double) = u * u * from + 2 * u * t * (from + to) * hollow + t * t * to
                Spot(at(a.x, b.x), at(a.y, b.y))
            }
        }
        return grown(line, tip)
    }

    /** Widens a line by a radius, which rounds every tip, and deals the points out evenly between left, top, right and bottom. */
    private fun grown(line: List<Spot>, tip: Double): List<Spot> {
        val n = line.size
        val wide = buildList {
            line.forEachIndexed { i, (x, y) ->
                val next = line[(i + 1) % n]
                val last = line[(i + n - 1) % n]
                val from = atan2(y - last.y, x - last.x)
                var turn = atan2(next.y - y, next.x - x) - from
                while (turn > PI) turn -= 2 * PI
                while (turn < -PI) turn += 2 * PI
                val parts = max(1, ceil(abs(turn) / 0.05).toInt())
                for (j in 0..parts) {
                    val a = from + turn * j / parts - PI / 2
                    add(Spot(x + tip * cos(a), y + tip * sin(a)))
                }
            }
        }
        fun middle(sign: Int) = wide.indices.minBy { if (abs(wide[it].x) > 1.5) 1e6 else sign * wide[it].y }
        val corners = listOf(wide.indices.minBy { wide[it].x }, middle(1), wide.indices.minBy { -wide[it].x }, middle(-1))
        return corners.flatMapIndexed { s, from ->
            val to = corners[(s + 1) % 4].let { if (it <= from) it + wide.size else it }
            dealt(List(to - from + 1) { wide[(from + it) % wide.size] })
        }
    }

    private fun dealt(run: List<Spot>): List<Spot> {
        val length = run.zipWithNext { a, b -> hypot(b.x - a.x, b.y - a.y) }.runningFold(0.0, Double::plus)
        var j = 1
        return List(POINTS / 4) { i ->
            val at = length.last() * i / (POINTS / 4)
            while (length[j] < at) j++
            val f = (at - length[j - 1]) / (length[j] - length[j - 1]).let { if (it == 0.0) 1.0 else it }
            Spot((run[j - 1].x + (run[j].x - run[j - 1].x) * f) / RX, (run[j - 1].y + (run[j].y - run[j - 1].y) * f) / RY)
        }
    }
}
