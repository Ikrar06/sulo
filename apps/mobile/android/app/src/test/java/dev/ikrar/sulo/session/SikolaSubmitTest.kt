package dev.ikrar.sulo.session

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The shared submit vectors (packages/core/src/write/submit-vectors.json):
 * the same file core's checkSubmitStep and submissionPageForJs produced, so
 * the native side lets through exactly what core builds and hands
 * JavaScript exactly what core expects (owner decision, 9 Dec 2026).
 */
class SikolaSubmitTest {
    private val root = run {
        val file = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "packages/core/src/write/submit-vectors.json") }.first { it.exists() }
        JSONObject(file.readText())
    }
    private fun list(name: String) = root.getJSONArray(name).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
    private fun fields(a: JSONArray) = (0 until a.length()).map { a.getJSONArray(it).let { p -> p.getString(0) to p.getString(1) } }

    @Test
    fun uploadsAnswerLikeCore() {
        assertEquals(SikolaRequest.SESSKEY_MARKER, root.getString("marker"))
        assertEquals(SikolaSubmit.MAX_BYTES, root.getLong("maxBytes"))
        val uploads = list("uploads")
        assertTrue(uploads.size > 10)
        for (u in uploads) assertEquals(u.getString("name"), u.getBoolean("allowed"), SikolaSubmit.uploadAllowed(fields(u.getJSONArray("fields")), u.getString("fileName"), u.getLong("size")))
    }

    @Test
    fun savesAnswerLikeCore() {
        for (s in list("saves")) {
            val expected = if (s.isNull("allowed")) null else s.getLong("allowed")
            assertEquals(s.getString("name"), expected, SikolaSubmit.saveAllowed(s.getString("body")))
        }
    }

    @Test
    fun javascriptGetsWhatCoreExpects() {
        for (p in list("pages")) {
            val secrets = p.getJSONArray("secrets").let { a -> (0 until a.length()).map { a.getString(it) } }
            assertEquals(p.getString("name"), p.getString("forJs"), SikolaSubmit.formForJs(p.getString("html"), secrets))
        }
    }

    @Test
    fun theRealSesskeyGoesOnlyWhereTheMarkerWas() {
        val save = list("saves").first { it.getString("name") == "the form fields" }.getString("body")
        val out = SikolaSubmit.saveWithSesskey(save, "SESSKEY1234")
        assertTrue(out.contains("sesskey=SESSKEY1234") && !out.contains(SikolaRequest.SESSKEY_MARKER))
        val upload = fields(list("uploads").first { it.getString("name") == "the file picker fields" }.getJSONArray("fields"))
        assertEquals("SESSKEY1234", SikolaSubmit.uploadWithSesskey(upload, "SESSKEY1234").toMap()["sesskey"])
        assertEquals(null, SikolaSubmit.formUrl(0))
        assertEquals("${Sikola.ORIGIN}/mod/assign/view.php?id=42&action=editsubmission", SikolaSubmit.formUrl(42))
    }
}
