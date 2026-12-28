package dev.ikrar.sulo.shared

/** Words of "Pindai presensi", for both phones. */
public object ScanTexts {
    public const val TITLE: String = "Pindai presensi"
    public const val HINT: String = "Arahkan kamera ke kode QR dari dosenmu"
    public const val REFUSED: String = "Ini bukan kode presensi SIKOLA"
    public const val DONE: String = "Selesai"
    internal const val SENDING = "Mengirim presensi"
    internal const val CHECKING = "Mengecek di SIKOLA"
    public const val TORCH_ON: String = "Nyalakan senter"
    public const val TORCH_OFF: String = "Matikan senter"
    public const val CLOSE: String = "Tutup"
    public const val NOT_KEPT: String = "Kodenya tidak disimpan"
    public const val NOW: String = "Sekarang"

    /** What the app opens for a typed code. */
    public const val PAGE: String = "Halaman presensi SIKOLA"
    public const val SIGN_IN: String = "Masuk ke SIKOLA"
    public val steps: List<String> = listOf(
        "Minta dosenmu menampilkan kode QR.",
        "Arahkan kamera sampai kodenya masuk bingkai.",
        "Kehadiranmu tercatat di SIKOLA.",
    )

    /** Before the first scan. */
    public val points: List<String> = listOf("Kehadiranmu dicatat oleh SIKOLA", "Kode QR-nya tidak disimpan", "Pakai hanya di kelas yang kamu hadiri")

    /** "2×", "1,5×" */
    public fun zoom(ratio: Float): String {
        val tenths = kotlin.math.round(ratio * 10).toInt()
        return if (tenths % 10 == 0) "${tenths / 10}×" else "${tenths / 10},${tenths % 10}×"
    }

    public fun zoomSpoken(ratio: Float): String = "Perbesaran ${zoom(ratio).dropLast(1)} kali"

    private const val AGAIN = "Pindai lagi"
    private const val LOOK = "Cek di SIKOLA"
    private fun main(label: String, action: ScanAction) = ScanButton(label, action, ScanButtonLook.MAIN)
    private val code = ScanButton(CourseTexts.CODE, ScanAction.CODE, ScanButtonLook.SOFT)
    private val close = ScanButton(CLOSE, ScanAction.CLOSE, ScanButtonLook.PLAIN)

    internal val intro = ScanSheet(
        ScanSheetKind.INTRO, "Pindai presensi lewat Sulo", "Setelah ini kamu dimintai izin kamera.",
        listOf(main("Lanjut", ScanAction.AGREE), close.copy(label = "Nanti saja")),
    )

    internal fun classes(classes: List<ScanClass>) = ScanSheet(
        ScanSheetKind.CLASSES, "Kode untuk kelas apa?", "Kodenya kamu ketik di halaman SIKOLA.", listOf(close.copy(label = Texts.CANCEL)), classes,
    )

    /**
     * For someone who was there. [day]: the lecturer took it under a meeting of another day, which is told. Without a
     * [status] SIKOLA said that it is recorded, but not under which meeting.
     */
    internal fun recorded(course: String, status: MeetingStatus? = null, day: String? = null) = ScanMoment(
        "Presensi berhasil", done = true, course,
        when {
            status == null -> "Tercatat di SIKOLA"
            day == null -> "Tercatat ${CourseTexts.status(status).lowercase()} di SIKOLA"
            else -> "${CourseTexts.status(status)} di pertemuan $day"
        },
    )

    /** SIKOLA has another word than "hadir" for it: told as it is, and nothing to cheer. */
    internal fun otherwise(course: String, status: MeetingStatus, words: String): ScanSheet {
        val label = if (status == MeetingStatus.UNKNOWN) words else CourseTexts.status(status)
        return ScanSheet(ScanSheetKind.RECORDED, "Tercatat ${label.lowercase()}", course, listOf(main(DONE, ScanAction.CLOSE)))
    }

    internal fun notSeen(link: String) = ScanSheet(
        ScanSheetKind.NOT_SEEN, "Kehadiranmu belum terlihat", "Kalau kodenya sudah berganti, pindai sekali lagi.",
        listOfNotNull(main(AGAIN, ScanAction.SCAN), code, ScanButton(LOOK, ScanAction.SIKOLA, ScanButtonLook.PLAIN).takeIf { link.isNotEmpty() }), link = link,
    )

