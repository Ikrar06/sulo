package dev.ikrar.sulo.shared

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

private const val EXTRA_ROWS = 48
private const val INSTRUCTIONS =
    "Tulis hasil pengamatan untuk tiga debit. Sertakan grafik, analisis galat, dan foto alat."

private val COURSES = listOf("Mekanika Fluida", "Perencanaan Wilayah", "Praktikum Lapangan", "Hidrologi Terapan", "Etika Profesi")

/** Which state the trial opens in, so every one can be looked at without waiting for it. */
public enum class SampleStart(internal val word: String) {
    FULL("penuh"),
    LOADING("memuat"),

    /** Loading, and a moment later everything is there: to see one give way to the other. */
    ARRIVING("datang"),
    NONE_YET("kosong"),

    /** Nothing made up at all, for the pages that do not read the real sites yet beside those that do. */
    NOTHING("nihil"),
    ALL_CLEAR("beres"),

    /** Everything, with today's class running right now. */
    IN_CLASS("kelas"),

    /** For Hari ini: a day without a class, a holiday, NEOSIA not connected, and the weeks of KRS. */
    FREE("bebas"),
    HOLIDAY("libur"),
    UNCONNECTED("tanpa-neosia"),
    KRS("krs"),

    /** Every name far too long, to see where each one is cut. */
    LONG("panjang"),

    /** For Studi: someone near the end of their studies. */
    TEN("sepuluh"),

    /** For Kamu: SIPAKAMASE asks to sign in again; and a phone that lets no notice and no check through. */
    ENDED("habis"),

    /** SIKOLA itself asks to sign in again, and someone else may be the one who does. */
    SIKOLA_ENDED("sikola-habis"),
    HELD("ditahan"),

    /** Just installed; and the same with a first reading that fails once. */
    NEW("baru"),
    NEW_FAILS("baru-gagal"),
    ;

    public companion object {
        /** From the word given when starting the trial; anything unknown is the usual list. */
        public fun of(word: String?): SampleStart = entries.firstOrNull { it.word == word } ?: FULL
    }
}

private const val MUCH = " untuk kelas gabungan Teknik Sipil dan Perencanaan semester genap bagian kedua"

/** The same name, far too long; a file keeps its ending. */
internal fun String.farTooLong(): String {
    val ending = endingOf(this)
    return if (ending.isEmpty()) this + MUCH else dropLast(ending.length) + MUCH.replace(' ', '-') + ending
}

internal fun SuloTask.farTooLong(): SuloTask = copy(
    name = name.farTooLong(),
    course = if (course == Texts.OWN_COURSE) course else course.farTooLong(),
    files = files.map { it.copy(name = it.name.farTooLong()) },
    handedInFiles = handedInFiles.map { it.copy(name = it.name.farTooLong()) },
    draft = draft.map { it.copy(name = it.name.farTooLong()) },
)

internal fun Course.farTooLong(): Course = copy(
    name = name.farTooLong(),
    lecturer = if (lecturer.isEmpty()) "" else "$lecturer, bersama Dr. Contoh Tiga dan Dr. Contoh Empat",
    slots = slots.map { it.copy(room = "${it.room} Gedung Kuliah Bersama Contoh lantai tiga") },
    materials = materials?.map { week -> week.copy(materials = week.materials.map { it.copy(name = it.name.farTooLong()) }) },
    grades = grades?.let { book -> book.copy(items = book.items.map { it.copy(name = it.name.farTooLong()) }) },
)

internal const val SAMPLE_ARRIVES_MS = 1_600L

/** Made-up tasks. The long tail is there on purpose: scrolling is only judged on a long list. The first course stays out of it, so its page looks as drawn. */
internal fun sampleTasks(now: Long, zone: TimeZone): List<SuloTask> {
    val today = Instant.fromEpochSeconds(now).toLocalDateTime(zone).date
    fun day(days: Int, hour: Int, minute: Int = 0): Long =
        today.plus(days, DateTimeUnit.DAY).atTime(LocalTime(hour, minute)).toInstant(zone).epochSeconds

    val near = listOf(
        SuloTask("a", "Refleksi mingguan", "Etika Profesi", now - 2 * 86_400 - 600, instructions = INSTRUCTIONS),
        SuloTask("b", "Logbook pekan 3", "Praktikum Lapangan", day(0, 23, 30), instructions = INSTRUCTIONS),
        SuloTask("c", "Laporan praktikum aliran pipa", "Mekanika Fluida", day(0, 23, 59), instructions = INSTRUCTIONS, files = listOf(TaskFile("Modul 6 aliran pipa", "PDF", "2,4 MB", isSaved = true)),
            limits = SampleGate.RULES,
            note = "Foto alat masih di HP teman kelompok. Minta sebelum sore.",
            steps = listOf(TaskStep("1", "Olah data debit", done = true), TaskStep("2", "Buat grafik"), TaskStep("3", "Tulis analisis galat"))),
        SuloTask("d", "Kuis pekan 5", "Perencanaan Wilayah", day(1, 23, 59), instructions = INSTRUCTIONS),
        SuloTask("e", "Peta tata guna lahan", "Perencanaan Wilayah", day(2, 17), instructions = INSTRUCTIONS),
        SuloTask("f", "Laporan survei topografi", "Praktikum Lapangan", day(4, 16), instructions = INSTRUCTIONS,
            // Made on SIKOLA itself, not through Sulo.
            draft = listOf(PickedFile("survei-topografi.pdf", 1_992_294))),
        SuloTask("g", "Presentasi kelompok", Texts.OWN_COURSE, day(6, 9), handIn = HandIn.NOWHERE),
        SuloTask("h", "Ringkasan jurnal", "Hidrologi Terapan", null, instructions = INSTRUCTIONS, handIn = HandIn.ON_SIKOLA),
        SuloTask("i", "Logbook pekan 2", "Praktikum Lapangan", now - 7 * 86_400, done = true, handedInAt = now - 8 * 86_400,
            handedInFiles = listOf(TaskFile("logbook-pekan-2.pdf", "PDF", "1,2 MB")), grade = "85,5 / 100"),
        SuloTask("j", "Laporan bilangan Reynolds", "Mekanika Fluida", day(-13, 23, 59), done = true, handedInAt = day(-14, 20),
            handedInFiles = listOf(TaskFile("reynolds.pdf", "PDF", "2,1 MB")), grade = "90 / 100"),
        SuloTask("k", "Kuis tekanan hidrostatis", "Mekanika Fluida", day(-20, 23, 59), done = true, handedInAt = day(-20, 19), handIn = HandIn.ON_SIKOLA, grade = "85 / 100"),
        SuloTask("l", "Tugas sifat fluida", "Mekanika Fluida", day(-48, 23, 59), done = true, tickedAt = day(-49, 21)),
        // Of a course nobody follows any more: only its own page counts them.
        SuloTask("m", "Esai perkenalan", "Orientasi Kampus", day(-90, 12), done = true),
        SuloTask("n", "Kuis tata tertib", "Orientasi Kampus", day(-88, 12), done = true, handIn = HandIn.ON_SIKOLA),
    )
    val tail = (1..EXTRA_ROWS).map { n ->
        SuloTask("x$n", "Latihan soal $n", COURSES[1 + n % (COURSES.size - 1)], day(7 + n / 2, 20), instructions = INSTRUCTIONS)
    }
    return near + tail
}
