package dev.ikrar.sulo.shared

/** One line with an icon in a sheet that explains. */
public enum class PointIcon { REFRESH, LOCK, CLOCK, BELL, SHIELD, EYE }

public data class Point(val icon: PointIcon, val text: String)

/** One thing that is new, with the picture it has elsewhere. */
public data class NewThing(val icon: TodayIcon, val title: String, val line: String)

public object YouTexts {
    public const val YOU: String = "Kamu"
    public const val EDIT: String = "Ubah profil"
    public const val ACCOUNTS: String = "Akun terhubung"
    public const val CONNECTED: String = "Terhubung"
    public const val NOT_CONNECTED: String = "Belum terhubung"
    public const val ENDED: String = "Sesinya sudah habis"
    public const val CONNECT: String = "Hubungkan"
    public const val REFRESH: String = "Perbarui"
    public const val SIGN_IN_AGAIN: String = "Masuk lagi"
    public const val LOOK: String = "Tampilan"
    public const val TEXT_SIZE: String = "Ukuran teks"
    public const val LANGUAGE: String = "Bahasa"
    public const val SETTINGS: String = "Pengaturan"
    public const val REMINDERS: String = "Pengingat dan notifikasi"
    public const val REMINDERS_TITLE: String = "Pengingat"
    public const val LOCK: String = "Kunci dan privasi"
    public const val SEND: String = "Kirim ke SIKOLA"
    public const val SEND_LINE: String = "Pengumpulan, presensi, tanda selesai"
    public const val CAMPUS: String = "Kalender akademik"
    public const val CAMPUS_LINE: String = "Pengingat tanggal kampus"
    public const val MORE: String = "Lainnya"
    public const val MORE_LINE: String = "Tenggat, gerakan, suara, dan materi"
    public const val HELP_SECTION: String = "Bantuan"
    public const val HELP: String = "Cara pakai dan tanya jawab"
    public const val FEEDBACK: String = "Kirim masukan"
    public const val ABOUT: String = "Tentang Sulo"
    public const val LEAVE: String = "Keluar dari Sulo"
    public const val UNOFFICIAL: String = "Bukan aplikasi resmi Unhas"
    public const val CANCEL: String = "Batal"
    public const val SAVE: String = "Simpan"
    public const val DONE: String = "Selesai"
    public const val GOT_IT: String = "Mengerti"
    public const val LATER: String = "Nanti saja"
    public const val TURN_ON: String = "Nyalakan"
    public const val OPEN: String = "Buka"
    public const val CLOSE: String = "Tutup"

    // Ubah profil
    public const val NAME: String = "Nama panggilan"
    public const val YEAR: String = "Angkatan"
    public const val NO_YEAR: String = "Belum diisi"
    public const val PROFILE_HINT: String = "Angkatan menentukan aturan MKPK-mu."

    // Ukuran teks
    public const val SAMPLE_TITLE: String = "Laporan aliran pipa"
    public const val SAMPLE_LINE: String = "Mekanika Fluida, besok pukul 23.59"
    public fun sizeHint(size: TextSize): String = if (size == TextSize.USUAL) "Mengikuti ukuran teks perangkat" else ""

    // Pengingat
    public const val NOTICES_OFF: String = "Notifikasi Sulo mati"
    public const val NOTICES_OFF_LINE: String = "Pengingat belum bisa muncul"
    public const val REMIND_ME: String = "Ingatkan aku soal tenggat"
    public const val WHEN: String = "Kapan diingatkan"
    public const val NEWS: String = "Kabar baru dari SIKOLA"
    public const val WATCH: String = "Pantau tugas baru"
    public const val KINDS: String = "Jenis kabar"
    public const val TIMES: String = "Waktu"
    public const val MORNING: String = "Ringkasan pagi"
    public const val MORNING_AT: String = "Jam ringkasan"
    public const val MORNING_HINT: String = "Pengingat yang ditunda juga datang jam ini."
    public const val QUIET: String = "Jam tenang"
    public const val FROM: String = "Mulai"
    public const val UNTIL: String = "Sampai"
    public const val AT_NIGHT: String = "Tetap ingatkan di jam tenang"
    public const val AT_NIGHT_LINE: String = "Hanya pengingat terakhir"
    /** iPhone only. */
    public const val CLASS_LIVE: String = "Kelas di layar kunci"
    public const val CLASS_LIVE_LINE: String = "Hitung mundur saat kelas berlangsung"
    public const val SOUND: String = "Suara notifikasi"

