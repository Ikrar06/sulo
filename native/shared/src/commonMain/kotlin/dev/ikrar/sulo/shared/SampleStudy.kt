package dev.ikrar.sulo.shared

private const val DAY = 86_400L

/** Made-up grades whose averages are the drawn ones. */
internal fun sampleRecord(now: Long, start: SampleStart): StudyRecord {
    if (start == SampleStart.UNCONNECTED || start == SampleStart.NONE_YET || start == SampleStart.NOTHING) return StudyRecord()
    val transcript = if (start == SampleStart.TEN) tenSemesters() else fourSemesters()
    val record = StudyRecord(
        neosiaAt = now - 2 * DAY,
        sipakamaseAt = now,
        gpa = transcript.average(),
        creditsDone = transcript.sumOf { it.credits },
        semester = if (start == SampleStart.TEN) 11 else 5,
        semestersLeft = if (start == SampleStart.TEN) 4 else 10,
        semestersMost = 14,
        transcript = transcript,
        enrolled = listOf(
            Enrolment("1", "Mekanika Fluida", 3), Enrolment("3", "Perencanaan Wilayah", 3),
            Enrolment("6", "Etika Profesi", 2), Enrolment("5", "Praktikum Lapangan", 3),
        ),
        adviser = "Dr. Contoh Empat, M.T.",
        mkpk = MkpkFacts(load = 20, inTranscript = 8, thisSemester = 3, notInNeosia = 2.0, notConverted = 4.0, offered = OFFERED.map { OfferedCourse(it, if (it.length % 3 == 0) 3 else 2) }),
    )
    return if (start == SampleStart.LONG) record.farTooLong() else record
}

private fun StudyRecord.farTooLong() = copy(
    transcript = transcript.map { it.copy(name = it.name.farTooLong()) },
    enrolled = enrolled.map { it.copy(name = it.name.farTooLong()) },
    adviser = adviser.farTooLong(),
)

private fun semester(number: Int, vararg courses: Triple<String, Int, String>) =
    courses.mapIndexed { i, (name, credits, letter) -> GradedCourse("C$number$i", name, credits, letter, "$number") }

private fun fourSemesters() =
    semester(
        1, Triple("Fisika Dasar", 3, "A"), Triple("Kalkulus Dasar", 3, "A"), Triple("Kimia Dasar", 3, "C"), Triple("Bahasa Indonesia", 2, "A"),
        Triple("Pancasila", 2, "A"), Triple("Gambar Teknik Dasar", 3, "A-"), Triple("Pengantar Teknik Sipil", 3, "B"), Triple("Pendidikan Agama", 2, "B-"),
    ) + semester(
        2, Triple("Statika", 3, "A"), Triple("Kalkulus Lanjut", 3, "A"), Triple("Geologi Teknik", 2, "A"), Triple("Statistika Dasar", 3, "A"),
        Triple("Menggambar Bangunan", 3, "A-"), Triple("Bahasa Inggris", 2, "B-"), Triple("Ilmu Ukur Tanah", 3, "B"), Triple("Kewarganegaraan", 3, "B-"),
    ) + semester(
        3, Triple("Mekanika Bahan", 3, "A"), Triple("Aljabar Linear", 3, "A"), Triple("Teknologi Beton", 3, "A"), Triple("Pemetaan", 3, "A-"),
        Triple("Matematika Teknik", 3, "B-"), Triple("Wawasan Kemaritiman", 2, "B"), Triple("Praktikum Beton", 2, "B"), Triple("Program Komputer", 2, "B-"),
    ) + semester(
        4, Triple("Hidrolika Dasar", 3, "A-"), Triple("Mekanika Tanah", 3, "A-"), Triple("Kalkulus Peubah Banyak", 3, "B+"), Triple("Teknik Lingkungan", 2, "A-"),
        Triple("Menggambar Teknik", 3, "A-"), Triple("Fisika Terapan", 3, "B+"), Triple("Bahan Bangunan", 3, "A-"), Triple("Kewirausahaan", 2, "A"),
    )

/** Someone near the end: 144 credits. */
private fun tenSemesters() = fourSemesters() +
    semester(5, Triple("Analisis Struktur", 3, "A-"), Triple("Hidrologi", 3, "A"), Triple("Jalan Raya", 3, "A-"), Triple("Rekayasa Lalu Lintas", 3, "B+")) +
    semester(6, Triple("Struktur Beton", 3, "A"), Triple("Rekayasa Pondasi", 3, "A-"), Triple("Metode Numerik", 3, "A-"), Triple("Irigasi", 3, "B+")) +
    semester(7, Triple("Struktur Baja", 3, "A-"), Triple("Manajemen Konstruksi", 3, "A"), Triple("Pelabuhan", 3, "B+")) +
    semester(8, Triple("Kuliah Kerja Nyata", 4, "A"), Triple("Kerja Praktik", 3, "A-")) +
    semester(9, Triple("Metodologi Penelitian", 3, "A"), Triple("Seminar Proposal", 3, "A-"), Triple("Bangunan Air", 3, "A-")) +
    semester(10, Triple("Skripsi", 6, "A"), Triple("Etika Lingkungan", 3, "A-"))

private val OFFERED = listOf(
    "Magang Industri", "Studi Independen", "Pertukaran Mahasiswa", "Proyek Desa", "Wirausaha Mandiri", "Riset Terapan", "Asistensi Mengajar",
    "Proyek Kemanusiaan", "Literasi Data", "Komunikasi Publik", "Kepemimpinan Lapangan", "Desain Berkelanjutan", "Pengelolaan Pesisir",
    "Energi Terbarukan", "Mitigasi Bencana", "Pemetaan Partisipatif", "Kecerdasan Buatan Dasar", "Keselamatan Kerja", "Manajemen Proyek",
    "Bahasa Asing Terapan", "Etika Digital", "Inovasi Sosial", "Kota Cerdas", "Transportasi Publik", "Ekonomi Kreatif", "Penulisan Ilmiah",
)
