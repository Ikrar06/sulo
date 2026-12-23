package dev.ikrar.sulo.session

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The shared write vectors (packages/core/src/moodle/write-vectors.json): the
 * same file core's writeOfBody produced, so the native gate lets through
 * exactly the writes core allows (owner decision, 9 Dec 2026).
 */
class SikolaRequestWriteTest {
    private val root = run {
        val file = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "packages/core/src/moodle/write-vectors.json") }.first { it.exists() }
        JSONObject(file.readText())
    }
    private val cases = root.getJSONArray("cases").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }

    @Test
    fun everyVectorAnswersLikeCore() {
        assertEquals(SikolaRequest.SESSKEY_MARKER, root.getString("marker"))
        assertTrue(cases.size > 20)
        for (c in cases) {
            val expected = if (c.isNull("allowed")) null else c.getString("allowed")
            assertEquals(c.getString("name"), expected, SikolaRequest.allowedWrite(c.getString("body")))
        }
    }

    @Test
    fun aWriteIsNeverAReadBatch() {
        for (c in cases) assertEquals(c.getString("name"), null, SikolaRequest.allowedFunctions(c.getString("body"))?.takeIf { it.any { f -> f !in SikolaRequest.ALLOWED } })
    }

    @Test
    fun theRealSesskeyGoesOnlyIntoTheCalendarForm() {
        val calendar = cases.first { it.getString("name") == "calendar user event" }.getString("body")
        val out = JSONArray(SikolaRequest.withSesskey(calendar, "SESSKEY1234")).getJSONObject(0).getJSONObject("args").getString("formdata")
        assertTrue(out.contains("sesskey=SESSKEY1234"))
        assertTrue(!out.contains(SikolaRequest.SESSKEY_MARKER))
        val read = """[{"index":0,"methodname":"core_session_time_remaining","args":{}}]"""
        assertEquals(read, SikolaRequest.withSesskey(read, "SESSKEY1234"))
    }
}
