package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.calendar.AcademicCalendar
import dev.ikrar.sulo.core.calendar.AcademicEvent
import dev.ikrar.sulo.core.calendar.Audience
import dev.ikrar.sulo.core.calendar.EventCategory
import dev.ikrar.sulo.core.calendar.Holiday
import dev.ikrar.sulo.core.calendar.SkippedWeek
import dev.ikrar.sulo.core.calendar.StudyLevel
import dev.ikrar.sulo.core.calendar.TeachingWeek
import dev.ikrar.sulo.core.calendar.TeachingWeeks
import dev.ikrar.sulo.shared.AcademicKind
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class LiveCalendarTest {
    private fun event(id: String, category: EventCategory, end: String? = "2027-01-09", audience: Audience = Audience.STUDENTS, levels: List<StudyLevel> = listOf(StudyLevel.ALL)) =
        AcademicEvent(id, null, category, "Judul $id", "2027-01-04", end, audience = audience, levels = levels)

    private fun shown(vararg events: AcademicEvent) = AcademicCalendar(
        year = "2026/2027", revision = 1, validUntil = "2027-06-30", verifiedOn = "2026-11-16", decree = "1/CONTOH/2026",
        pdfUrl = "https://contoh.test/a.pdf", pageUrl = "https://contoh.test/", events = events.toList(),
        holidays = listOf(Holiday("a", "Libur contoh", "2026-12-25", "2026-12-25"), Holiday("b", "Cuti contoh", "2026-12-24", "2026-12-24", isJointLeave = true)),
        firstSemester = TeachingWeeks(listOf(TeachingWeek(1, "2026-08-18"), TeachingWeek(2, "2026-08-31")), listOf(SkippedWeek("2026-08-24", "Contoh")), null, null),
        secondSemester = null,
    ).forScreen()

    @Test
    fun whatOnlyApplicantsNeedStaysOut() {
        val events = shown(
            event("umum", EventCategory.OTHER, audience = Audience.EVERYONE), event("daftar", EventCategory.ADMINISTRATION, audience = Audience.APPLICANTS),
            event("masuk", EventCategory.ADMISSION), event("krs", EventCategory.KRS),
        ).events
        assertEquals(listOf("umum", "krs"), events.map { it.id })
    }

    @Test
    fun nobodyIsCountedDownToADateThatIsNotTheirs() {
        val events = shown(
            event("krs", EventCategory.KRS), event("pasca", EventCategory.CLASSES, levels = listOf(StudyLevel.S2, StudyLevel.S3)),
            event("s1", EventCategory.UAS, levels = listOf(StudyLevel.S1)), event("prodi", EventCategory.SCHEDULE),
        ).events
        assertEquals(listOf(AcademicKind.ADMIN, AcademicKind.OTHER, AcademicKind.EXAM, AcademicKind.OTHER), events.map { it.kind })
    }

    @Test
    fun withoutAnEndOnlyTheFirstDayIsCertain() {
        assertEquals(LocalDate(2027, 1, 4), shown(event("libur", EventCategory.HOLIDAY, end = null)).events.single().end)
    }

    @Test
    fun weeksAndHolidaysKeepWhatTheyAre() {
        val calendar = shown()
        assertEquals(listOf(false, true), calendar.holidays.map { it.jointLeave })
        assertEquals(LocalDate(2026, 11, 16), calendar.checkedOn)
        assertEquals(1, calendar.semesters.size, "the second semester has no list yet")
        assertEquals(listOf(LocalDate(2026, 8, 24)), calendar.semesters.single().skipped)
    }
}
