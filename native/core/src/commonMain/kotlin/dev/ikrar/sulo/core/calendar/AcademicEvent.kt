package dev.ikrar.sulo.core.calendar

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
public enum class EventCategory {
    @SerialName("jadwal") SCHEDULE,
    @SerialName("krs") KRS,
    @SerialName("perkuliahan") CLASSES,
    @SerialName("uts") UTS,
    @SerialName("uas") UAS,
    @SerialName("libur") HOLIDAY,
    @SerialName("nilai") GRADES,
    @SerialName("sanggah") APPEAL,
    @SerialName("evaluasi") EVALUATION,
    @SerialName("kkn") KKN,
    @SerialName("wisuda") GRADUATION,
    @SerialName("administrasi") ADMINISTRATION,
    @SerialName("penerimaan") ADMISSION,
    @SerialName("lainnya") OTHER,
}

@Serializable
public enum class Audience {
    @SerialName("mahasiswa") STUDENTS,
    @SerialName("calon_mahasiswa") APPLICANTS,
    @SerialName("umum") EVERYONE,
}

/** Who an event names. A title without a level is for everyone. */
@Serializable
public enum class StudyLevel {
    @SerialName("semua") ALL,
    @SerialName("S1") S1,
    @SerialName("D4") D4,
    @SerialName("S2") S2,
    @SerialName("S3") S3,
    @SerialName("profesi") PROFESSION,
    @SerialName("spesialis") SPECIALIST,
}

/** What Sulo uses of one event of the academic calendar. Dates are days in Makassar, written YYYY-MM-DD. */
@Serializable
public data class AcademicEvent(
    /** Stays the same when the calendar is revised. */
    val id: String,
    /** "awal" or "akhir". */
    @SerialName("semester") val semester: String? = null,
    @SerialName("kategori") val category: EventCategory,
    @SerialName("judul") val title: String,
    @SerialName("mulai") val start: String,
    /** The last day itself; null when the source names no end. */
    @SerialName("selesai") val end: String? = null,
    /** Only the month is known. */
    @SerialName("perkiraan") val isEstimate: Boolean = false,
    @SerialName("audiens") val audience: Audience = Audience.STUDENTS,
    /** Copied word for word from the official file. */
    @SerialName("rincian") val details: List<String> = emptyList(),
    @SerialName("jenjang") val levels: List<StudyLevel> = listOf(StudyLevel.ALL),
) {
    internal val lastDay: String get() = end ?: start

    /** A date the student can plan with. */
    internal val isForStudents: Boolean get() = !isEstimate && audience != Audience.APPLICANTS
}

/** Whole days, both ends included. */
public data class DayRange(val start: String, val end: String, val name: String)

public fun holidayOn(holidays: List<DayRange>, day: String): String? = holidays.firstOrNull { day in it.start..it.end }?.name
