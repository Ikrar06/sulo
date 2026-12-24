package dev.ikrar.sulo.shared

import kotlin.test.Test
import kotlin.test.assertEquals

class CelebrationCueTest {
    private fun heard(step: Double, hides: Boolean = true): List<CelebrationCue> =
        generateSequence(0.0) { it + step }.takeWhile { it < CelebrationMotion.ALIVE_MS }
            .flatMap { CelebrationCue.passed(it, it + step, hides) }.toList()

    @Test
    fun everyCueIsHeardOnceHoweverSlowThePhone() {
        for (step in listOf(8.3, 16.7, 50.0)) assertEquals(CelebrationCue.entries.toList(), heard(step))
    }

    @Test
    fun withoutATicketToHideBehindItDoesNotPeep() {
        assertEquals(CelebrationCue.entries - CelebrationCue.PEEP, heard(16.7, hides = false))
    }

    @Test
    fun theySoundWithWhatIsSeen() {
        assertEquals(listOf(430.0, 1115.0, 1650.0, 2300.0, 2712.0, 3180.0), CelebrationCue.entries.map { it.ms })
    }

    @Test
    fun afterASkipOnlyTheHopOfJoyIsStillToCome() {
        assertEquals(listOf(CelebrationCue.CHEER), CelebrationCue.passed(CelebrationMotion.LAND_MS, CelebrationMotion.REST_MS, hides = true))
    }
}
