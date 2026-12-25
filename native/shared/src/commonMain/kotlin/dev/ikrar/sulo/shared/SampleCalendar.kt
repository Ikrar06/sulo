package dev.ikrar.sulo.shared

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** Made-up campus dates, as drawn: today is in week 12 and the exams begin in two weeks. */
internal fun sampleAcademic(today: LocalDate, start: SampleStart = SampleStart.FULL): AcademicCalendar {
    // In the weeks of KRS the same semester lies seven weeks back.
    val back = today.dayOfWeek.ordinal + if (start == SampleStart.KRS) 49 else 0
    val monday = today.minus(back, DateTimeUnit.DAY)
    fun day(n: Int) = monday.plus(n, DateTimeUnit.DAY)
    return AcademicCalendar(
        events = listOf(
            AcademicEvent("uts", "Ujian tengah semester", AcademicKind.EXAM, day(-28), day(-24)),
            AcademicEvent("uas", "Ujian final semester", AcademicKind.EXAM, day(14), day(19)),
            AcademicEvent("nilai", "Batas akhir penginputan nilai", AcademicKind.ADMIN, day(32)),
            AcademicEvent("libur", "Libur semester", AcademicKind.BREAK, day(21), day(89)),
            AcademicEvent("wisuda", "Wisuda", AcademicKind.GRADUATION, day(29), day(31)),
            AcademicEvent("ukt", "Pembayaran UKT semester akhir", AcademicKind.ADMIN, day(47), day(81)),
            AcademicEvent("krs", "Pengisian KRS semester akhir", AcademicKind.ADMIN, day(48), day(88)),
            AcademicEvent("kkn", "Kuliah Kerja Nyata", AcademicKind.OTHER, day(23), day(105), estimate = true),
        ),
        holidays = listOf(Holiday("h1", "Hari libur contoh", day(9)), Holiday("h2", "Cuti bersama contoh", day(10), jointLeave = true)) +
            if (start == SampleStart.HOLIDAY) listOf(Holiday("h0", "Hari Kemerdekaan", today)) else emptyList(),
        semesters = listOf(TeachingWeeks(List(14) { day(7 * (it - 11)) }), TeachingWeeks(List(16) { day(91 + 7 * it) })),
        lastDay = day(230),
        checkedOn = day(-20),
        official = "https://www.unhas.ac.id/kalender-akademik/?lang=id",
    )
}

/** One class NEOSIA knows and SIKOLA does not, so the question has somewhere to come from. */
internal fun sampleLoose(): List<LooseClass> = listOf(
    LooseClass("k1", "Statistika Terapan", listOf(ClassSlot(4, 13 * 60 + 30, 15 * 60 + 10, "Ruang 201")), "Contoh Tiga, S.Si., M.Si."),
)
