package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.presensi.AttendanceStatus
import dev.ikrar.sulo.core.presensi.SessionRow
import kotlin.test.Test
import kotlin.test.assertEquals

class MeetingsTest {
    private fun row(at: Long?, status: AttendanceStatus = AttendanceStatus.PRESENT, date: String = "Sen 28 Des 2026") =
        SessionRow(date, "1PM - 3:30PM", at, "", status, "", null, "")

    @Test
    fun meetingsAreNumberedByWhenTheyAreAndNotByWhatIsRecorded() {
        val meetings = meetingsOf(listOf(row(100), row(300), row(200, AttendanceStatus.UNKNOWN), row(400, AttendanceStatus.UNKNOWN)))
        assertEquals(listOf(100L to 1, 200L to 2, 300L to 3, 400L to 4), meetings.map { it.at to it.number })
    }

    @Test
    fun aRowWithoutAReadableDateStaysAfterTheOneBeforeIt() {
        val meetings = meetingsOf(listOf(row(100), row(null, date = "entah"), row(200)))
        assertEquals(listOf("", "entah 1PM - 3:30PM", ""), meetings.map { it.written })
    }
}
