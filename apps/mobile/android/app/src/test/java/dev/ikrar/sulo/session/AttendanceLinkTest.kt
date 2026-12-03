package dev.ikrar.sulo.session

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The shared vectors (packages/core/src/sikola/attendance-link-vectors.json):
 * the same file the TypeScript rules run, so the scanner opens exactly what
 * core allows and refuses everything else.
 */
class AttendanceLinkTest {
    private val cases = run {
        val file = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "packages/core/src/sikola/attendance-link-vectors.json") }.first { it.exists() }
        val array = JSONObject(file.readText()).getJSONArray("cases")
        (0 until array.length()).map { array.getJSONObject(it) }
    }

    @Test
    fun everyVectorAnswersLikeCore() {
        assertTrue(cases.size > 25)
        for (c in cases) {
            val expected = if (c.isNull("url")) null else c.getString("url")
            assertEquals(c.getString("name"), expected, AttendanceLink.urlFor(c.getString("in")))
        }
    }

    @Test
    fun onlyTheAttendancePageOfSikolaIsEverReturned() {
        for (c in cases) AttendanceLink.urlFor(c.getString("in"))?.let { assertTrue(it.startsWith("https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?")) }
    }
}
