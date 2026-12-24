package dev.ikrar.sulo.shared

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals

class TaskGroupingTest {
    private val makassar = TimeZone.of("Asia/Makassar")
    private fun at(text: String, zone: TimeZone = makassar) = LocalDateTime.parse(text).toInstant(zone).epochSeconds

    /** A Monday. */
    private val now = at("2026-11-16T13:48")

    @Test
    fun groupsFollowCalendarDays() {
        val cases = mapOf(
            "2026-11-16T13:47" to TaskGroup.OVERDUE,
            "2026-11-16T13:48" to TaskGroup.TODAY,
            "2026-11-16T23:59" to TaskGroup.TODAY,
            "2026-11-17T00:00" to TaskGroup.THIS_WEEK,
            "2026-11-22T23:59" to TaskGroup.THIS_WEEK,
            "2026-11-23T00:00" to TaskGroup.NEXT_WEEK,
            "2026-11-29T23:59" to TaskGroup.NEXT_WEEK,
            "2026-11-30T00:00" to TaskGroup.LATER,
        )
        cases.forEach { (due, want) -> assertEquals(want, groupOf(at(due), now, makassar), due) }
        assertEquals(TaskGroup.NO_DUE_DATE, groupOf(null, now, makassar))
    }

    @Test
    fun onSundayMondayIsStillThisWeek() {
        val sunday = at("2026-11-22T10:00")
        assertEquals(TaskGroup.TODAY, groupOf(at("2026-11-22T23:59"), sunday, makassar))
        assertEquals(TaskGroup.THIS_WEEK, groupOf(at("2026-11-23T08:00"), sunday, makassar))
        assertEquals(TaskGroup.NEXT_WEEK, groupOf(at("2026-11-29T08:00"), sunday, makassar))
    }

    @Test
    fun theSameMomentIsAnotherDayInAnotherZone() {
        val due = at("2026-11-17T00:30")
        assertEquals(TaskGroup.THIS_WEEK, groupOf(due, now, makassar))
        assertEquals(TaskGroup.TODAY, groupOf(due, now, TimeZone.of("Asia/Jakarta")))
    }

    @Test
    fun labels() {
        assertEquals("2 hari", dueLabel(now - 2 * 86_400 - 5, now, makassar))
        assertEquals("1 menit", dueLabel(now - 1, now, makassar))
        assertEquals("20.40", dueLabel(at("2026-11-16T20:40"), now, makassar))
        assertEquals("Besok", dueLabel(at("2026-11-17T23:59"), now, makassar))
        assertEquals("Rabu", dueLabel(at("2026-11-18T08:00"), now, makassar))
        assertEquals("Minggu", dueLabel(at("2026-11-22T08:00"), now, makassar))
        assertEquals("27 Nov", dueLabel(at("2026-11-27T08:00"), now, makassar))
        assertEquals("", dueLabel(null, now, makassar))
    }

    @Test
    fun aFinishedTaskIsNeverLate() {
        assertEquals("Kemarin", doneLabel(at("2026-11-15T08:00"), now, makassar))
        assertEquals("Jumat", doneLabel(at("2026-11-13T08:00"), now, makassar))
        assertEquals("2 Nov", doneLabel(at("2026-11-02T08:00"), now, makassar))
        assertEquals("08.00", doneLabel(at("2026-11-16T08:00"), now, makassar))
        assertEquals("Besok", doneLabel(at("2026-11-17T08:00"), now, makassar))
        assertEquals("", doneLabel(null, now, makassar))
    }
}
