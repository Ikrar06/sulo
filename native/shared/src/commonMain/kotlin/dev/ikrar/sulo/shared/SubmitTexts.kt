package dev.ikrar.sulo.shared

/** The words of handing in, for both phones. */
public object SubmitTexts {
    public const val CHANGE: String = "Ganti"
    public const val ADD: String = "Tambah file"
    public const val SENT: String = "Sudah diunggah"
    public const val SEND: String = "Kirim ke SIKOLA"
    internal const val SEND_NOW = "Kirim sekarang"
    internal const val LATER = "Nanti saja"
    internal const val SAVE_DRAFT = "Simpan draf dulu"
    internal const val KEEPING = "Menyimpan draf"
    private const val TWO_NAMES = 56
    internal const val MAKING_SURE = "Memastikan sudah terkumpul"
    public const val RENAME: String = "Ganti nama"
    internal const val USE_NAME = "Pakai nama ini"
    internal const val NAME_HINT = "Nama file aslinya tetap sama."
    public const val CHECKING: String = "Memeriksa tugas"
    public const val SENDING: String = "Mengirim ke SIKOLA"
    internal const val SAVING = "Menyimpan di SIKOLA"
    public const val STAY: String = "Biarkan Sulo tetap terbuka sampai selesai, ya."
    public const val CHECK: String = "Cek di SIKOLA"
    public const val OTHER_FILE: String = "Pilih file lain"
    public const val FILE_AGAIN: String = "Pilih filenya lagi"
    public const val SEND_AGAIN: String = "Kirim lagi"
    public const val TRY_AGAIN: String = "Coba lagi"
    public const val DONE: String = "Terkumpul"
    public const val SEE: String = "Lihat di SIKOLA"
    public const val NEXT: String = "Tugas berikutnya"

    /** Becomes "Kembali ke Hari ini" once that page is there. */
    public const val HOME: String = "Kembali ke Tugas"
    public const val NO_PICKER: String = "Pemilih file"

    internal const val LATE = "Lewat tenggat, bisa tercatat terlambat"
    internal const val FITS = "Sesuai batas dari dosen"
    internal const val MAY_LOCK = "Pastikan filenya benar, mungkin tidak bisa diubah lagi"
    internal const val SIGN_IN = "Masuk ke SIKOLA"
    internal const val GRADED =
        "Sudah dinilai, nanti menunggu dinilai ulang"

    internal fun received(clock: String) = "SIKOLA menerimanya pukul $clock"

    public fun remove(file: TaskFile): String = "Hapus ${file.name} dari daftar"

    public fun rename(file: TaskFile): String = "Ganti nama ${file.name}"

    /** Under the field while a name is being typed: what is wrong with it, or what it changes. */
    internal fun nameHint(problem: SubmitProblem?): String = when (problem) {
        SubmitProblem.BAD_NAME -> "Tanda seperti / : * ? tidak bisa dipakai."
        SubmitProblem.SAME_NAME -> "Nama ini sudah dipakai file lain."
        else -> NAME_HINT
    }

    internal fun confirm(count: Int, saved: Boolean = false) = when {
        saved -> "Kirim draf ini?"
        count > 1 -> "Kumpulkan $count file ini?"
        else -> "Kumpulkan file ini?"
    }

    internal fun without(count: Int) = if (count > 1) "Lanjut tanpa $count file ini" else "Lanjut tanpa file ini"

    /** Which one is on its way now; once all have been uploaded the form is saved, and then SIKOLA is asked how it stands. */
    internal fun progress(uploaded: Int, count: Int, saved: Boolean, keeping: Boolean) = when {
        saved -> if (keeping) KEEPING else MAKING_SURE
        count == 1 -> if (keeping) KEEPING else SENDING
        uploaded < count -> "Mengirim file ${uploaded + 1} dari $count"
        else -> SAVING
    }

