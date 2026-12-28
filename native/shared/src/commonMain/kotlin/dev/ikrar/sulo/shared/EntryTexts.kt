package dev.ikrar.sulo.shared

public object EntryTexts {
    public const val SKIP: String = "Lewati"
    public const val NEXT: String = "Lanjut"
    public const val START: String = "Mulai"
    public const val BACK: String = "Kembali"
    public const val CLOSE: String = "Tutup"
    public const val LATER: String = "Nanti saja"
    public const val AGAIN: String = "Coba lagi"
    public const val READING_NEOSIA: String = "Sebentar, Sulo sedang membaca jadwal dan nilaimu."
    public const val NO_PAGE: String = "Halaman ini belum bisa dibuka. Periksa koneksimu."
    public const val GOT_IT: String = "Mengerti"
    public const val CANCEL: String = "Batal"

    // Perkenalan
    public fun pageLabel(index: Int): String = "Halaman ${index + 1} dari 3"
    public const val DEADLINES: String = "Semua tenggat, satu tempat"
    public const val DEADLINES_LINE: String = "Tugas dari semua mata kuliah SIKOLA"
    public val cards: List<EntryCard> = listOf(
        EntryCard("Laporan titrasi", "Kimia Dasar", "Terlambat 1 hari", EntryTone.RED),
        EntryCard("Kuis bab 4", "Mekanika Fluida", "4 jam lagi", EntryTone.ORANGE),
        EntryCard("Tugas regresi linear", "Statistika", "2 hari lagi", EntryTone.BLUE),
    )
    public const val REMINDED: String = "Diingatkan sebelum terlambat"
    public const val REMINDED_LINE: String = "Tenggat, nilai, dan kalender akademik"
    public const val CLOCK_DAY: String = "Jumat, 13 November"
    public const val CLOCK: String = "16.40"
    public val notices: List<EntryNotice> = listOf(
        EntryNotice("Kuis bab 4, 4 jam lagi", "Mekanika Fluida, tenggat 20.40"),
        EntryNotice("Nilai kuis pekan 4 keluar", "Perencanaan Wilayah"),
        EntryNotice("Ujian final mulai 30 November", "Kalender akademik"),
    )
    public fun yours(phone: PhoneKind): String = "Datamu tetap di ${phone.yours}"
    public const val YOURS_LINE: String = "Tanpa server, iklan, atau pelacakan"
    public val kept: List<String> = listOf("Tugas", "Nilai", "Presensi")
    public fun keptHere(phone: PhoneKind): String = "Di ${phone.title} ini"

    // Hubungkan akun
    public const val ACCOUNTS: String = "Hubungkan akunmu"
    public const val ACCOUNTS_LINE: String = "Sekali saja, lalu Sulo yang merangkum"
    public const val SIGN_IN: String = "Masuk"
    public const val OPTIONAL: String = "Opsional"
    public fun gives(account: Account): String = when (account) {
        Account.SIKOLA -> "Tugas, presensi"
        Account.NEOSIA -> "Jadwal, KRS, nilai"
        Account.SIPAKAMASE -> "Kegiatan MKPK"
    }
    public const val OFFICIAL: String = "Kamu masuk di halaman resminya."
    public const val WHY_SAFE: String = "Kenapa aman?"
    public fun safe(phone: PhoneKind): List<Point> = listOf(
        Point(PointIcon.EYE, "Kamu masuk di halaman SIKOLA yang asli. Password hanya disimpan kalau kamu menyalakan masuk otomatis."),
        Point(PointIcon.LOCK, "Sesi SIKOLA disimpan terenkripsi di ${phone.title} ini."),
        Point(PointIcon.SHIELD, "Tidak ada server Sulo, iklan, atau pelacakan."),
    )
    public const val READ_POLICY: String = "Baca kebijakan privasi"
    internal fun note(note: EntryNote): String = when (note) {
        EntryNote.NONE -> ""
        EntryNote.CANCELLED -> "Belum masuk. Coba lagi kapan saja."
        EntryNote.OFFLINE -> "Tidak ada koneksi. Coba lagi nanti."
    }

    // Persetujuan
    public fun consentLine(account: Account): String = when (account) {
        Account.SIPAKAMASE -> "Sulo membaca kegiatan MKPK, SKS yang sudah dikonversi, dan mata kuliah yang lulus."
        else -> "Sulo membaca jadwal kuliah, KRS, dan nilai dari halaman NEOSIA yang kamu buka."
    }
    public fun consentPoints(account: Account, phone: PhoneKind): List<Point> = when (account) {
        Account.SIPAKAMASE -> listOf(
            Point(PointIcon.LOCK, "Kamu masuk di halaman SIPAKAMASE sendiri. Sulo tidak melihat password-mu."),
            Point(
                PointIcon.CLOCK,
                if (phone.android) "Selama ada yang ditunggu, Sulo membuka satu halaman paling sering tiap 3 jam."
                else "Selama ada yang ditunggu, Sulo membuka satu halaman paling sering tiap 3 jam, kalau ${phone.title} memberi waktu.",
            ),
            Point(PointIcon.SHIELD, "Bisa diputuskan kapan saja, dan datanya langsung terhapus."),
        )
        else -> listOf(
            Point(PointIcon.SHIELD, "Sulo hanya membaca dan tidak mengubah apa pun di NEOSIA."),
            Point(PointIcon.LOCK, "NIK, alamat, dan nominal pembayaran tidak disimpan. Password hanya kalau kamu menyalakan masuk otomatis."),
            Point(PointIcon.EYE, "Nilai tersembunyi sampai kamu menampilkannya."),
        )
    }
    public fun signInAt(account: Account): String = "Masuk di ${account.title}"

