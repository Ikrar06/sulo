package dev.ikrar.sulo.shared

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MascotTest {
    private val bent = MascotPose(stretch = -0.2, lean = 0.05, tip = 0.04, droop = 0.06, puff = 0.08, wave = 0.02, phase = 0.3, rise = 0.02)

    /** Worked out by packages/ui/src/mascot/warp.ts for the same pose. */
    @Test
    fun itBendsExactlyLikeTheWebMascot() {
        val drawn = Mascot.draw(bent, MascotEyes())
        val tip = Mascot.tip(bent)
        assertEquals(60.2744, tip.x, 1e-3)
        assertEquals(-140.0832, tip.y, 1e-3)
        assertEquals(115.5295f, drawn.back[0], 1e-2f)
        assertEquals(-85.3969f, drawn.back[1], 1e-2f)
        assertEquals(3.8049f, drawn.face[0], 1e-2f)
        assertEquals(-64.5033f, drawn.face[1], 1e-2f)
    }

    @Test
    fun everyOutlineIsClosedCurves() {
        val drawn = Mascot.draw(bent, MascotEyes(EyeForm.STAR, spin = 20.0))
        listOf(drawn.back, drawn.front, drawn.face, drawn.leftEye, drawn.rightEye).forEach {
            // A start and three points for each curve.
            assertEquals(2, it.size % 6)
            assertEquals(it[0], it[it.size - 2], 0.05f)
            assertEquals(it[1], it[it.size - 1], 0.05f)
        }
    }

    @Test
    fun itStandsOnItsFootHoweverItIsSquashed() {
        listOf(-0.28, 0.0, 0.3).forEach { stretch ->
            val face = Mascot.draw(MascotPose(stretch = stretch), MascotEyes()).face
            assertEquals(0f, face.filterIndexed { i, _ -> i % 2 == 1 }.max(), 0.01f)
        }
    }

    @Test
    fun anEyeTurnsIntoAnotherWithoutASwap() {
        fun eye(change: Double) = Mascot.draw(MascotPose(), MascotEyes(EyeForm.OPEN, EyeForm.HAPPY, change)).leftEye
        assertContentEquals(eye(1.0), Mascot.draw(MascotPose(), MascotEyes(EyeForm.HAPPY)).leftEye)
        (0..20).zipWithNext { a, b ->
            eye(a / 20.0).zip(eye(b / 20.0)).forEach { (from, to) -> assertTrue(abs(to - from) < 1f) }
        }
    }

    @Test
    fun bothEyesStayInsideTheFace() {
        for (x in listOf(-1.0, 1.0)) for (y in listOf(-1.15, 1.0)) for (form in EyeForm.entries) {
            val drawn = Mascot.draw(MascotPose(), MascotEyes(form, lookX = x * 0.75, lookY = y))
            val left = drawn.face.filterIndexed { i, _ -> i % 2 == 0 }.min()
            val right = drawn.face.filterIndexed { i, _ -> i % 2 == 0 }.max()
            assertTrue(drawn.leftEye.filterIndexed { i, _ -> i % 2 == 0 }.min() > left + 2)
            assertTrue(drawn.rightEye.filterIndexed { i, _ -> i % 2 == 0 }.max() < right - 2)
        }
    }
}
