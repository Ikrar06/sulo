package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.net.TechLogEntry
import dev.ikrar.sulo.shared.Failure
import kotlin.test.Test
import kotlin.test.assertEquals

class FailuresTest {
    @Test
    fun onlyWhatWentWrongIsTold() {
        val log = listOf("ok", "page", "json", "redirected", "http_error 503").map { TechLogEntry(1, "token:first+second", it) }
        assertEquals(listOf(Failure(1, "token:first", "http_error 503")), failuresIn(log))
    }
}
