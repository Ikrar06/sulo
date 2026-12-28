package dev.ikrar.sulo.shared

/** Words of the Kuliah tab and the course page, for both phones. */
public object CourseTexts {
    public fun tab(tab: CourseTab): String = when (tab) {
        CourseTab.MATERIALS -> "Materi"
        CourseTab.TASKS -> "Tugas"
        CourseTab.ATTENDANCE -> ATTENDANCE
        CourseTab.GRADES -> "Nilai"
    }

    /** The large words when a tab has nothing to show. */
    public fun emptyTitle(tab: CourseTab, shows: PartShows): String = when {
        shows == PartShows.OFF -> "Materi sedang dimatikan"
        shows == PartShows.FAILED -> "${tab(tab)} belum terbaca"
        tab == CourseTab.MATERIALS -> "Belum ada materi"
        tab == CourseTab.TASKS -> "Belum ada tugas"
        tab == CourseTab.ATTENDANCE -> "Belum ada presensi"
        else -> "Belum ada nilai"
    }

    public fun emptyHint(tab: CourseTab, shows: PartShows): String = when {
        shows == PartShows.OFF -> "Sementara ini, buka materinya lewat SIKOLA, ya."
        shows == PartShows.FAILED -> "SIKOLA belum menjawab."
        tab == CourseTab.MATERIALS -> "Muncul setelah dosen mengunggahnya."
        tab == CourseTab.TASKS -> "Muncul setelah dosen membuatnya."
        tab == CourseTab.ATTENDANCE -> "Muncul setelah dosen membuka presensi."
        else -> "Muncul setelah dosen mengisinya."
    }

    public fun noneHint(canChoose: Boolean): String =
        if (canChoose) "Pilih yang ingin kamu pantau."
        else "Muncul setelah Sulo membacanya dari SIKOLA."

    public fun color(color: CourseColor?): String = when (color) {
        null -> "Otomatis"
        CourseColor.ORANGE -> "Oranye"
        CourseColor.YELLOW -> "Kuning"
        CourseColor.GREEN -> "Hijau"
        CourseColor.TEAL -> "Toska"
        CourseColor.BLUE -> "Biru"
        CourseColor.PURPLE -> "Ungu"
        CourseColor.PINK -> "Merah muda"
        CourseColor.RED -> "Merah"
    }

    /** The words of a file's button; empty when there is a mark instead. */
    public fun button(end: FileEnd): String = when (end) {
        FileEnd.SAVE, FileEnd.WAIT -> Texts.SAVE
        FileEnd.CANCEL -> Texts.CANCEL
        FileEnd.SAVED -> SAVED
        FileEnd.OPEN_PAGE -> ""
    }

    internal fun kind(kind: FileKind): String = when (kind) {
        FileKind.PDF -> "PDF"
        FileKind.SLIDES -> "Presentasi"
        FileKind.SPREADSHEET -> "Lembar kerja"
        FileKind.DOCUMENT -> "Dokumen"
        FileKind.PICTURE -> "Gambar"
        FileKind.OTHER -> "File"
        FileKind.LINK -> "Tautan"
        FileKind.QUIZ -> "Kuis"
    }

    internal fun status(status: MeetingStatus): String = when (status) {
        MeetingStatus.PRESENT -> "Hadir"
        MeetingStatus.LATE -> "Terlambat"
        MeetingStatus.EXCUSED -> "Izin"
        MeetingStatus.ABSENT -> "Tidak hadir"
        MeetingStatus.UNKNOWN -> "Lainnya"
        MeetingStatus.NOT_YET -> "Belum tercatat"
    }

    /** "2 terlambat" */
    internal fun counted(status: MeetingStatus): String = status(status).lowercase()

    public const val TITLE: String = "Kuliah"
    public const val SEMESTER: String = "Semester ini"
    public const val PERCENT_NOTE: String = "Presensi, %"
    public const val SCAN: String = "Pindai QR"
    public const val CODE: String = "Masukkan kode"
    public const val FRESH: String = "Baru"
    public const val STUDY: String = "Nilai dan studi"
    public const val STUDY_HINT: String = "IPK, SKS, dan progres MKPK"
    public const val NONE_TITLE: String = "Belum ada mata kuliah"
    public const val CHOOSE: String = "Pilih mata kuliah"
    public const val OTHERS: String = "Tidak dipantau"
    public const val OTHERS_HINT: String =
        "Tugas dan kabarnya tidak muncul di Sulo."
    public const val ATTENDANCE: String = "Presensi"
    public const val MEETINGS: String = "Pertemuan"
    public const val AHEAD: String = "Akan datang"
    public const val TASKS_OPEN: String = "Belum selesai"
    public const val TASKS_DONE: String = "Selesai"
    public const val GRADED: String = "Dinilai"
    public const val GRADES: String = "Tugas dan ujian"
    public const val GRADES_HIDDEN: String = "Nilai disembunyikan"
    public const val GRADES_SHOWN: String = "Nilai ditampilkan"
    public const val GRADES_SHOW: String = "Tampilkan"
    public const val NOT_GRADED: String = "Belum dinilai"
    public const val SAVED: String = "Tersimpan"
    public const val SAVING: String = "Sedang disimpan"
    public const val NOT_SAVED: String = "Filenya belum tersimpan. Coba lagi, ya."
    public const val NOT_OPENED: String = "Belum ada aplikasi untuk membuka file ini."
    public const val SAVE_ANYWAY: String = "Tetap simpan"
    public const val LARGE_HINT: String = "Lebih hemat kalau pakai Wi-Fi."
    public const val NOT_REFRESHED: String = "Belum bisa diperbarui. Coba lagi, ya."
    public const val SETTINGS: String = "Atur mata kuliah"
    public const val NICKNAME: String = "Nama panggilan"
    public const val COLOR: String = "Warna"
    public const val COLOR_AUTO: String = "Auto"
    public const val FOLLOW: String = "Pantau mata kuliah ini"
    public const val FOLLOW_HINT: String = "Tugas, kabar, dan presensinya ikut tampil"
    public const val FINISHED: String = "Selesai"
    public const val LOADING: String = "Memuat mata kuliah"
    public const val LOADING_PART: String = "Memuat isi mata kuliah"
}
