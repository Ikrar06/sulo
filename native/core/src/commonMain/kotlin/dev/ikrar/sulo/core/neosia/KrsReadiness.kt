package dev.ikrar.sulo.core.neosia

import dev.ikrar.sulo.core.calendar.AcademicEvent
import dev.ikrar.sulo.core.calendar.EventCategory
import dev.ikrar.sulo.core.reminders.KrsWindow
import dev.ikrar.sulo.core.time.daysBetween
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** The day in "2027-01-03", "2027-01-03 08:00:00" and "2027-01-03T08:00:00Z". */
private fun JsonObject.day(name: String): String? = words(name)?.take(10)?.takeIf { day ->
    day.length == 10 && day.indices.all { if (it == 4 || it == 7) day[it] == '-' else day[it] in '0'..'9' }
}

/** Every window NEOSIA lists, filling in and changing alike, by their start. */
public fun krsWindows(data: NeosiaData): List<KrsWindow> = data[NeosiaEndpoint.KRS_WINDOWS].rows("prodiSemesterJadwalKrses").mapNotNull { row ->
    val start = row.day("tanggal_mulai")
    val end = row.day("tanggal_berakhir")
    val kind = row.child("semester_tipe_jadwal")
    if (start == null || end == null || end < start) null else KrsWindow(start, end, kind.words("caption") ?: kind.words("name"))
}.sortedWith(compareBy({ it.start }, { it.end }))

/** The one open today, else the next one, else the last. NEOSIA's own come before the academic calendar's. */
public fun krsWindow(data: NeosiaData, today: String, events: List<AcademicEvent>): KrsWindow? {
    val own = krsWindows(data)
    val planned = events.filter { it.category == EventCategory.KRS }.map { KrsWindow(it.start, it.lastDay, null, isFromCalendar = true) }.sortedBy { it.start }
    val windows = own.ifEmpty { planned }
    return windows.firstOrNull { today in it.start..it.end } ?: windows.firstOrNull { it.start > today } ?: own.lastOrNull()
}

private const val CARD_DAYS_BEFORE = 14

/** From 14 days before the window until its last day. */
public fun showsKrsCard(window: KrsWindow?, today: String): Boolean =
    window != null && today <= window.end && daysBetween(today, window.start) <= CARD_DAYS_BEFORE

public enum class KrsPhase { BEFORE, OPEN, CLOSED }
public enum class KrsStatus { LOCKED, APPROVED, SUBMITTED, EMPTY }
public enum class ReadinessItem { WINDOW, PAYMENT, SURVEY, CREDITS, KRS, ADVISOR }
public enum class ItemState { OK, ACTION, INFO, UNKNOWN }

/** "Kesiapan KRS". Null means NEOSIA did not say, and is shown so. */
public data class KrsReadiness(
    val window: KrsWindow?,
    val phase: KrsPhase?,
    val isPaid: Boolean?,
    val isSurveyFilled: Boolean?,
    val maxCredits: Double?,
    val creditsLeft: Double?,
    val status: KrsStatus?,
    /** With titles, as NEOSIA writes it; information only. */
    val advisor: String?,
) {
    /** Null hides the item. */
    public fun stateOf(item: ReadinessItem): ItemState? = when (item) {
        ReadinessItem.WINDOW -> if (window == null) ItemState.UNKNOWN else ItemState.INFO
        ReadinessItem.PAYMENT -> doneOrNot(isPaid)
        ReadinessItem.SURVEY -> doneOrNot(isSurveyFilled)
        ReadinessItem.CREDITS -> if (maxCredits == null) ItemState.UNKNOWN else ItemState.INFO
        ReadinessItem.KRS -> when (status) {
            null -> ItemState.UNKNOWN
            KrsStatus.EMPTY -> if (phase == KrsPhase.OPEN) ItemState.ACTION else ItemState.INFO
            KrsStatus.SUBMITTED -> ItemState.INFO
            KrsStatus.APPROVED, KrsStatus.LOCKED -> ItemState.OK
        }
        ReadinessItem.ADVISOR -> if (advisor == null) null else ItemState.INFO
    }

    private fun doneOrNot(isDone: Boolean?) = if (isDone == null) ItemState.UNKNOWN else if (isDone) ItemState.OK else ItemState.ACTION
}

