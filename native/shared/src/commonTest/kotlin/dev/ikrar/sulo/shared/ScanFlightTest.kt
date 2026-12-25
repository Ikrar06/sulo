package dev.ikrar.sulo.shared

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ScanFlightTest {
    private val waited = 2_600.0

    /** No step from one frame of 60 to the next is larger than [most]. */
    private fun smoothUntil(to: Double, most: Double, at: (Double) -> Double) {
        val (from, step) = generateSequence(0.0) { it + 16 }.takeWhile { it < to }.map { it to abs(at(it + 16) - at(it)) }.maxBy { it.second }
        assertTrue(step < most, "$step at $from")
    }

    @Test
    fun suloNeverSkipsFromOnePlaceToAnother() {
        // Falling 620 in 360 ms is at most 56 in one frame.
        smoothUntil(20_000.0, 60.0) { ScanFlight.mascot(it, ScanFlight.WAITING).y }
        smoothUntil(8_000.0, 25.0) { ScanFlight.mascot(waited + it, it).y }
        smoothUntil(8_000.0, 0.16) { ScanFlight.mascot(waited + it, it).pose.stretch }
        val before = ScanFlight.mascot(waited, ScanFlight.WAITING)
        val after = ScanFlight.mascot(waited, 0.0)
        assertTrue(abs(before.y - after.y) < 0.01 && abs(before.eyes.lookX - after.eyes.lookX) < 0.01)
    }

    @Test
    fun itWaitsForAsLongAsItTakes() {
        for (ms in listOf(1_500.0, 9_000.0, 60_000.0)) {
            assertTrue(abs(ScanFlight.mascot(ms, ScanFlight.WAITING).y) < 14)
            assertEquals(0.0, ScanFlight.cardBelow(ms, ScanFlight.WAITING))
            val squares = listOf(true, false).flatMap { ScanFlight.bits(ms, ScanFlight.WAITING, it) }
            assertTrue(squares.count { it.shown > 0 } > 30)
            assertFalse(ScanFlight.told(ScanFlight.WAITING))
        }
    }

    @Test
    fun theCardChangesOnlyOutOfSight() {
        val swap = generateSequence(0.0) { it + 1 }.first(ScanFlight::told)
        assertEquals(1.0, ScanFlight.cardBelow(waited + swap, swap))
        assertEquals(1.0, ScanFlight.cardBelow(waited + swap - 1, swap - 1))
        assertEquals(0.0, ScanFlight.cardBelow(waited + ScanFlight.LAND_MS, ScanFlight.LAND_MS))
        assertFalse(CelebrationMotion.rises(ScanFlight.climb(ScanFlight.LAND_MS)), "the sky has arrived too")
    }

    @Test
    fun theSquaresAreAllDrawnInBeforeTheLaunch() {
        val last = ScanFlight.LAUNCH_MS - 1
        for (bit in listOf(true, false).flatMap { ScanFlight.bits(waited + last, last, it) }) assertTrue(abs(bit.x - Landing.HEART_X) < 1)
        assertTrue(ScanFlight.bits(waited + 400, 400.0, front = true).isEmpty())
    }

    @Test
    fun theStampEndsAtItsOwnSize() {
        assertEquals(0.0, ScanFlight.stampShown(ScanFlight.LAND_MS))
        assertTrue(abs(ScanFlight.stamp(ScanFlight.STAMP_MS) - 1) < 0.01)
        assertTrue(abs(ScanFlight.stamp(ScanFlight.REST_MS) - 1) < 0.001)
        assertEquals(1.0, ScanFlight.home(ScanFlight.REST_MS))
    }
}
