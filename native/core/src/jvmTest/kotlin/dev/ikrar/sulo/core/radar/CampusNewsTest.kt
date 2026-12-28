package dev.ikrar.sulo.core.radar

import dev.ikrar.sulo.core.calendar.AcademicCalendar
import dev.ikrar.sulo.core.calendar.BUNDLED_CALENDAR
import dev.ikrar.sulo.core.calendar.EventCategory
import dev.ikrar.sulo.core.calendar.calendarFrom
import dev.ikrar.sulo.core.calendar.movedDates
import dev.ikrar.sulo.core.model.Change
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.platform.coreJson
import dev.ikrar.sulo.core.presensi.Points
import dev.ikrar.sulo.core.presensi.RecapRow
import dev.ikrar.sulo.core.presensi.noPoints
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The same cases as the extension's campus-news-2.test.ts. */
class CampusNewsTest {
    private fun recap(taken: Int, got: Double?, courseId: Long = 7) = listOf(RecapRow(courseId, 70, taken, got?.let { Points(it, taken * 2.0) }, null))

    @Test
    fun aMeetingWithoutPoints() {
        assertEquals(listOf(Change(ChangeKind.NO_POINTS, courseId = 7, taken = 4)), noPoints(recap(3, 6.0), recap(4, 6.0)))
        assertEquals(1, noPoints(recap(0, null), recap(1, 0.0)).size)
        assertTrue(noPoints(emptyList(), recap(4, 0.0)).isEmpty())
        assertTrue(noPoints(recap(3, 6.0, 8), recap(4, 6.0)).isEmpty())
        assertTrue(noPoints(recap(3, 6.0), recap(4, 8.0)).isEmpty())
        assertTrue(noPoints(recap(3, 6.0), recap(3, 4.0)).isEmpty())
        assertTrue(noPoints(recap(3, null), recap(4, null)).isEmpty())
        assertTrue(noPoints(recap(3, null), recap(4, 0.0)).isEmpty())
    }

    @Test
    fun aDateThatMoved() {
        val calendar = checkNotNull(calendarFrom(BUNDLED_CALENDAR))
        val exam = calendar.events.first { it.category == EventCategory.UAS && it.isForStudents && it.start > "2026-11-18" }
        fun with(start: String, end: String?): AcademicCalendar = calendar.copy(events = calendar.events.map { if (it.id == exam.id) it.copy(start = start, end = end) else it })
        val moved = with("2027-01-04", "2027-01-08")
        assertEquals(listOf(Change(ChangeKind.CALENDAR_MOVED, name = exam.title, key = exam.id, startDay = "2027-01-04", endDay = "2027-01-08")), movedDates(calendar, moved, "2026-11-18"))
        assertTrue(movedDates(calendar, moved, "2027-06-01").isEmpty())
        assertTrue(movedDates(calendar, calendar.copy(revision = 99), "2026-11-18").isEmpty())
        assertTrue(movedDates(calendar.copy(year = "2025/2026"), moved, "2026-11-18").isEmpty())
    }

    @Test
    fun theyAreStoredAsTheExtensionStoresThem() {
        val status = Change(ChangeKind.ACTIVITY_STATUS, name = "Magang", toName = "Selesai", key = "1:Magang")
        val text = coreJson.encodeToString(Change.serializer(), status)
        assertTrue("\"to\":\"Selesai\"" in text, text)
        assertEquals(status, coreJson.decodeFromString(Change.serializer(), text))
        val moved = coreJson.decodeFromString(Change.serializer(), """{"kind":"calendar_moved","courseId":null,"key":"uas","name":"UAS","start":"2027-01-04","end":null}""")
        assertEquals("2027-01-04" to null, moved.startDay to moved.endDay)
        val log = appendChanges(emptyList(), listOf(status, moved, Change(ChangeKind.NO_POINTS, courseId = 7, taken = 4)), 1)
        assertEquals(listOf("sipakamase:1:Magang" to false, "calendar:uas:2027-01-04:open" to true, "attendance:7:4" to true), log.map { it.id to it.notify })
        assertEquals(listOf(NewsCategory.CAMPUS, NewsCategory.CAMPUS, NewsCategory.ATTENDANCE), log.map { newsCategory(it.change) })
    }
}