    /** "a.pdf dan b.pdf", "a.pdf dan 4 lagi": short enough that the number is never cut off, and it stays on one line. */
    internal fun names(names: List<String>): String = when {
        // Two long ones would be cut into what reads as a single name.
        names.size < 2 || names.size == 2 && names.sumOf { it.length } <= TWO_NAMES -> names.joinToString(" dan ")
        else -> "${names[0]} dan\u00a0${names.size - 1}\u00a0lagi"
    }

    /** [count]: how many files it is about; [wanted]: a draft is what the student asked for. */
    internal fun title(problem: SubmitProblem, count: Int, wanted: Boolean = false): String = when (problem) {
        SubmitProblem.DRAFT -> if (wanted) "Tersimpan sebagai draf" else "Masih draf, belum terkirim"
        SubmitProblem.DRAFT_ELSEWHERE -> "Masih draf, belum terkirim"
        SubmitProblem.HANDED_IN -> "Tugas ini sudah terkumpul"
        SubmitProblem.UNCONFIRMED -> if (count > 1) "Filenya sudah ada di SIKOLA" else "File ini sudah ada di SIKOLA"
        SubmitProblem.SIGN_IN -> "Masuk ke SIKOLA dulu, ya"
        SubmitProblem.UNREADABLE -> "${these(count)} belum bisa dibuka"
        SubmitProblem.EMPTY -> "${these(count)} kosong"
        SubmitProblem.BAD_NAME -> if (count > 1) "Nama $count file perlu diganti" else "Nama filenya perlu diganti"
        SubmitProblem.SAME_NAME -> "Ada nama file yang sama"
        SubmitProblem.OVER_SULO, SubmitProblem.TOO_BIG -> "${these(count)} terlalu besar"
        SubmitProblem.WRONG_TYPE -> if (count > 1) "Jenis $count file tidak diterima" else "Jenis filenya tidak diterima"
        SubmitProblem.FULL -> "Tugas ini sudah penuh"
        SubmitProblem.TOO_MANY -> "Filenya terlalu banyak"
        SubmitProblem.EXISTS -> "Sudah ada file dengan nama ini"
        SubmitProblem.NOT_SAVED -> "SIKOLA belum menyimpannya"
        SubmitProblem.CLOSED -> "Tugas ini sudah ditutup"
        SubmitProblem.UNSUPPORTED -> "Tugas ini dikumpulkan di SIKOLA"
        SubmitProblem.FAILED -> "Belum terkirim"
        SubmitProblem.GONE -> "File ini tidak ada lagi di SIKOLA"
        SubmitProblem.CUT_OFF -> "Belum pasti terkirim"
    }

    private fun these(count: Int) = if (count > 1) "$count file ini" else "File ini"