internal fun JsonObject.isCancelled(): Boolean = flag("is_batal") == true

/** A KRS with classes that is not the current one says nothing about this semester. */
private fun krsStatus(data: NeosiaData): KrsStatus? {
    val krs = data[NeosiaEndpoint.KRS].child("kartu_rencana_studi") ?: return null
    // Whatever else stands in the list counts as a class, as in 1.2.0.
    val classes = (krs["kelas_kuliahs"] as? JsonArray).orEmpty().filter { (it as? JsonObject)?.isCancelled() != true }
    return when {
        krs.flag("is_locked") == true -> KrsStatus.LOCKED
        krs.flag("is_approved") == true -> KrsStatus.APPROVED
        classes.isEmpty() -> KrsStatus.EMPTY
        krs.flag("is_current") == true -> KrsStatus.SUBMITTED
        else -> null
    }
}

public fun krsReadiness(data: NeosiaData, window: KrsWindow?, today: String): KrsReadiness {
    val credits = data[NeosiaEndpoint.MAX_CREDITS]
    return KrsReadiness(
        window = window,
        phase = window?.let { if (today < it.start) KrsPhase.BEFORE else if (today <= it.end) KrsPhase.OPEN else KrsPhase.CLOSED },
        isPaid = data[NeosiaEndpoint.HOME].child("pembayaran").flag("sudah_bayar"),
        isSurveyFilled = data[NeosiaEndpoint.SURVEY].flag("is_filled"),
        maxCredits = credits.amount("max_sks") ?: credits.child("limits").amount("total"),
        creditsLeft = credits.child("current_sks").amount("available"),
        status = krsStatus(data),
        advisor = data[NeosiaEndpoint.ADVISOR].child("currentPenasihatAkademik").child("dosen").words("nama"),
    )
}

/** What NEOSIA's home and transcript say about the student's progress. */
public data class StudyProfile(
    val semester: Int?,
    val creditsPassed: Double?,
    /** Both only when the data was read with grades. */
    val gpa: Double?,
    val semesterGpa: Double?,
    val semestersAllowed: Double?,
    val semestersLeft: Double?,
)

private const val MAX_SEMESTER = 30

/** Null when NEOSIA told none of it. */
public fun studyProfile(data: NeosiaData): StudyProfile? {
    val home = data[NeosiaEndpoint.HOME]
    val gpa = home.child("indeks_prestasi")
    val period = home.child("masa_studi")
    val current = data[NeosiaEndpoint.CURRENT_GPA].child("currentIndeksPrestasi") ?: data[NeosiaEndpoint.TRANSCRIPT].child("current_indeks_prestasi")
    val allowed = period.amount("maksimal")
    val left = period.amount("sisa")
    // Not yet checked against a student who took leave.
    val counted = if (allowed != null && left != null) allowed - left + 1 else null
    val semester = data[NeosiaEndpoint.MAX_CREDITS].child("context").amount("current_semester") ?: counted
    val profile = StudyProfile(
        semester = semester?.takeIf { it > 0 && it < MAX_SEMESTER }?.toInt(),
        creditsPassed = gpa.amount("jumlah_sks_dilulusi") ?: current.amount("jumlah_sks"),
        gpa = gpa.amount("ipk") ?: current.amount("indeks_prestasi_kumulatif"),
        semesterGpa = current.amount("indeks_prestasi_semester"),
        semestersAllowed = allowed,
        semestersLeft = left,
    )
    return profile.takeIf { period != null || it != StudyProfile(null, null, null, null, null, null) }
}
