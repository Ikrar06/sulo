package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.materials.CourseMaterials
import dev.ikrar.sulo.core.materials.SikolaFile
import dev.ikrar.sulo.core.model.CourseSnapshot
import dev.ikrar.sulo.core.model.GradeRead
import dev.ikrar.sulo.core.model.SnapshotItem
import dev.ikrar.sulo.core.presensi.AttendanceData
import dev.ikrar.sulo.core.presensi.AttendanceStatus
import dev.ikrar.sulo.core.presensi.CourseSessions
import dev.ikrar.sulo.core.presensi.Recap
import dev.ikrar.sulo.core.presensi.RecapRow
import dev.ikrar.sulo.core.presensi.SessionRow
import dev.ikrar.sulo.shared.Course
import dev.ikrar.sulo.shared.FileKind
import dev.ikrar.sulo.shared.MeetingStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import dev.ikrar.sulo.core.materials.Material as KeptMaterial

private const val AT = 1_795_000_000L

class LiveCoursePartsTest {
    private val course = Course("3", "Mekanika Fluida A")

    private fun item(cmId: Long, module: String, section: Long, name: String = "Entri $cmId", isOpen: Boolean = true) =
        cmId.toString() to SnapshotItem(cmId, module, name, section, "Pekan $section", visible = true, uservisible = isOpen, url = "https://contoh.test/$cmId", firstSeenAt = AT, missCount = 0)

    private fun file(id: Int, name: String) = SikolaFile(name, "/pluginfile.php/$id/mod_resource/content/1/$name", 10)

    private fun sessions(vararg rows: SessionRow) = attendance(CourseSessions(AT, rows.toList()))

    private fun attendance(sessions: CourseSessions?, percent: Double = 87.5, courseId: Long = 3) = AttendanceData(
        recap = Recap(AT, listOf(RecapRow(courseId, cmid = 39, taken = 8, points = null, percent))),
        details = sessions?.let { mapOf("39" to it) }.orEmpty(), lastRequestAt = AT, unknownShapeAt = null,
    )

    private fun row(status: AttendanceStatus, words: String, at: Long? = AT) = SessionRow("12 Nov 2026", "08.00", at, "", status, words, null, "")

    @Test
    fun whatWasNeverReadIsNotEmpty() {
        val bare = course.withParts(KeptParts(snapshots = mapOf("3" to CourseSnapshot(5, 3, AT, 1, mapOf(item(1, "resource", 1))))), KeptTasks())
        assertNull(bare.materials)
        assertNull(bare.meetings)
        assertNull(bare.attendancePercent)
        assertNull(bare.grades)
    }

    @Test
    fun aCourseWithoutAttendanceIsKnownToHaveNone() {
        assertEquals(emptyList(), course.withParts(KeptParts(attendance = attendance(null, courseId = 9)), KeptTasks()).meetings)
        assertNull(course.withParts(KeptParts(attendance = attendance(null)), KeptTasks()).meetings, "its page was not opened yet")
    }

    @Test
    fun theNewestWeekIsFirstAndEachEntryOpensWhereItCan() {
        val snapshot = CourseSnapshot(5, 3, AT, 1, mapOf(
            item(1, "resource", 1, "Bab 1.2 Fluida"), item(2, "folder", 2), item(3, "url", 2), item(4, "quiz", 2),
            item(5, "forum", 2), item(6, "resource", 2, isOpen = false), item(7, "resource", 1),
        ))
        val read = CourseMaterials(AT, mapOf(
            "1" to KeptMaterial(listOf(file(1, "a.pdf"))), "2" to KeptMaterial(listOf(file(2, "b.pptx"), file(3, "c.xlsx"))), "3" to KeptMaterial(link = "https://lain.test/"),
        ))
        val weeks = course.withParts(KeptParts(mapOf("3" to snapshot), mapOf("3" to read)), KeptTasks()).materials!!
        assertEquals(listOf("Pekan 2", "Pekan 1"), weeks.map { it.title })
        assertEquals(listOf("b.pptx", "c.xlsx", "Entri 3", "Entri 4"), weeks[0].materials.map { it.name })
        assertEquals(listOf(FileKind.SLIDES, FileKind.SPREADSHEET, FileKind.LINK, FileKind.QUIZ), weeks[0].materials.map { it.kind })
        assertEquals("https://lain.test/", weeks[0].materials[2].link)
        assertEquals(listOf("Bab 1.2 Fluida" to FileKind.PDF, "Entri 7" to FileKind.LINK), weeks[1].materials.map { it.name to it.kind })
        assertEquals("https://contoh.test/7", weeks[1].materials[1].link)
    }

    @Test
    fun attendanceIsNeverShownBetterThanItIs() {
        val seen = course.withParts(KeptParts(attendance = sessions(
            row(AttendanceStatus.PRESENT, "Hadir"), row(AttendanceStatus.UNKNOWN, "Dispensasi", at = null), row(AttendanceStatus.UNKNOWN, "?", at = AT + 9),
        )), KeptTasks())
        assertEquals(87, seen.attendancePercent)
        assertEquals(listOf(MeetingStatus.PRESENT, MeetingStatus.UNKNOWN, MeetingStatus.NOT_YET), seen.meetings!!.map { it.status })
        assertEquals(listOf("", "12 Nov 2026 08.00", ""), seen.meetings!!.map { it.written })
        assertEquals(listOf(1, 2, 3), seen.meetings!!.map { it.number })
    }

    @Test
    fun aGradePageThatNeverAnsweredIsNotAnEmptyOne() {
        assertNull(course.withParts(KeptParts(gradeReads = mapOf("3" to GradeRead(null, AT))), KeptTasks()).grades)
        assertEquals(emptyList(), course.withParts(KeptParts(gradeReads = mapOf("3" to GradeRead(AT, AT))), KeptTasks()).grades!!.items)
    }
}
