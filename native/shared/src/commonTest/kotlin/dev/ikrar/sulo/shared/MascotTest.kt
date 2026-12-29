package dev.ikrar.sulo.shared

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MascotTest {
    private val bent = MascotPose(stretch = -0.2, lean = 0.05, tip = 0.04, droop = 0.06, puff = 0.08, wave = 0.02, phase = 0.3, rise = 0.02, flick = 0.03, ear = 0.4)

    private fun assertPoints(points: FloatArray, at: List<Int>, vararg expected: Double) =
        at.flatMap { listOf(points[it], points[it + 1]) }.forEachIndexed { i, value -> assertEquals(expected[i].toFloat(), value, 0.01f, "number $i") }

    /** Worked out by the extension's own engine (components/mascot/) for the same pose. */
    @Test
    fun itBendsExactlyLikeTheOneInTheExtension() {
        val drawn = Mascot.draw(bent, MascotEyes())
        assertPoints(drawn.outline, listOf(0), 162.7644, -570.68)
        assertPoints(drawn.mesh, listOf((10 * (Mascot.COLUMNS + 1) + 3) * 2), -342.7082, -418.615)
    }

    @Test
    fun itsEyesAreThoseOfTheExtension() {
        val some = listOf(0, 34, 130)
        fun eye(side: Int, eyes: MascotEyes) = Mascot.draw(bent, eyes).eyes[side].points
        assertPoints(eye(0, MascotEyes(lid = 0.8, lookX = 0.5, lookY = 0.4, cut = 0.2, slant = 9.0, brow = 5.0)), some, -138.9713, -152.9517, -119.8354, -193.4626, -32.4608, -137.6301)
        assertPoints(eye(1, MascotEyes(EyeForm.STAR, spin = 30.0, scale = 0.9)), some, 65.0672, -200.4611, 125.8485, -214.5343, 171.1233, -123.6342)
        assertPoints(eye(1, MascotEyes(EyeForm.HAPPY, lookY = -0.5)), some, 51.7526, -138.0931, 70.2061, -207.2117, 183.3337, -141.7317)
        assertPoints(eye(0, MascotEyes(EyeForm.SLEEP)), some, -179.3016, -179.1959, -144.1605, -163.449, -46.6332, -154.703)
        assertPoints(eye(0, MascotEyes(EyeForm.OPEN, EyeForm.HAPPY, 0.5)), some, -174.2457, -154.8689, -148.0924, -218.895, -56.6317, -133.2258)
    }

    @Test
    fun itsEmbersFlyLikeThoseOfTheExtension() {
        fun ember(i: Int, seconds: Double) = Embers.at(seconds, count = i + 1).last()
        val first = ember(0, 0.3)
        listOf(-97.7345, 48.1941, 4.4777, 15.6049, 164.0171).zip(listOf(first.x, first.y, first.r, first.tail, first.turn)).forEach { (a, b) -> assertEquals(a, b, 0.01) }
        val eighth = ember(7, 0.5)
        listOf(-120.7107, -117.0379, 3.5479, 10.6908, -123.7062).zip(listOf(eighth.x, eighth.y, eighth.r, eighth.tail, eighth.turn)).forEach { (a, b) -> assertEquals(a, b, 0.01) }
        assertTrue(Embers.at(0.0).isEmpty() && Embers.at(1.7).isEmpty())
        // Wide enough to be seen well outside the body.
        assertTrue(Embers.at(0.6).any { abs(it.x) > 160 })
    }

    @Test
    fun theOutlineIsClosedCurves() {
        val outline = Mascot.draw(bent, MascotEyes()).outline
        assertEquals(2, outline.size % 6)
        assertEquals(outline[0], outline[outline.size - 2], 0.05f)
        assertEquals(outline[1], outline[outline.size - 1], 0.05f)
    }

    @Test
    fun itStandsOnItsFootHoweverItIsSquashed() {
        listOf(-0.28, 0.0, 0.3).forEach { stretch ->
            assertEquals(0f, Mascot.draw(MascotPose(stretch = stretch), MascotEyes()).outline.filterIndexed { i, _ -> i % 2 == 1 }.max(), 4f)
        }
    }

    @Test
    fun anEyeTurnsIntoAnotherWithoutASwap() {
        fun eye(change: Double) = Mascot.draw(MascotPose(), MascotEyes(EyeForm.OPEN, EyeForm.HAPPY, change)).eyes[0].points
        assertContentEquals(eye(1.0), Mascot.draw(MascotPose(), MascotEyes(EyeForm.HAPPY)).eyes[0].points)
        (0..20).zipWithNext { a, b -> eye(a / 20.0).zip(eye(b / 20.0)).forEach { (from, to) -> assertTrue(abs(to - from) < 5f) } }
    }

    @Test
    fun everyExpressionHasBothEyesInsideTheFlame() {
        MascotMood.entries.forEach { mood ->
            val drawn = still(mood).let { Mascot.draw(it.pose, it.eyes) }
            val x = drawn.outline.filterIndexed { i, _ -> i % 2 == 0 }
            val seen = drawn.eyes.map { it.points } + drawn.grooves.map { it.points }
            assertEquals(2, seen.size, "$mood")
            seen.forEach { eye -> assertTrue(eye.filterIndexed { i, _ -> i % 2 == 0 }.let { it.min() > x.min() + 40 && it.max() < x.max() - 40 }, "$mood") }
        }
    }
}