    /** [count]: how many files were chosen; none when an earlier send is told about. */
    internal fun hint(problem: SubmitProblem, rules: FormRules, count: Int, saved: Boolean = false): String = when (problem) {
        SubmitProblem.DRAFT -> "Belum terkumpul sampai kamu mengirimnya."
        SubmitProblem.DRAFT_ELSEWHERE -> "Mungkin menunggu anggota kelompokmu. Cek di SIKOLA, ya."
        SubmitProblem.UNCONFIRMED -> "Sulo belum bisa memastikan sudah terkumpul."
        SubmitProblem.SIGN_IN -> "Belum ada yang terkirim. Setelah masuk, coba lagi."
        SubmitProblem.HANDED_IN -> "Yang sudah dikirim tidak bisa diubah lagi."
        SubmitProblem.UNREADABLE -> "Kalau filenya ada di Drive, unduh dulu, lalu pilih lagi."
        SubmitProblem.EMPTY -> "Coba buka dulu filenya, atau pilih file lain."
        SubmitProblem.BAD_NAME -> "Terlalu panjang, atau ada tanda seperti / : * ?"
        SubmitProblem.SAME_NAME -> "Ganti namanya dulu, atau lanjut tanpa yang kembar."
        SubmitProblem.OVER_SULO -> "Di atas ${sizeLabel(SULO_MAX_BYTES)}, kumpulkan lewat SIKOLA, ya."
        SubmitProblem.TOO_BIG ->
            "Paling besar ${sizeLabel(rules.maxBytes ?: 0)} untuk tugas ini."
        SubmitProblem.WRONG_TYPE -> "Tugas ini hanya menerima ${kinds(rules.accepted)}."
        SubmitProblem.FULL -> "Hapus file lama di SIKOLA kalau mau mengganti."
        SubmitProblem.TOO_MANY ->
            if (rules.maxFiles - rules.fileCount > SULO_MAX_FILES) "Sekali kirim paling banyak $SULO_MAX_FILES file. Sisanya bisa menyusul."
            else "Tugas ini masih bisa menerima ${roomIn(rules)} file."
        SubmitProblem.EXISTS -> "Ganti dulu namanya, lalu kirim lagi."
        SubmitProblem.NOT_SAVED -> "Pastikan dulu filenya di SIKOLA, ya."
        SubmitProblem.GONE -> "Daftar filenya sudah berubah. Cek dulu di SIKOLA, ya."
        SubmitProblem.CLOSED ->
            "Filemu belum terkirim. Coba hubungi dosenmu."
        SubmitProblem.UNSUPPORTED -> "Ada isian yang belum bisa diisi dari Sulo."
        SubmitProblem.FAILED ->
            if (saved) "Koneksinya bermasalah. Filemu masih aman sebagai draf."
            else if (count > 1) "Koneksinya terputus. Belum ada file yang terkumpul, jadi aman dicoba lagi."
            else "Koneksinya bermasalah sebelum file dikirim."
        SubmitProblem.CUT_OFF ->
            if (count > 0) {
                "Koneksinya terputus. Cek dulu di SIKOLA supaya tidak terkirim dua kali."
            } else {
                "Kiriman tadi terputus. Cek dulu di SIKOLA supaya tidak terkirim dua kali."
            }
    }

    /** "sampai 3 file PDF atau Word, paling besar 10 MB per file" */
    internal fun limits(rules: FormRules): String {
        val count = when (rules.maxFiles) {
            1 -> "satu file"
            Int.MAX_VALUE -> "file"
            else -> "sampai ${rules.maxFiles} file"
        }
        val what = if (rules.accepted.isEmpty()) "jenis apa saja" else kinds(rules.accepted, "atau")
        val own = rules.maxBytes != null && rules.maxBytes <= SULO_MAX_BYTES
        val size = sizeLabel(if (own) rules.maxBytes else SULO_MAX_BYTES)
        val each = if (rules.maxFiles == 1) "" else " per file"
        return "$count $what, paling besar $size$each${if (own) "" else " lewat Sulo"}"
    }

    /** Beside "Tambah file". */
    internal fun room(rules: FormRules, chosen: Int): String =
        if (rules.maxFiles == Int.MAX_VALUE) "" else "Masih bisa ${rules.maxFiles - rules.fileCount - chosen} lagi"

    private const val MOST_KINDS = 4

    /** Those everybody knows are named first, whatever order the form has them in. */
    private val KNOWN = listOf("PDF", "Word", "PowerPoint", "Excel", "JPG", "PNG", "ZIP")

    /** "PDF dan Word", from ".pdf", ".doc", ".docx". */
    internal fun kinds(accepted: List<String>, and: String = "dan"): String {
        val names = accepted.map(::kind).distinct().sortedBy { name -> KNOWN.indexOf(name).let { if (it < 0) KNOWN.size else it } }
        val shown = if (names.size > MOST_KINDS) names.take(MOST_KINDS - 1) + "beberapa jenis lain" else names
        return when (shown.size) {
            1 -> shown.single()
            2 -> "${shown[0]} $and ${shown[1]}"
            else -> "${shown.dropLast(1).joinToString(", ")}, $and ${shown.last()}"
        }
    }

    private fun kind(extension: String): String = when (extension) {
        ".doc", ".docx" -> "Word"
        ".xls", ".xlsx" -> "Excel"
        ".ppt", ".pptx" -> "PowerPoint"
        ".jpg", ".jpeg" -> "JPG"
        else -> extension.drop(1).uppercase()
    }
}
