package dev.ikrar.sulo.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CutMiddleTest {
    private fun cut(text: String, room: Int) = cutMiddle(text) { it.length <= room }

    @Test
    fun whatFitsStaysAsItIs() {
        assertEquals("laporan.pdf", cut("laporan.pdf", 11))
        assertEquals("", cut("", 0))
    }

    @Test
    fun bothEndsStay() {
        val name = "laporan-praktikum-aliran-pipa-kelompok-3.pdf"
        (6..40).forEach { room ->
            val short = cut(name, room)
            assertTrue(short.length <= room && short.first() == 'l' && short.last() == 'f', short)
            assertEquals(1, short.count { it == '…' })
        }
        assertTrue(cut(name, 24).endsWith("k-3.pdf"))
    }

    @Test
    fun noBlankBesideTheDotsAndNoHalfEmoji() {
        assertEquals("Tugas…khir", cut("Tugas besar mata kuliah akhir", 11))
        val short = (3..9).map { cut("😸😸😸😸😸😸", it) }
        assertTrue(short.all { s -> s.count { it.isHighSurrogate() } == s.count { it.isLowSurrogate() } })
        assertEquals("…", cut("panjang", 0))
    }
}
