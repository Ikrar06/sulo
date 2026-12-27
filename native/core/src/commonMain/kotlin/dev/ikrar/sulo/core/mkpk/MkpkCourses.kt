package dev.ikrar.sulo.core.mkpk

import dev.ikrar.sulo.core.text.trimSpace
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A course of Mata Kuliah Penguatan Kompetensi, Kurikulum 2023. */
@Serializable
public data class MkpkCourse(val code: String, val name: String, @SerialName("sks") val credits: Double)

/** Rubrik Penilaian MKPK, 3rd edition, table 2.1. */
public val MKPK_COURSES: List<MkpkCourse> = listOf(
    MkpkCourse("23U02130102", "Komunikasi dan Kerjasama", 2.0),
    MkpkCourse("23U02130202", "Manajemen Kegiatan", 2.0),
    MkpkCourse("23U02130302", "Strategi Negosiasi", 2.0),
    MkpkCourse("23U02130402", "Pembelajaran Aktif", 2.0),
    MkpkCourse("23U02130502", "Komunikasi Digital", 2.0),
    MkpkCourse("23U02130602", "Empati Sosial", 2.0),
    MkpkCourse("23U02130702", "Keberagaman Budaya", 2.0),
    MkpkCourse("23U02130802", "Pengembangan Masyarakat", 2.0),
    MkpkCourse("23U02130902", "Kewirausahaan Rintisan", 2.0),
    MkpkCourse("23U02131004", "Kewirausahaan Rintisan", 4.0),
    MkpkCourse("23U02131102", "Kepemimpinan Inovatif", 2.0),
    MkpkCourse("23U02131202", "Pengambilan Keputusan", 2.0),
    MkpkCourse("23U02131302", "Pemecahan Masalah", 2.0),
    MkpkCourse("23U02131402", "Etika Profesi", 2.0),
    MkpkCourse("23U02131502", "Berfikir Kritis dan Kreatif", 2.0),
    MkpkCourse("23U02131602", "Kreativitas Solutif", 2.0),
    MkpkCourse("23U02131702", "Inovasi dan Pemikiran Desain", 2.0),
    MkpkCourse("23U02131801", "Pengembangan Talenta", 1.0),
    MkpkCourse("23U02131902", "Pengembangan Talenta", 2.0),
    MkpkCourse("23U02132002", "Literasi dan Presentasi Ilmiah", 2.0),
    MkpkCourse("23U02132102", "Magang/Praktek Kerja", 2.0),
    MkpkCourse("23U02132203", "Magang/Praktek Kerja", 3.0),
    MkpkCourse("23U02132304", "Magang/Praktek Kerja", 4.0),
    MkpkCourse("23U02132406", "Magang/Praktek Kerja", 6.0),
    MkpkCourse("23U02132509", "Magang/Praktek Kerja", 9.0),
    MkpkCourse("23U02132602", "Studi/Proyek Independen", 2.0),
    MkpkCourse("23U02132704", "Studi/Proyek Independen", 4.0),
    MkpkCourse("23U02132806", "Studi/Proyek Independen", 6.0),
    MkpkCourse("23U02133020", "Riset Mandiri", 20.0),
    MkpkCourse("23U02133120", "Pengembangan Kreativitas dan Inovasi", 20.0),
    MkpkCourse("23U02133220", "Kepemimpinan dan Karakter Bela Negara", 20.0),
    MkpkCourse("23U02133320", "Kemaslahatan Benua Maritim Indonesia (BMI)", 20.0),
    MkpkCourse("23U02133420", "Pengembangan dan Penguatan Kewirausahaan", 20.0),
    MkpkCourse("23U02133520", "Praktek Dunia Usaha/Dunia Industri", 20.0),
    MkpkCourse("23U02133620", "Pengembangan Karakter Humanis", 20.0),
    MkpkCourse("23U02133720", "Komunikasi dan Interaksi Sosial", 20.0),
)

private val BY_CODE = MKPK_COURSES.associateBy { it.code }

/**
 * The year of the curriculum, the faculty's letter ("U" for the whole university), eight digits. For "U" the first two
 * digits "02" mean MKPK, and the last two digits of every code are the credits.
 */
private val COURSE_CODE = Regex("([0-9]{2})([A-Z])[0-9]{8}")

private fun tidy(code: String?): String = code.orEmpty().trimSpace().uppercase()

private fun partsOf(code: String?): MatchResult.Destructured? = COURSE_CODE.matchEntire(tidy(code))?.destructured

/** Null when the code is not MKPK. Unhas may still change codes, so one of the right shape counts without being listed. */
public fun mkpkCourse(code: String?, name: String?): MkpkCourse? {
    val tidy = tidy(code)
    BY_CODE[tidy]?.let { return it }
    val (_, letter) = partsOf(code) ?: return null
    val credits = tidy.takeLast(2).toDouble()
    if (letter != "U" || !tidy.startsWith("02", 3) || credits == 0.0) return null
    return MkpkCourse(tidy, name?.trimSpace()?.ifEmpty { null } ?: tidy, credits)
}

internal fun facultyLetter(code: String?): String? = partsOf(code)?.component2()

/** Only curricula from 2023 on have MKPK; codes from 90 on are from the last century. */
internal fun hasMkpkCurriculum(code: String?): Boolean = partsOf(code)?.component1()?.toInt() in 23..89
