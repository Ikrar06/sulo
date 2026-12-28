package dev.ikrar.sulo.core.neosia

public const val NEOSIA_ORIGIN: String = "https://neosia.unhas.ac.id"
internal const val NEOSIA_API_HOST = "api.neosia.unhas.ac.id"
private const val STUDENT_API = "/api/mahasiswa/"

/** The only addresses Sulo ever asks itself, and only with "Masuk otomatis": exactly these, GET, without a query. */
internal val NEOSIA_READ_PATHS =
    listOf("transkrip/getTranskripMahasiswa", "belanja_krs", "belanja_krs/checkJadwalBelanjaKRS", "semester").map { STUDENT_API + it }

/** Raised whenever a projection changes; what an older one kept has other fields and is ignored. */
internal const val CAPTURE_VERSION = 2L

internal const val MAX_ITEMS = 400
internal const val MAX_STRING = 200
internal const val MAX_DEPTH = 8

/** Skipped before they are read. */
internal val NEVER_READ_PATHS = listOf("mahasiswa/mahasiswa", "pengunduran-diri-semester")

/** Dropped wherever they appear, even if a projection named them by mistake. */
internal val DROPPED_FIELDS = setOf(
    "mahasiswa", "identitas", "nama_mahasiswa", "nim", "nik", "nisn", "nip", "nidn", "nuptk", "id_user", "jalan", "rt", "rw", "dusun",
    "kelurahan", "kode_pos", "id_wilayah", "tempat_lahir", "tanggal_lahir", "jenis_kelamin", "id_agama", "whatsapp", "spp", "alamat",
    "email", "no_hp", "hp", "telepon", "nomor_telepon", "fax", "kontak", "nama_ibu", "nilai_angka", "total_nilai", "nominal", "tagihan",
    "biaya", "bank", "sumber_biaya", "no_rekening", "virtual_account", "survey_url", "token", "is_research_track", "jalur_penelitian",
    "is_jalur_penelitian",
)

/** Which parts of an answer are kept. */
internal sealed interface Kept {
    /** A text, a number, true, false or null; never an object. */
    data object Plain : Kept

    /** The sum of the numbers at this path, counted from the object around it. */
    class Sum(val path: List<String>) : Kept
    class Each(val item: Kept) : Kept

    /** Fields without a name here are dropped; [others] is for maps with a semester as the key. */
    class Fields(val named: Map<String, Kept>, val others: Kept? = null) : Kept
}

private fun plain(vararg names: String): Map<String, Kept> = names.associateWith { Kept.Plain }
private fun fields(vararg named: Pair<String, Map<String, Kept>>): Map<String, Kept> = named.associate { it.first to Kept.Fields(it.second) }
private fun each(name: String, named: Map<String, Kept>): Map<String, Kept> = mapOf(name to Kept.Each(Kept.Fields(named)))

private val SEMESTER = plain("kode", "jenis", "tahun", "tahun_ajaran", "is_active")
private val COURSE = plain("kode", "nama_resmi", "nama_singkat", "sifat", "semester") + fields("mata_kuliah_sifat" to plain("nama"))
private val CREDITS = mapOf("sks" to Kept.Sum(listOf("mata_kuliah", "mata_kuliah_jumlah_skses", "jumlah_sks")))
private val MEETINGS = each("jadwal_kuliahs", plain("day_of_week", "start_time", "end_time") + fields("ruang" to plain("kode", "nama")))
private val CLASS = plain("nama", "is_batal") + CREDITS + fields("mata_kuliah" to COURSE) + MEETINGS + each("dosens", plain("nama"))
private val GPA = plain("semester_tahun_ajaran", "indeks_prestasi_semester", "indeks_prestasi_kumulatif", "jumlah_sks")
private val OFFERED = CLASS + plain("peserta_disetujui_count", "peserta_belum_disetujui_count", "max_participant") +
    fields("mata_kuliah" to COURSE + each("mata_kuliah_prasyarats", plain("kode")))