    // Halaman resmi
    public fun address(account: Account): String = when (account) {
        Account.SIKOLA -> "sikola-v2.unhas.ac.id"
        Account.NEOSIA -> "neosia.unhas.ac.id"
        Account.SIPAKAMASE -> "sipakamase.unhas.ac.id"
    }
    public fun officialPage(account: Account): String = "Halaman ${account.title} yang asli"
    public const val SAMPLE_PAGE: String = "Di percobaan ini halamannya tidak dibuka."
    public const val SAMPLE_SIGN_IN: String = "Anggap sudah masuk"
    public const val SAMPLE_OTHER: String = "Anggap masuk dengan akun lain"

    // Menyiapkan
    public const val PREPARING: String = "Menyiapkan Sulo"
    public const val PREPARING_LINE: String = "Sulo sedang membaca datamu dari SIKOLA"
    public const val FAILED: String = "Datanya belum berhasil diambil"
    public const val FAILED_LINE: String = "Koneksinya mungkin terputus. Kamu tidak perlu masuk lagi."
    public const val WITHOUT_DATA: String = "Lanjut tanpa data"
    internal const val PART_NOW = "Sedang dibaca"
    internal const val PART_LATER = "Berikutnya"

    // Pilih mata kuliah
    public const val COURSES: String = "Pantau yang mana?"
    /** Between two semesters SIKOLA has none that is running. */
    internal fun coursesLine(isAnyRunning: Boolean) = if (isAnyRunning) "Yang sedang berjalan sudah dipilih" else "Pilih yang mau dipantau"
    public const val OLDER: String = "Semester sebelumnya"
    internal fun withCourses(count: Int) = if (count == 0) "Pilih paling sedikit satu" else "Lanjut dengan $count mata kuliah"

    // Nama panggilan
    public const val NICKNAME: String = "Mau dipanggil apa?"
    public fun nicknameLine(phone: PhoneKind): String = "Boleh dilewati. Hanya disimpan di ${phone.title} ini."

    // Ukuran teks
    public const val LETTERS: String = "Tulisannya sudah pas?"
    public const val LETTERS_LINE: String = "Bisa diubah lagi kapan saja"

    // Pengingat
    public const val REMINDERS: String = "Mau diingatkan?"
    public const val REMINDERS_LINE: String = "Contohnya akan tampil seperti ini"
    public val example: EntryNotice = EntryNotice("Laporan aliran pipa, 3 jam lagi", "Mekanika Fluida, tenggat 20.40")
    public const val BEFORE: String = "Ingatkan sebelum tenggat"
    public const val ALLOW: String = "Izinkan pengingat"

    // Semua siap
    internal fun ready(name: String) = if (name.isEmpty()) "Semua siap" else "Semua siap, $name"
    public const val OPEN_SULO: String = "Buka Sulo"
    internal const val NOTHING_OPEN = "Tidak ada tugas yang menunggu"
    internal const val NO_DATA = "Data SIKOLA belum terbaca"
    internal const val NO_DATA_LINE = "Sulo mencoba lagi saat dibuka"

    // Akun berbeda
    public const val OTHER: String = "Ini akun yang berbeda"
    public fun otherLine(phone: PhoneKind): String = "Kalau memakai akun ini, data akun sebelumnya di ${phone.title} ini dihapus."
    public const val USE_OTHER: String = "Pakai akun ini"

    // Kunci
    public const val LOCKED: String = "Sulo terkunci"
    public fun openWith(way: LockWay, phone: PhoneKind): String = when (way) {
        LockWay.ANDROID -> "Buka dengan sidik jari atau kunci layar ${phone.yours}"
        LockWay.FACE_ID -> "Buka dengan Face ID atau kode sandi"
        LockWay.TOUCH_ID -> "Buka dengan Touch ID atau kode sandi"
        LockWay.PASSCODE -> "Buka dengan kode sandi"
    }
    public fun lockGone(phone: PhoneKind): String = "Kunci layar ${phone.title} mati"
    public fun lockGoneLine(phone: PhoneKind): String = "Pasang lagi kunci layarnya, atau keluar dan hapus data Sulo di ${phone.title} ini."
    public const val OPEN_SETTINGS: String = "Buka pengaturan"
    public fun lockFirst(phone: PhoneKind): String = "Pasang kunci layar di ${phone.yours} dulu"
    public const val OFFER: String = "Mau kunci Sulo juga?"
    public fun offerLine(phone: PhoneKind): String = "Nilai dan KRS-mu sekarang selalu ada di ${phone.title} ini."
    public const val OFFER_ON: String = "Nyalakan kunci"
}
