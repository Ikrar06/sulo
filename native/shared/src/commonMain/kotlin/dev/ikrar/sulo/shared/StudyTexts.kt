package dev.ikrar.sulo.shared

import kotlin.math.roundToInt

import kotlin.math.abs

/** Words of "Studi dan nilai", for both phones. */
public object StudyTexts {
    public const val TITLE: String = "Nilai dan studi"
    public const val GPA: String = "IPK"
    public const val SHOW: String = "Tampilkan nilai"
    public const val HIDE: String = "Sembunyikan nilai"
    public const val CHART: String = "IPK per semester"
    public const val COVERED_TITLE: String = "Nilaimu disembunyikan"
    public const val COVERED_HINT: String = "Jadi aman dibuka di dekat orang lain."
    public const val SEMESTER_SHORT: String = "Smt"
    public const val AVERAGE: String = "IPS"
    public const val MKPK: String = "Progres MKPK"
    public const val CREDITS: String = "SKS"
    public const val OFFERED: String = "Ditawarkan prodimu"
    public const val ADVISER: String = "Dosen PA"
    public const val TOOLS: String = "Alat bantu"
    public const val SIMULATION: String = "Simulasi IPK"
    public const val SIMULATION_HINT: String = "Coba nilai semester ini, hanya perkiraan"
    public const val IMPROVABLE: String = "Bisa diperbaiki"
    public const val IMPROVABLE_HINT: String = "Mata kuliah dengan nilai C ke bawah"
    public const val IMPROVABLE_NONE: String = "Tidak ada nilai C ke bawah."
    public const val IMPROVABLE_NOTE: String = "Soal mengulang, tanyakan ke dosen PA."
    public const val UPDATE: String = "Perbarui di NEOSIA"
    public const val NONE_TITLE: String = "Nilaimu belum masuk"
    public const val NONE_HINT: String = "Buka Kartu Hasil Studi di NEOSIA sekali, lalu IPK dan SKS-mu muncul di sini."
    public const val OPEN_NEOSIA: String = "Buka NEOSIA"
    public const val LOADING: String = "Memuat nilai"
    public const val LOOSE: String = "Tanpa semester"
    public const val CLOSE: String = "Tutup"

    public const val SIMULATED: String = "IPK simulasi"
    public const val ESTIMATE: String = "Perkiraan IPK"
    public const val THIS_SEMESTER: String = "Mata kuliah semester ini"
    public const val CHOOSE: String = "Pilih"
    public const val ADD: String = "Tambah mata kuliah"
    public const val USE: String = "Pakai nilai ini"
    public const val REMOVE: String = "Hapus dari simulasi"
    public const val RESET: String = "Mulai ulang"
    public const val NAME: String = "Nama mata kuliah"
    public const val HOW_MANY: String = "Jumlah SKS"
    public const val ADD_THIS: String = "Tambah"
    public const val REPEAT: String = "Atau coba mengulang"
    public const val NAMELESS: String = "Mata kuliah lain"

    /** As the picker offers them. */
    public val letters: List<String> = LETTERS.keys.toList()
    public val creditChoices: List<Int> = (1..6).toList()

    internal const val HIDDEN = "disembunyikan"
    internal const val CHART_NOTE = "Garis ini dihitung Sulo, bisa sedikit berbeda dari NEOSIA."

    public fun choose(course: SimulatedCourse): String = "Nilai ${course.name}, ${course.letter?.let(::spoken) ?: "belum dipilih"}"

    /** "A-" would be read out as "A". */
    public fun spoken(letter: String): String = letter.replace("-", " minus").replace("+", " plus")

    internal fun source(neosia: Boolean, sipakamase: Boolean): String {
        val from = listOfNotNull("NEOSIA".takeIf { neosia }, "SIPAKAMASE".takeIf { sipakamase }).joinToString(" dan ")
        return "Dari $from. Pastikan lagi ke dosen PA atau prodimu."
    }

    /** It names its source, its age and whom to ask, as every number that could mislead someone does. */
    internal fun simulationNote(date: String): String = "Perkiraan dari data NEOSIA $date dan tidak disimpan. Bobot nilainya belum pasti, jadi konfirmasi ke PA atau KPS."

    internal fun change(now: Int?, simulated: Int?): String = when {
        simulated == null -> "Pilih nilai untuk mulai"
        now == null -> ""
        simulated == now -> "Sama dengan IPK sekarang"
        else -> "${if (simulated > now) "Naik" else "Turun"} ${gradeLabel(abs(simulated - now))} dari IPK sekarang"
    }
}

/** 2.0 as "2", 1.75 as "1,75": SIPAKAMASE counts in parts of a credit. */
internal fun creditLabel(credits: Double): String {
    val hundredths = (credits * 100).roundToInt()
    val rest = (hundredths % 100).toString().padStart(2, '0').trimEnd('0')
    return "${hundredths / 100}" + if (rest.isEmpty()) "" else ",$rest"
}
