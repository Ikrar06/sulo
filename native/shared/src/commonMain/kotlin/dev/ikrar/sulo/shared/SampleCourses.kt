package dev.ikrar.sulo.shared

import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant
import kotlin.math.roundToInt

private const val DAY = 86_400L
private const val ONE = 13 * 60

/** Made-up courses, as drawn. The first one meets on today's weekday, so today's unrecorded meeting is always there to see. */
internal fun sampleCourses(now: Long, zone: TimeZone, running: Boolean = false, meetsToday: Boolean = true): List<Course> {
    val t = Instant.fromEpochSeconds(now).toLocalDateTime(zone)
    val startOfToday = now - t.time.toSecondOfDay()
    fun day(back: Int, minute: Int = ONE) = startOfToday - back * DAY + minute * 60L

    /** As many weeks as it takes for the bar to say the same as the ring in the list. */
    fun meetings(slot: ClassSlot, percent: Int): List<Meeting> {
        val total = (10..20).first { n -> (0..n).any { (100.0 * it / n).roundToInt() == percent } }
        val there = (0..total).first { (100.0 * it / total).roundToInt() == percent }
        val sinceLast = (t.date.dayOfWeek.ordinal - slot.day + 6) % 7 + 1
        return List(total) { i ->
            val status = if (i in 3 until 3 + total - there) MeetingStatus.ABSENT else MeetingStatus.PRESENT
            Meeting("m${i + 1}", i + 1, day(sinceLast + 7 * (total - 1 - i), slot.start), status)
        }
    }

    fun course(id: String, name: String, color: CourseColor, slot: ClassSlot, percent: Int) = Course(
        id, name, code = "CONTOH-$id", color = color, credits = 3, slots = listOf(slot), lecturer = "Dr. Contoh Dua, M.T.",
        materials = emptyList(), meetings = meetings(slot, percent), attendancePercent = percent, grades = GradeBook(emptyList(), now - 300),
    )

    fun other(id: String, name: String, semester: Int?) = Course(id, name, code = "CONTOH-$id", followed = false, semester = semester)

    val fluidAt = if (running) t.hour * 60 else ONE

    val present = MeetingStatus.PRESENT
    val statuses = listOf(
        present, present, MeetingStatus.LATE, present, present, MeetingStatus.ABSENT,
        present, present, MeetingStatus.LATE, MeetingStatus.ABSENT, present,
    )
    val drawn = statuses.mapIndexed { i, status -> Meeting("m${i + 1}", i + 1, day(7 * (statuses.size - i)), status) } +
        Meeting("m12", 12, day(0), MeetingStatus.NOT_YET)

    val fluid = course("1", "Mekanika Fluida", CourseColor.ORANGE, ClassSlot(t.date.dayOfWeek.ordinal, fluidAt, minOf(fluidAt + 150, 24 * 60 - 1), "Ruang 105"), 82).copy(
        lecturer = "Dr. Contoh Satu, S.T., M.T.",
        materials = listOf(
            MaterialWeek(
                "Pekan ke-12",
                listOf(
                    Material("modul", "Modul 6 aliran pipa.pdf", bytes = 2_516_582, saved = true),
                    Material("slide", "Slide bilangan Reynolds.pptx", bytes = 5_347_738),
                ),
                fresh = true,
            ),
            MaterialWeek(
                "Pekan ke-11",
                listOf(
                    Material("contoh", "Contoh soal kehilangan energi.pdf", bytes = 880_640, saved = true),
                    Material("tabel", "Tabel kekasaran pipa.xlsx", bytes = 122_880, saved = true),
                ),
            ),
            // Not drawn: one of everything else the page has to be able to show.
            MaterialWeek(
                "Pekan ke-10",
                listOf(
                    Material("rekaman", "Rekaman praktikum.mp4", bytes = 41 * MB),
                    Material("kuis", "Kuis tekanan hidrostatis", FileKind.QUIZ, dueAt = day(20, 23 * 60 + 59)),
                    Material("video", "Video penjelasan venturimeter", FileKind.LINK),
                ),
            ),
        ),
        meetings = drawn,
        meetingsReadAt = now,
        grades = GradeBook(
            listOf(
                GradeItem("Ujian tengah semester", "88", day(10)),
                GradeItem("Laporan bilangan Reynolds", "90", day(11)),
                GradeItem("Kuis tekanan hidrostatis", "85", day(26)),
                GradeItem("Tugas sifat fluida", "92,5", day(46)),
                GradeItem("Laporan praktikum aliran pipa", null, handedIn = false),
            ),
            readAt = now - 300,
        ),
    )
    val all = listOf(
        fluid,
        course("2", "Etika Profesi", CourseColor.GREEN, ClassSlot(0, 7 * 60 + 30, 9 * 60, "Ruang 203"), 100),
        course("3", "Perencanaan Wilayah", CourseColor.PURPLE, ClassSlot(1, 10 * 60 + 20, 12 * 60, "Ruang 105"), 94)
            .copy(grades = GradeBook(listOf(GradeItem("Kuis pekan 4", "86", now - 3_600), GradeItem("Kuis pekan 5", null, handedIn = false)), now - 300)),
        course("4", "Hidrologi Terapan", CourseColor.BLUE, ClassSlot(4, 7 * 60 + 50, 10 * 60, "Ruang Sidang"), 92),
        course("5", "Praktikum Lapangan", CourseColor.YELLOW, ClassSlot(3, ONE, 16 * 60, "Lab Hidrolika"), 100),
        course("6", "Statistika", CourseColor.RED, ClassSlot(2, 8 * 60, 10 * 60, "Ruang 201"), 85),
        other("7", "Fisika Dasar", 1),
        other("8", "Kimia Dasar", 1),
        other("9", "Orientasi Kampus", null),
        other("10", "Bahasa Inggris", 2),
    )
    val weekday = t.date.dayOfWeek.ordinal
    return if (meetsToday) all else all.map { c -> c.copy(slots = c.slots.map { if (it.day == weekday) it.copy(day = (weekday + 2) % 5) else it }) }
}