    public fun watchLine(phone: PhoneKind): String = when (phone) {
        PhoneKind.ANDROID, PhoneKind.ANDROID_WIDE -> "Tiap 15 menit, kadang lebih lama"
        PhoneKind.IPHONE, PhoneKind.IPAD -> "${phone.title} yang menentukan kapan Sulo mengecek"
    }

    public fun watchPoints(phone: PhoneKind): List<Point> = listOf(
        when (phone) {
            PhoneKind.ANDROID, PhoneKind.ANDROID_WIDE -> Point(PointIcon.REFRESH, "Sekitar 15 menit sekali, dan lebih jarang di malam hari.")
            PhoneKind.IPHONE, PhoneKind.IPAD -> Point(PointIcon.REFRESH, "Makin sering Sulo kamu buka, makin sering ${phone.title} mengizinkannya.")
        },
        Point(PointIcon.LOCK, "Sesimu di SIKOLA ikut tetap aktif."),
        Point(PointIcon.CLOCK, "Berhenti sendiri kalau Sulo tidak dibuka 14 hari."),
        when (phone) {
            PhoneKind.ANDROID, PhoneKind.ANDROID_WIDE -> Point(PointIcon.BELL, "Kalau kabarnya sering telat, izinkan Sulo berjalan di latar belakang.")
            PhoneKind.IPHONE, PhoneKind.IPAD -> Point(PointIcon.BELL, "Kalau Sulo digeser dari daftar aplikasi, pengecekan berhenti sampai dibuka lagi.")
        },
    )

    /** On Hari ini, only while the phone really holds the checks back. */
    public fun heldTitle(phone: PhoneKind): String = when (phone) {
        PhoneKind.ANDROID, PhoneKind.ANDROID_WIDE -> "${phone.yours.replaceFirstChar(Char::uppercase)} menahan pengecekan Sulo"
        PhoneKind.IPHONE, PhoneKind.IPAD -> "Penyegaran di latar belakang mati"
    }
    public const val HELD_LINE: String = "Kabar baru bisa terlambat"
    public fun heldButton(phone: PhoneKind): String = if (phone.android) "Izinkan" else OPEN

    // Kunci dan privasi
    public const val APP_LOCK: String = "Kunci aplikasi"
    public fun lockLine(way: LockWay): String = when (way) {
        LockWay.ANDROID -> "Pakai sidik jari atau kunci layar"
        LockWay.FACE_ID -> "Face ID atau kode sandi saat Sulo dibuka"
        LockWay.TOUCH_ID -> "Touch ID atau kode sandi saat Sulo dibuka"
        LockWay.PASSCODE -> "Kode sandi saat Sulo dibuka"
    }
    public const val SHOW_GRADES: String = "Tampilkan nilai dan IPK"
    public const val SHOW_GRADES_LINE: String = "Kalau mati, muncul saat diketuk"
    public const val PRIVACY_MODE: String = "Mode privasi"
    public const val PRIVACY_MODE_LINE: String = "Samarkan nama, nilai, presensi"
    public const val DATA_HERE: String = "Data di perangkat ini"
    public const val POLICY: String = "Kebijakan privasi"
    public const val LEAVE_AND_ERASE: String = "Keluar dan hapus data"

    // Kirim ke SIKOLA
    public const val SEND_INTRO: String = "Sulo hanya mengirim saat kamu mengetuknya."
    public const val TICKS: String = "Centang selesai buatanmu"
    public const val TICKS_LINE: String = "Dosen bisa melihat tandanya saja"
    public const val OWN: String = "Tugas sendiri ke kalender SIKOLA"
    public const val OWN_LINE: String = "Hanya kamu yang bisa melihatnya"
    public const val ALWAYS: String = "Selalu bisa"
    public const val ALSO: String = "Boleh ikut dikirim"
    public const val HAND_IN: String = "Mengumpulkan tugas"
    public const val HAND_IN_LINE: String = "Langsung terkirim untuk dinilai"
    public const val ATTEND: String = "Mencatat presensi"
    public const val ATTEND_LINE: String = "Hanya dari kode yang baru kamu pindai"