    /** The code went out, but the list could not be read afterwards: neither "tercatat" nor "belum" would be true. */
    internal fun notRead(link: String) = ScanSheet(
        ScanSheetKind.PROBLEM, "Cek presensimu di SIKOLA", "Sulo belum bisa membaca hasilnya.",
        if (link.isEmpty()) listOf(main(CLOSE, ScanAction.CLOSE)) else listOf(main(LOOK, ScanAction.SIKOLA), close), link = link,
    )

    internal val noPermission = ScanSheet(
        ScanSheetKind.PROBLEM, "Kamera belum diizinkan", "Izinkan di pengaturan, atau masukkan kodenya.",
        listOf(main("Buka pengaturan", ScanAction.SETTINGS), code, close),
    )
    internal val noCamera = ScanSheet(
        ScanSheetKind.PROBLEM, "Kameranya tidak bisa dibuka", "Kodenya masih bisa kamu ketik.",
        listOf(main(CourseTexts.CODE, ScanAction.CODE), close),
    )
    internal val signIn = ScanSheet(
        ScanSheetKind.PROBLEM, "Masuk lagi ke SIKOLA", "Sesimu sudah berakhir. Setelah masuk, pindai lagi.",
        listOf(main("Masuk", ScanAction.SIGN_IN), close),
    )
    internal val busy = ScanSheet(
        ScanSheetKind.PROBLEM, "SIKOLA masih dibaca Sulo", "Tunggu sebentar, lalu pindai lagi.", listOf(main(AGAIN, ScanAction.SCAN), close),
    )
    internal val offline = ScanSheet(
        ScanSheetKind.PROBLEM, "Tidak ada koneksi", "Sambungkan internet, lalu pindai lagi.", listOf(main(AGAIN, ScanAction.SCAN), code, close),
    )

    internal val already = ScanSheet(
        ScanSheetKind.PROBLEM, "Pertemuan ini sudah ada catatannya", "Lihat statusmu di halaman mata kuliahnya.", listOf(main(DONE, ScanAction.CLOSE)),
    )
    internal val codeChanged = ScanSheet(
        ScanSheetKind.PROBLEM, "Kodenya sudah berganti", "Pindai kode terbaru dari dosenmu.", listOf(main(AGAIN, ScanAction.SCAN), code, close),
    )
    internal val choose = ScanSheet(
        ScanSheetKind.PROBLEM, "Kamu perlu memilih statusmu", "Pilih sendiri di halaman SIKOLA.",
        listOf(main("Buka SIKOLA", ScanAction.CODE), close),
    )
    internal val notYours = ScanSheet(
        ScanSheetKind.PROBLEM, "Kode ini untuk kelas lain", "Kamu belum terdaftar di mata kuliah itu.", listOf(main(AGAIN, ScanAction.SCAN), close),
    )
    internal val later = ScanSheet(
        ScanSheetKind.PROBLEM, "Presensimu belum terkirim", "SIKOLA belum bisa dihubungi. Coba sebentar lagi.",
        listOf(main(AGAIN, ScanAction.SCAN), code, close),
    )
    internal val off = ScanSheet(
        ScanSheetKind.PROBLEM, "Presensimu belum terkirim", "Pemindaian sedang dimatikan. Masukkan kodenya, ya.",
        listOf(main(CourseTexts.CODE, ScanAction.CODE), close),
    )

    internal val noAnswer = ScanSheet(
        ScanSheetKind.PROBLEM, "SIKOLA belum bisa dibuka", "Coba sebentar lagi, ya.", listOf(main(CLOSE, ScanAction.CLOSE)),
    )
    internal val pageOff = ScanSheet(
        ScanSheetKind.PROBLEM, "Belum bisa dari Sulo", "Untuk sementara, isi presensimu langsung di SIKOLA.", listOf(main(CLOSE, ScanAction.CLOSE)),
    )
    internal val noPage = ScanSheet(
        ScanSheetKind.PROBLEM, "Kelas ini belum punya presensi", "Dosenmu belum membukanya di SIKOLA.", listOf(main(CLOSE, ScanAction.CLOSE)),
    )

    /** The trial met a real code. Nobody may leave the room believing it was sent. */
    internal val notConnected = ScanSheet(
        ScanSheetKind.PROBLEM, "Presensimu belum dikirim", "Percobaan ini belum terhubung ke SIKOLA.", listOf(main(CLOSE, ScanAction.CLOSE)),
    )
}
