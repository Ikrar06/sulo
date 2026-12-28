package dev.ikrar.sulo.core.device

import kotlin.test.Test
import kotlin.test.assertEquals

/** What comes back from the web view after SIKOLA's own attendance page was open in it. */
class SiteCookiesTest {
    private var kept: String? = "Sesi=JEBAKANa; Bahasa=id"
    private val cookies = SiteCookies(object : CookieVault {
        override fun read(host: String) = kept
        override fun write(host: String, cookies: String?) { kept = cookies }
    })

    @Test
    fun aSessionThatWasReplacedIsTheOneToGoOnWith() {
        val lent = cookies.forWebView("h")
        cookies.takeBack("h", lent, "Sesi=JEBAKANb; Bahasa=id; Lain=1")
        assertEquals("Sesi=JEBAKANb; Bahasa=id", kept)
    }

    @Test
    fun nothingComesBackOfASessionThatWasDeletedOrIsAnothers() {
        val lent = cookies.forWebView("h")
        for (now in listOf(null, "Sesi=JEBAKANc; Bahasa=id")) {
            kept = now
            cookies.takeBack("h", lent, "Sesi=JEBAKANb; Bahasa=id")
            assertEquals(now, kept)
        }
    }

    @Test
    fun aWebViewThatHoldsNothingChangesNothing() {
        val before = kept
        for (now in listOf("", "Bahasa=id")) cookies.takeBack("h", cookies.forWebView("h"), now)
        assertEquals(before, kept)
    }
}