    // Kalender akademik
    public const val CAMPUS_INTRO: String = "Pilih tanggal yang mau diingatkan."
    public const val IN_CALENDAR: String = "Di aplikasi kalendermu"
    public const val SUBSCRIBE: String = "Pasang kalender akademik"
    public const val SUBSCRIBE_LINE: String = "Ikut berubah kalau kampus merevisinya"

    // Lainnya
    public const val DUE_STYLE: String = "Tulisan tenggat"
    public val dueStyles: List<String> = listOf("Hari dan jam", "Hitung mundur")
    public const val MOTION: String = "Gerakan"
    public const val MOTION_HINT: String = "Ringan lebih tenang dan hemat daya."
    public const val APP_SOUNDS: String = "Suara di dalam Sulo"
    public const val APP_SOUNDS_LINE: String = "Saat tugas atau presensi tercatat"
    public const val SAVED: String = "Materi tersimpan"
    public const val NONE_SAVED: String = "Belum ada materi di perangkat ini"
    public const val ERASE: String = "Hapus"
    public const val ERASE_SAVED: String = "Hapus materi tersimpan?"
    public const val ERASE_SAVED_LINE: String = "Filenya tetap ada di SIKOLA."

    // Akun
    public const val WHAT_IS_READ: String = "Yang dibaca Sulo"
    public fun whatIsRead(account: Account): String = when (account) {
        Account.SIKOLA -> "Tugas, materi, presensi, dan nilai mata kuliahmu. Semuanya tersimpan di perangkat ini."
        Account.NEOSIA -> "Jadwal, KRS, dan nilai dari halaman NEOSIA yang kamu buka. Semuanya tersimpan di perangkat ini."
        Account.SIPAKAMASE -> "Kegiatan, SKS, dan status konversinya. Sulo tidak mengubah apa pun di sana."
    }

    /** Before it is connected: what one gets for it. */
    public fun whatFor(account: Account): String = when (account) {
        Account.SIKOLA -> "Tugas dan materi"
        Account.NEOSIA -> "Untuk jadwal, KRS, dan IPK"
        Account.SIPAKAMASE -> "Untuk kegiatan dan SKS MKPK"
    }
    public const val WATCH_ACCOUNT_LINE: String = "Sesimu di SIKOLA ikut tetap aktif"
    public const val NEOSIA_AUTO: String = "Perbarui otomatis"
    public const val NEOSIA_AUTO_LINE: String = "Mingguan, harian di masa KRS dan nilai"
    public const val NEOSIA_AUTO_TITLE: String = "Perbarui NEOSIA otomatis"
    public const val NEOSIA_AUTO_INTRO: String = "Saat Sulo dibuka, halaman NEOSIA ikut dibuka di belakang layar."
    public val neosiaPoints: List<Point> = listOf(
        Point(PointIcon.CLOCK, "Paling sering sekali sehari di masa KRS dan nilai, selain itu sekali seminggu."),
        Point(PointIcon.SHIELD, "NEOSIA sendiri yang memuat datanya. Sulo tidak mengirim permintaan ke sana."),
        Point(PointIcon.LOCK, "Password dan token masukmu tidak pernah dibaca."),
    )
    public const val FOR_STUDY: String = "Untuk hitungan studimu"
    public const val TARGET: String = "Target SKS lulus"
    public const val TARGET_FIELD: String = "Jumlah SKS"
    public const val TARGET_HINT: String = "Isi 100 sampai 200, sesuai prodimu."
    public const val LOAD: String = "Beban MKPK"
    public const val MKPK_REMINDERS: String = "Pengingat MKPK"
    public const val MKPK_REMINDERS_LINE: String = "Saat ada kegiatan yang perlu diurus"

    public fun credits(count: Int): String = "$count SKS"
    public val loads: List<Int?> = listOf(20, 10, null)
    public fun load(load: Int?): String = load?.let(::credits) ?: "Tidak ada"
    public fun loadChoice(load: Int?): String = when (load) {
        null -> "Kurikulumku tidak punya MKPK"
        10 -> "10 SKS, prodi kesehatan"
        else -> "$load SKS, prodi non-kesehatan"
    }

