package dev.ikrar.sulo.core.presensi

import dev.ikrar.sulo.core.model.CourseRecord
import dev.ikrar.sulo.core.remote.RemoteConfig
import dev.ikrar.sulo.core.remote.isAttendanceScanAllowed
import dev.ikrar.sulo.core.support.bool
import dev.ikrar.sulo.core.support.checkEach
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.double
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.intOrNull
import dev.ikrar.sulo.core.support.long
import dev.ikrar.sulo.core.support.read
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.support.textOrNull
import dev.ikrar.sulo.core.support.vectors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray

class AttendanceVectorsTest {
    private val vectors = coreVectors("attendance")

    private fun course(id: Long, alias: String?) = """{"id":$id,"fullname":"MEKANIKA TANAH $id","shortname":"","startdate":0,"enddate":0,
        "parsed":{"name":"MEKANIKA TANAH $id","classLetter":null,"program":null,"code":null,"matched":false},"inProgress":true,"past":false,
        "activeScore":4,"activeReasons":[],"activePin":null,"alias":$alias,"color":null}""".let { Json.parseToJsonElement(it).read<CourseRecord>() }

    private fun lowest(it: JsonElement) = if (it is JsonNull) null else LowestCourse(it["courseId"].long, it["percent"].double)

    @Test
    fun averagesAndTheLowestCourse() {
        val courses = listOf(course(401, null), course(402, "\"Mektan\""), course(403, null))
        vectors.checkEach("summary") { input, out ->
            val rows = input.read<List<RecapRow>>()
            assertEquals(out["average"].let { if (it is JsonNull) null else it.double }, averagePercent(rows))
            assertEquals(lowest(out["lowest"]), lowestBelowAverage(rows))
            assertEquals(out["spread"].bool, hasAttendanceSpread(rows))
            val summary = out["summary"].takeIf { it !is JsonNull }
            val expected = summary?.let {
                val low = it["lowest"].takeIf { found -> found !is JsonNull }
                AttendanceSummary(it["average"].double, low?.get("name")?.text, low?.get("percent")?.double)
            }
            assertEquals(expected, attendanceSummary(rows, courses))
        }
    }

    @Test
    fun notFetchedIsNotNoAttendance() = vectors.checkEach("status") { input, out ->
        val row = input["taken"].intOrNull?.let { RecapRow(1, 2, it, null, null) }
        assertEquals(out.text, courseAttendance(row, input["fetched"].bool).name.lowercase())
    }

    @Test
    fun whatSikolaShowsAfterAScan() = vectors.checkEach("scans") { input, out ->
        val seen = recordedToday(input["sessions"].read(), 1_794_535_200, input["zone"].text)
        assertEquals(if (out is JsonNull) null else out["status"].text to out["timeText"].text, seen?.let { it.status.name.lowercase() to it.timeText })
    }

    @Test
    fun onlyTheSystemsOwnRemark() = vectors.checkEach("remarks") { input, out -> assertEquals(out.bool, isSelfRecorded(input.text)) }

    @Test
    fun whichCodesMayBeOpened() {
        vectors.checkEach("links") { input, out -> assertEquals(out.textOrNull, scanLink(input.text)?.url) }
        for (case in vectors("packages/core/src/sikola/attendance-link-vectors.json").getValue("cases").jsonArray) {
            assertEquals(case["url"].textOrNull, scanLink(case["in"].text)?.url, case["name"].text)
        }
    }

    @Test
    fun aScannedCodeIsNeverPrinted() {
        val link = assertNotNull(scanLink("https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?qrpass=rahasia&sessid=7"))
        assertFalse("rahasia" in "$link" || "rahasia" in listOf(link).toString())
    }

    @Test
    fun theScannerIsOffUnlessTheConfigSaysOn() = vectors.checkEach("switches") { input, out ->
        val config = RemoteConfig(input["enabled"].bool, 180, "", 0, mobile = input["mobile"])
        assertEquals(out.bool, isAttendanceScanAllowed(config))
    }
}
