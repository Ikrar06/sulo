package dev.ikrar.sulo.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ScanZoomTest {
    private fun labels(most: Float, zoom: Float = 1f) = ScanZoom.choices(most, zoom).map { it.label }

    @Test
    fun theRowHoldsOnlyWhatTheCameraReaches() {
        assertEquals(listOf("1×", "2×", "3×", "5×", "10×"), labels(30f))
        assertEquals(listOf("1×", "2×", "3×", "5×"), labels(8f))
        assertEquals(listOf("1×", "2×"), labels(2f))
        assertTrue(labels(1f).isEmpty())
        assertTrue(labels(1.8f).isEmpty())
    }

    @Test
    fun aPinchShowsOnTheStepBelowIt() {
        val row = ScanZoom.choices(8f, 2.4f)
        assertEquals(listOf("1×", "2,4×", "3×", "5×"), row.map { it.label })
        assertEquals(2f, row.single { it.lit }.ratio)
        assertEquals("8×", ScanZoom.choices(8f, 8f).single { it.lit }.label)
    }
}