    public fun disconnect(account: Account): String = "Putuskan ${account.title}"
    public fun disconnectLine(account: Account): String = when (account) {
        Account.SIKOLA -> LEAVE_LINE
        Account.NEOSIA -> "Jadwal, KRS, dan nilai dihapus dari perangkat ini. Datamu di NEOSIA tidak tersentuh."
        Account.SIPAKAMASE -> "Kegiatan dan SKS-nya dihapus dari perangkat ini. Datamu di SIPAKAMASE tidak tersentuh."
    }
    public const val DISCONNECT_AND_ERASE: String = "Putuskan dan hapus"
    internal fun disconnected(account: Account): String = "${account.title} sudah diputuskan"

    // Keluar
    public const val LEAVE_TITLE: String = "Keluar dan hapus data?"
    public const val LEAVE_LINE: String = "Sesi SIKOLA dan semua data Sulo di perangkat ini dihapus. Datamu di SIKOLA tidak tersentuh."
    public const val LEFT: String = "Semua data Sulo di perangkat ini sudah dihapus"
    public const val NOT_ALL_LEFT: String = "Sebagian data belum terhapus. Buka ulang Sulo untuk melanjutkan"

    // Laporkan masalah
    public const val REPORT: String = "Laporkan masalah"
    public const val REPORT_INTRO: String = "Ini yang disalin untuk formulir laporan."
    public const val REPORT_SAFE: String = "Tanpa nama, NIM, atau isi tugasmu"
    public const val REPORT_SEND: String = "Salin dan buka formulir"

    // Tentang Sulo
    public const val VERSION: String = "2.0.0"
    public const val VERSION_LINE: String = "Versi $VERSION"
    public const val NEWEST: String = "Ini versi terbaru"
    public const val WHAT_IS: String = "Apa itu Sulo"
    public const val WHAT_IS_TEXT: String =
        "Tugas, kuliah, dan nilaimu di satu tempat. Gratis, tanpa iklan, dan semua datamu tetap di perangkat ini. $UNOFFICIAL."
    public const val MORE_ABOUT: String = "Selengkapnya"
    public const val WHATS_NEW: String = "Yang baru di versi ini"
    public const val SOURCE: String = "Kode sumber dan lisensi"
    public const val TREAT: String = "Traktir pembuatnya"
    public const val MAKER: String = "Pembuat"
    public const val MAKER_NAME: String = "Ikrar"

    public const val NEW_TITLE: String = "Yang baru di Sulo 2.0"
    public val newThings: List<NewThing> = listOf(
        NewThing(TodayIcon.CLOCK, "Beranda mengikuti harimu", "Kelas, tenggat, dan langitnya ikut jam"),
        NewThing(TodayIcon.TASK, "Kumpulkan tugas dari sini", "Pilih file, periksa, lalu kirim ke SIKOLA"),
        NewThing(TodayIcon.ATTENDANCE, "Presensi lebih dekat", "Tombol pindai muncul saat kelasmu mulai"),
    )
    public const val ALL_NEW: String = "Lihat semua yang baru"

    // Kebijakan privasi
    public val privacyPoints: List<Point> = listOf(
        Point(PointIcon.LOCK, "Kamu masuk di halaman resminya. Password hanya disimpan kalau kamu menyalakan masuk otomatis."),
        Point(PointIcon.SHIELD, "Datamu hanya ada di perangkat ini. Sulo tidak punya server."),
        Point(PointIcon.EYE, "Tidak ada iklan atau pencatat pemakaian."),
    )
    public val privacyParts: List<Pair<String, String>> = listOf(
        "Yang dibaca" to "Nama, tugas, materi, presensi, nilai, dan kabarmu di SIKOLA. NEOSIA dan SIPAKAMASE hanya kalau kamu hubungkan.",
        "Yang dikirim" to "Hanya yang kamu ketuk sendiri, seperti tugas dan kode presensi, langsung ke SIKOLA.",
        "Koneksi lain" to "Kalender akademik dan info versi baru diambil dari situs Sulo, tanpa membawa datamu.",
        "Menghapus data" to "Putuskan satu akun, atau keluar untuk menghapus semuanya.",
    )

    public const val LINK_FEEDBACK: String = "https://forms.gle/XsBuWXGHNR4pPTs17"
    public const val LINK_ASK: String = "https://forms.gle/ecKY4eAGKLnMKqjL6"
    public const val LINK_TREAT: String = "https://teer.id/krar"
    public const val LINK_SOURCE: String = "https://github.com/Ikrar06/sulo"
    public const val LINK_MAKER: String = "https://ikrar.dev"
    public const val LINK_NEW: String = "https://sulo.ikrar.dev/yang-baru/"
}
