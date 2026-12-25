package dev.ikrar.sulo.shared

public object TodayTexts {
    public const val UNFINISHED: String = "Belum selesai"
    public const val NEEDS: String = "Perlu diurus"
    public const val STUDY: String = "Studimu"
    public const val SEMESTER: String = "Semester ini"
    public const val DAYS: String = "7 hari ke depan"
    public const val NEWS: String = "Kabar baru"
    public const val ALL: String = "Lihat semua"
    public const val KRS: String = "Kesiapan KRS"
    public const val DATES: String = "Tanggal penting"
    public const val KRS_NOTE: String = "Dari NEOSIA. Pastikan lagi ke dosen PA atau KPS."
    public const val EMPTY_TITLE: String = "Belum ada tugas"
    public const val EMPTY_HINT: String = "Tugas dari SIKOLA muncul di sini."
    public const val DEADLINE: String = "Tenggat"
    public const val CLASS: String = "Kelas"
    public const val HIDDEN: String = "Disembunyikan"
    public const val SHOW: String = "Tampilkan IPK dan MKPK"
    public const val HIDE: String = "Sembunyikan IPK dan MKPK"
    public const val BELL: String = "Kabar terbaru"
    public const val BELL_NEW: String = "Kabar terbaru, ada yang baru"

    private val WORDS = listOf("nol", "satu", "dua", "tiga", "empat", "lima", "enam", "tujuh", "delapan", "sembilan", "sepuluh")

    /** "dua"; from eleven on in digits. */
    internal fun word(n: Int): String = WORDS.getOrNull(n) ?: n.toString()

    /** "2 kelas, 1 tenggat"; what there is none of is left out. */
    internal fun count(classes: Int, deadlines: Int): String =
        listOfNotNull("$classes kelas".takeIf { classes > 0 }, "$deadlines tenggat".takeIf { deadlines > 0 }).joinToString(", ")

    /** "52 menit", "1 jam 55 menit", "3 jam". Beyond three hours the minutes say nothing any more. */
    internal fun left(seconds: Long): String {
        val minutes = maxOf(1L, seconds / 60)
        val (hours, rest) = minutes / 60 to minutes % 60
        return when {
            hours == 0L -> "$rest menit"
            hours >= 3 || rest == 0L -> "$hours jam"
            else -> "$hours jam $rest menit"
        }
    }
}
