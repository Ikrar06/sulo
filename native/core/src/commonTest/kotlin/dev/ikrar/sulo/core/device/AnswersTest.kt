package dev.ikrar.sulo.core.device

import kotlin.test.Test
import kotlin.test.assertEquals

class AnswersTest {
    @Test
    fun joinedCookiesComeApartAgain() {
        val each = listOf("Sesi=JEBAKANtamu; path=/; secure", "Sesi=JEBAKANmasuk; expires=Wed, 21-Jan-2032 07:28:00 GMT; path=/", "a=x,y; Expires=Thu, 01 Jan 1970 00:00:01 GMT; Max-Age=0", "b=")
        assertEquals(each, setCookieLines(each.joinToString(", ")))
        assertEquals(each, setCookieLines(each.joinToString(",")))
        assertEquals(listOf("lain=1"), setCookieLines("lain=1"))
    }
}
