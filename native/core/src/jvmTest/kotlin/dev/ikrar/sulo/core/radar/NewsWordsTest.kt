package dev.ikrar.sulo.core.radar

import dev.ikrar.sulo.core.support.checkEach
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.longOrNull
import dev.ikrar.sulo.core.support.read
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.support.textOrNull
import kotlin.test.Test
import kotlin.test.assertEquals

class NewsWordsTest {
    private val vectors = coreVectors("watch")

    @Test
    fun howFarADeadlineMoved() = vectors.checkEach("shift") { input, out ->
        val shift = dueShift(input["from"].longOrNull, input["to"].longOrNull, input["zone"].text)
        val amount = shift.amount?.let { " ${it.unit.name.lowercase()} ${it.count}" }.orEmpty()
        assertEquals(out.text, shift.kind.name.lowercase() + amount)
    }

    @Test
    fun whereNewsLeads() = vectors.checkEach("leads") { input, out -> assertEquals(out.textOrNull, changeUrl(input.read())) }
}
