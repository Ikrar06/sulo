package dev.ikrar.sulo.shared

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CoursePartsTest {
    private val zone = TimeZone.of("Asia/Makassar")
    private fun at(text: String) = LocalDateTime.parse(text).toInstant(zone).epochSeconds
    private val now = at("2026-11-16T10:00")
    private fun slot(day: Int, from: Int, to: Int, room: String = "") = ClassSlot(day, from * 60, to * 60, room)

    @Test
    fun initials() {
        assertEquals("MF", initialsOf("Mekanika Fluida"))
        assertEquals("ST", initialsOf("Statistika"))
        assertEquals("PK", initialsOf("Pengantar dan Konsep Dasar"))
        assertEquals("ME", initialsOf("mekflu"))
        assertEquals("K3", initialsOf("K3"))
        assertEquals("A", initialsOf("A"))
        assertEquals("", initialsOf("  "))
    }

    @Test
    fun theLineNamesTheNextClass() {
        val both = listOf(slot(0, 8, 10, "Ruang 1"), slot(2, 13, 15, "Ruang 2"))
        assertEquals("Senin 08.00, Ruang 1", scheduleLine(both, at("2026-11-16T09:59"), zone))
        assertEquals("Rabu 13.00, Ruang 2", scheduleLine(both, at("2026-11-16T10:00"), zone))
        assertEquals("Senin 08.00, Ruang 1", scheduleLine(both, at("2026-11-20T10:00"), zone))
        assertEquals("Senin 08.00", scheduleLine(listOf(slot(0, 8, 10)), now, zone))
        assertEquals("", scheduleLine(emptyList(), now, zone))
    }

    @Test
    fun fileKindsComeFromTheExtension() {
        val kinds = listOf("a.PDF", "b.pptx", "c.xlsx", "d.docx", "e.jpeg", "f.zip", "tanpa akhiran").map(::fileKindOf)
        assertEquals(
            listOf(FileKind.PDF, FileKind.SLIDES, FileKind.SPREADSHEET, FileKind.DOCUMENT, FileKind.PICTURE, FileKind.OTHER, FileKind.OTHER),
            kinds,
        )
    }

    @Test
    fun aQuizOrALinkIsOpenedOnItsOwnPageAndNeverSaved() {
        val quiz = Material("q", "Kuis 3", kind = FileKind.QUIZ, dueAt = at("2026-11-18T16:00"), link = "https://example.test/q")
        val link = Material("l", "Video penjelasan", kind = FileKind.LINK, link = "https://example.test/l")
        val rows = weeksOf(listOf(MaterialWeek("Pekan ke-1", listOf(quiz, link))), saving = null, zone)[0].files
        assertEquals(listOf("Kuis, tenggat Rabu, 18 Nov", "Tautan"), rows.map { it.line })
        assertEquals(listOf(FileEnd.OPEN_PAGE, FileEnd.OPEN_PAGE), rows.map { it.end })
    }

    @Test
    fun aFileShowsItsNameWithoutTheExtension() {
        val row = weeksOf(listOf(MaterialWeek("Pekan ke-1", listOf(Material("a", "Modul 6.pdf", bytes = 880_640)))), null, zone)[0].files[0]
        assertEquals("Modul 6", row.name)
        assertEquals("PDF, 860 KB", row.line)
        val unknown = weeksOf(listOf(MaterialWeek("Pekan ke-1", listOf(Material("a", "Tugas v1.2", bytes = null)))), null, zone)[0].files[0]
        assertEquals("Tugas v1.2", unknown.name)
        assertEquals("File", unknown.line)
    }

    @Test
    fun attendanceCountsOnlyWhatIsRecorded() {
        val meetings = listOf(
            Meeting("4", 4, at("2026-11-16T13:00"), MeetingStatus.NOT_YET),
            Meeting("3", 3, at("2026-11-09T13:00"), MeetingStatus.ABSENT),
            Meeting("1", 1, at("2026-10-26T13:00"), MeetingStatus.PRESENT, remark = "Self-recorded"),
            Meeting("2", 2, at("2026-11-02T13:00"), MeetingStatus.UNKNOWN, words = "Dispensasi"),
        )
        val a = attendanceOf(meetings, 67, now, zone)!!
        assertEquals("Presensi 67%", a.heading)
        assertEquals("3 pertemuan", a.count)
        assertEquals(listOf(MeetingStatus.PRESENT, MeetingStatus.UNKNOWN, MeetingStatus.ABSENT), a.pieces)
        assertEquals(listOf("1 hadir", "1 tidak hadir", "1 lainnya"), a.legend.map { it.label })
        assertEquals(listOf("Hari ini", "9 November", "2 November", "26 Oktober"), a.meetings.map { it.title })
        assertEquals(listOf("Belum tercatat", "Tidak hadir", "Dispensasi", "Hadir"), a.meetings.map { it.label })
        assertEquals("Pertemuan 4, 13.00", a.meetings[0].line)
        assertEquals("Dicatat sendiri", a.meetings[3].remark)
        assertEquals("Presensi", attendanceOf(meetings, null, now, zone)!!.heading)
        assertNull(attendanceOf(emptyList(), null, now, zone))
    }

    @Test
    fun gradesSayWhereTheyComeFrom() {
        val book = GradeBook(
            listOf(
                GradeItem("UTS", "88", at("2026-11-06T09:00")),
                GradeItem("Laporan", null, handedIn = false),
                GradeItem("Kuis", null, handedIn = true),
                GradeItem("Proyek", "90"),
            ),
            readAt = now - 300,
        )
        val g = gradesOf(book, now, zone)
        assertEquals("2 dinilai", g.count)
        assertEquals(listOf("Dinilai 6 November", "Belum dikumpulkan", "Menunggu dinilai", "Sudah dinilai"), g.rows.map { it.line })
        assertEquals("Dari halaman nilai SIKOLA, diperbarui 5 menit lalu", g.source)
        assertEquals("Dari halaman nilai SIKOLA, baru saja diperbarui", gradesOf(book.copy(readAt = now), now, zone).source)
    }

    @Test
    fun theTasksOfACourse() {
        val tasks = listOf(
            SuloTask("today", "A", "X", at("2026-11-16T20:40")),
            SuloTask("late", "B", "X", now - 2 * 86_400),
            SuloTask("tomorrow", "C", "X", at("2026-11-17T09:00")),
            SuloTask("far", "D", "X", at("2026-11-27T16:00")),
            SuloTask("free", "E", "X", null),
            SuloTask("ticked", "F", "X", null, done = true, tickedAt = at("2026-09-28T09:00")),
            SuloTask("sent", "G", "X", null, done = true, handedInAt = at("2026-11-02T09:00"), grade = "90"),
        )
        val view = courseTasksOf(tasks, now, zone)
        assertEquals(listOf("late", "today", "tomorrow", "far", "free"), view.open.map { it.id })
        assertEquals(listOf("Terlambat", "Hari ini", "Besok", "Jumat, 27 Nov", "Tanpa tenggat"), view.open.map { it.line })
        assertEquals(listOf("2 hari", "20.40", "09.00", "16.00", ""), view.open.map { it.end })
        assertEquals("5 tugas", view.openCount)
        assertEquals(listOf("Terkumpul 2 November", "Ditandai selesai 28 September"), view.done.map { it.line })
        assertEquals(listOf(true, false), view.done.map { it.graded })
    }
}
