package dev.ikrar.sulo.core.secret

import dev.ikrar.sulo.core.net.Domain
import dev.ikrar.sulo.core.net.Outgoing
import dev.ikrar.sulo.core.platform.CachePolicy
import dev.ikrar.sulo.core.platform.FileUpload
import dev.ikrar.sulo.core.platform.FormField
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.platform.PickedFile
import dev.ikrar.sulo.core.platform.UserAgent
import dev.ikrar.sulo.core.platform.userAgentHeader
import java.security.MessageDigest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class SecretTest {
    @Test
    fun nothingThatCarriesASecretPrintsIt() {
        val field = FormField("password", "JEBAKAN")
        val upload = FileUpload("f", PickedFile("a", "b", 1, "c"), listOf(field))
        val url = "https://sikola-v2.unhas.ac.id/x?key=JEBAKAN"
        val all = listOf(
            Secret("JEBAKAN"), field, upload, Outgoing(url, "POST", body = "JEBAKAN", upload = upload, trigger = "manual"),
            HttpRequest(url, "POST", null, "JEBAKAN", true, false, CachePolicy.DEFAULT, 1, false, upload),
            HttpReply(HttpReplyKind.ANSWER, 200, mapOf("Set-Cookie" to "JEBAKAN"), "JEBAKAN"),
        )
        assertFalse("JEBAKAN" in all.toString(), all.toString())
    }

    @Test
    fun md5IsMd5() {
        val random = Random(5)
        val texts = listOf("", "abc") + (50..70).map { "x".repeat(it) } + List(200) { random.nextBytes(it).decodeToString() }
        for (text in texts) {
            val expected = MessageDigest.getInstance("MD5").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
            assertEquals(expected, md5Hex(text))
        }
    }

    /** No setting, remote config or stored value can move a site; these are the only addresses there are. */
    @Test
    fun theSitesAreTheCampusOwn() {
        val expected = mapOf(
            "SIKOLA" to listOf("https://sikola-v2.unhas.ac.id"), "SULO_DATA" to listOf("https://ikrar06.github.io"),
            "SIPAKAMASE" to listOf("https://sipakamase.unhas.ac.id"),
            "NEOSIA" to listOf("https://neosia.unhas.ac.id", "https://api.neosia.unhas.ac.id"),
        )
        assertEquals(expected, Domain.entries.associate { it.name to it.origins })
    }

    @Test
    fun suloAlwaysNamesItselfFirst() {
        assertEquals("Sulo/2.0.0 (Android)", userAgentHeader(UserAgent.SULO, "2.0.0", "Android"))
        assertEquals("Sulo/2.0.0 (kompatibel MoodleMobile)", userAgentHeader(UserAgent.MOODLE_COMPATIBLE, "2.0.0", "Android"))
    }
}
