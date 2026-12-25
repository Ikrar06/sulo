package dev.ikrar.sulo.core.presensi

import dev.ikrar.sulo.core.html.pageUserId
import dev.ikrar.sulo.core.support.assertSame
import dev.ikrar.sulo.core.support.checkEach
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.int
import dev.ikrar.sulo.core.support.intOrNull
import dev.ikrar.sulo.core.support.longOrNull
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.tasks.gradeFromCell
import dev.ikrar.sulo.core.tasks.parseAssignGrade
import dev.ikrar.sulo.core.tasks.parseCourseReport
import dev.ikrar.sulo.core.time.zonedToUnix
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.encodeToJsonElement

private const val ZONE = "Asia/Makassar"

class PageVectorsTest {
    private val vectors = coreVectors("pages")

    private fun page(name: String) = vectors.getValue("pages")[name].text

    private fun check(html: String, out: JsonElement) {
        assertEquals(out["user"].longOrNull, pageUserId(html), "user")
        assertSame(out["grade"], parseAssignGrade(html), "grade")
        assertSame(out["recap"], parseRecap(html), "recap")
        assertSame(out["sessions"], parseSessions(html, ZONE), "sessions")
        val report = parseCourseReport(html)?.let { found ->
            JsonObject(found.entries.associate { (id, item) -> "$id" to JsonObject(mapOf("name" to JsonPrimitive(item.name), "grade" to Json.encodeToJsonElement(item.grade))) })
        }
        assertSame(out["report"], report ?: JsonNull, "report")
    }

    @Test
    fun pagesAreRead() = vectors.checkEach("whole") { input, out -> check(page(input.text), out) }

    @Test
    fun damagedPagesAreReadOrRefusedAlike() = vectors.checkEach("edited") { input, out ->
        val html = page(input["page"].text)
        val at = input["at"].int
        check(html.replaceRange(at, at + input["length"].int, input["put"].text), out)
    }

    @Test
    fun gradeCells() = vectors.checkEach("cells") { input, out -> assertSame(out, gradeFromCell(input.text)) }

    @Test
    fun pointsAndPercentages() {
        vectors.checkEach("points") { input, out -> assertSame(out, parsePoints(input.text)) }
        vectors.checkEach("percents") { input, out -> assertSame(out, parsePercent(input.text)) }
    }

    @Test
    fun statusWords() = vectors.checkEach("status") { input, out -> assertSame(out, statusOf(input.text)) }

    @Test
    fun datesAndTimes() {
        vectors.checkEach("dates") { input, out -> assertEquals(out.longOrNull, dateKeyOf(input.text)?.let { zonedToUnix(it, 0, ZONE) }) }
        vectors.checkEach("clocks") { input, out -> assertEquals(out.intOrNull, startMinuteOf(input.text)) }
        vectors.checkEach("ranges") { input, out ->
            val expected = if (out is JsonNull) null else TimeRange(out["start"].int, out["end"].int)
            assertEquals(expected, parseTimeRange(input.text))
        }
        vectors.checkEach("whens") { input, out -> splitDateTime(input.text).let { assertEquals(out[0].text to out[1].text, it.date to it.time) } }
    }
}
