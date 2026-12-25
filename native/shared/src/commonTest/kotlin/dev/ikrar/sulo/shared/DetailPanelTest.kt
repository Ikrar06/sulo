package dev.ikrar.sulo.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DetailPanelTest {
    private fun SkeletonBar.end() = x + width

    @Test
    fun `two buttons stand above the two columns`() {
        for (width in listOf(640.0, 704.0, 900.0)) {
            val bars = DetailSkeleton.bars(width)
            val buttons = bars.filter { it.height == 55.0 }
            assertEquals(2, buttons.size)
            assertEquals(buttons[0].width, buttons[1].width)
            assertEquals(DetailPanel.column(width - 64), buttons[0].width)
            assertEquals(width - 32, buttons[1].end(), 0.001)
        }
    }

    @Test
    fun `a thin panel puts them under one another at full width`() {
        val buttons = DetailSkeleton.bars(440.0).filter { it.height == 55.0 }
        assertEquals(listOf(376.0, 376.0), buttons.map { it.width })
        assertEquals(buttons[0].x, buttons[1].x)
        assertEquals(12.0, buttons[1].y - buttons[0].y - 55.0, 0.001)
    }

    @Test
    fun `nothing sticks out of the panel`() {
        for (width in listOf(360.0, 440.0, 560.0, 640.0, 704.0, 900.0)) {
            for (bar in DetailSkeleton.bars(width)) assertTrue(bar.end() <= width - 32 + 0.001, "$width: $bar")
        }
    }

    @Test
    fun `three buttons need less room each`() {
        assertTrue(DetailPanel.beside(640.0, 3))
        assertFalse(DetailPanel.beside(500.0, 3))
        assertTrue(DetailPanel.beside(500.0, 2))
        assertFalse(DetailPanel.beside(376.0, 2))
        assertTrue(DetailPanel.beside(376.0, 1))
    }
}