private val TRANSCRIPT_ROW =
    plain("kode_mata_kuliah", "nama_mata_kuliah", "sks", "nilai_huruf", "id_semester", "is_used", "is_alih_kredit", "is_manual", "is_locked")

/**
 * The answers of NEOSIA that Sulo may keep a part of, from the owner's observation of 18 Nov 2026. NEOSIA's own pages
 * ask for them; Sulo itself asks only for [NEOSIA_READ_PATHS].
 */
public enum class NeosiaEndpoint(internal val id: String, path: String, named: Map<String, Kept>) {
    KRS(
        "belanja_krs", "belanja_krs",
        fields(
            "kartu_rencana_studi" to plain("is_approved", "is_locked", "is_current") +
                fields("prodi_semester" to fields("semester" to plain("kode", "jenis", "tahun_ajaran"))) + each("kelas_kuliahs", CLASS),
        ),
    ),
    MAX_CREDITS(
        "max_sks", "belanja_krs/max_sks",
        plain("max_sks") + fields(
            "limits" to plain("total", "face_to_face", "non_face_to_face"),
            "current_sks" to plain("total", "face_to_face", "non_face_to_face", "available"),
            "context" to plain("student_level", "current_semester") + mapOf("rules_applied" to Kept.Each(Kept.Plain)),
        ),
    ),
    KRS_WINDOWS(
        "checkJadwalBelanjaKRS", "belanja_krs/checkJadwalBelanjaKRS",
        plain("status") + each("prodiSemesterJadwalKrses", plain("tanggal_mulai", "tanggal_berakhir") + fields("semester_tipe_jadwal" to plain("name", "caption"))),
    ),

    /** For a schedule planner only: never compared, watched or told about. */
    OFFERED_CLASSES(
        "kelas_kuliah_tersedia", "belanja_krs/kelas_kuliah_tersedia",
        mapOf("semesters" to Kept.Fields(emptyMap(), others = Kept.Each(Kept.Fields(OFFERED)))),
    ),
    ACTIVE_SEMESTER("prodi_semester/active", "prodi_semester/active", fields("activeProdiSemester" to plain("is_active") + fields("semester" to SEMESTER))),
    HOME(
        "dashboard", "dashboard",
        fields("indeks_prestasi" to plain("ipk", "jumlah_sks_dilulusi"), "masa_studi" to plain("maksimal", "sisa"), "pembayaran" to plain("sudah_bayar")),
    ),
    TRANSCRIPT(
        "getTranskripMahasiswa", "transkrip/getTranskripMahasiswa",
        each("transkrip", TRANSCRIPT_ROW) + fields("current_indeks_prestasi" to GPA),
    ),
    CURRENT_GPA("indeks_prestasi/current", "indeks_prestasi/current", fields("currentIndeksPrestasi" to GPA)),
    SEMESTER_GRADES(
        "kartu_hasil_studi/semester", "kartu_hasil_studi/semester",
        each("kartu_hasil_studi", plain("nilai_huruf", "source") + CREDITS + fields("mata_kuliah" to plain("kode", "nama_resmi"))) + fields("indeks_prestasi" to GPA),
    ),

    /** The id is the semester's own, which the rows of the transcript point to. */
    SEMESTERS("mahasiswa/semester", "semester", each("semesters", plain("id") + SEMESTER)),
    SURVEY("check_survey_status", "check_survey_status", plain("is_filled")),
    ADVISOR(
        "getCurrentPenasihatAkademik", "penasihat_akademik/getCurrentPenasihatAkademik",
        fields("currentPenasihatAkademik" to fields("dosen" to plain("nama"))),
    );

    internal val path: List<String> = listOf("api", "mahasiswa") + path.split('/')
    internal val url: String = "https://$NEOSIA_API_HOST/${this.path.joinToString("/")}"
    internal val kept: Kept.Fields = Kept.Fields(named)

    /** Grades or the GPA: only a screen that shows grades may read them. */
    internal val hasGrades: Boolean get() = this == TRANSCRIPT || this == SEMESTER_GRADES || this == CURRENT_GPA
}
