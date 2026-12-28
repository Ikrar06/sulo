package dev.ikrar.sulo.core.calendar

import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.json.parseJson
import dev.ikrar.sulo.core.moodle.FieldReader
import dev.ikrar.sulo.core.neosia.weekday
import dev.ikrar.sulo.core.net.Address
import dev.ikrar.sulo.core.time.parseDateKey
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonElement

private const val MONDAY = 1
private const val CHECKSUM_LENGTH = 64

private val CATEGORIES = byStoredName(EventCategory.serializer(), EventCategory.entries)
private val AUDIENCES = byStoredName(Audience.serializer(), Audience.entries)
private val LEVELS = byStoredName(StudyLevel.serializer(), StudyLevel.entries)
private val CHECKED = setOf("cocok_ics_pdf", "cocok_pdf", "cocok_skb", "perlu_cek").associateWith { it }
private val ORIGINS = setOf("ics", "pdf").associateWith { it }
private val SEMESTERS = setOf("awal", "akhir").associateWith { it }
private const val JOINT_LEAVE = "cuti_bersama"
private val HOLIDAY_KINDS = setOf("libur_nasional", JOINT_LEAVE).associateWith { it }

@OptIn(ExperimentalSerializationApi::class)
private fun <T : Enum<T>> byStoredName(serializer: KSerializer<T>, all: List<T>): Map<String, T> =
    all.associateBy { serializer.descriptor.getElementName(it.ordinal) }

internal fun parseCalendar(text: String): AcademicCalendar? = calendarFrom(parseJson(text))

/** One wrong field makes the whole file unusable: half a calendar would hide a deadline without a word. */
internal fun calendarFrom(file: JsonElement?): AcademicCalendar? {
    val problems = mutableListOf<String>()
    val calendar = FieldReader(file.asObject() ?: return null, "", problems).calendar()
    return calendar.takeIf { problems.isEmpty() }
}

private fun FieldReader.calendar(): AcademicCalendar {
    if (integer("skema") != 1L) problem("skema")
    if (text("zona_waktu") != "Asia/Makassar") problem("zona_waktu")
    day("diperbarui")
    val verifiedOn = day("diverifikasi_pada")
    val source = child("sumber")
    source.words("judul")
    source.day("ics_diunduh_pada")
    if (source.text("pdf_sha256").let { sum -> sum.length != CHECKSUM_LENGTH || sum.any { it !in '0'..'9' && it !in 'a'..'f' } }) problem("pdf_sha256")
    val events = list("kegiatan") { event() }
    val holidays = list("libur_nasional") { holiday() }
    val ids = events.map { it.id } + holidays.map { it.id }
    if (ids.size != ids.toSet().size) problem("id")
    val weeks = child("pekan")
    val until = day("berlaku_sampai")
    if (until < day("berlaku_mulai")) problem("berlaku_sampai")
    return AcademicCalendar(
        year = text("tahun_ajaran").also { if (!isStudyYear(it)) problem("tahun_ajaran") },
        revision = integerFrom(1, "revisi"),
        validUntil = until,
        verifiedOn = verifiedOn,
        decree = source.words("sk"),
        pdfUrl = source.webAddress("pdf_url"),
        pageUrl = source.webAddress("halaman_url"),
        events = events,
        holidays = holidays,
        firstSemester = weeks.childOrNull("awal")?.teachingWeeks(),
        secondSemester = weeks.childOrNull("akhir")?.teachingWeeks(),
    )
}

private fun FieldReader.event(): AcademicEvent {
    val start = day("mulai")
    val end = dayOrNull("selesai")
    checkRange(start, end, isOpen = has("ujung_terbuka") && boolean("ujung_terbuka"))
    oneOf("status_verifikasi", CHECKED)
    oneOf("asal", ORIGINS)
    textIfPresent("catatan")
    if (has("nilai_lain")) list("nilai_lain") { otherDates() }
    val levels = texts("jenjang").map { LEVELS[it] ?: StudyLevel.ALL.also { problem("jenjang") } }
    if (levels.isEmpty()) problem("jenjang")
    return AcademicEvent(
        id = stableId(),
        semester = if (textOrNull("semester") == null) null else oneOf("semester", SEMESTERS),
        category = oneOf("kategori", CATEGORIES) ?: EventCategory.OTHER,
        title = words("judul"),
        start = start,
        end = end,
        isEstimate = has("perkiraan") && boolean("perkiraan"),
        audience = oneOf("audiens", AUDIENCES) ?: Audience.STUDENTS,
        details = if (has("rincian")) texts("rincian") else emptyList(),
        levels = levels,
    )
}

private fun FieldReader.otherDates() {
    day("mulai")
    dayOrNull("selesai")
    words("sumber")
    textIfPresent("catatan")
}

private fun FieldReader.holiday(): Holiday {
    val kind = oneOf("jenis", HOLIDAY_KINDS)
    oneOf("status_verifikasi", CHECKED)
    textIfPresent("catatan")
    return Holiday(stableId(), words("nama"), day("mulai"), day("selesai"), isJointLeave = kind == JOINT_LEAVE).also { checkRange(it.start, it.end, isOpen = false) }
}

private fun FieldReader.teachingWeeks(): TeachingWeeks {
    textIfPresent("catatan")
    val weeks = list("pekan") { TeachingWeek(small("nomor"), day("mulai")) }
    if (weeks.isEmpty() || weeks.withIndex().any { (index, week) -> week.number != index + 1 || weekday(week.monday) != MONDAY }) problem("pekan")
    return TeachingWeeks(
        weeks = weeks,
        skipped = if (has("dikecualikan")) list("dikecualikan") { SkippedWeek(day("mulai"), words("alasan")) } else emptyList(),
        utsWeek = integerOrNull("uts_pekan")?.let { small("uts_pekan") },
        uasWeek = integerOrNull("uas_pekan")?.let { small("uas_pekan") },
    )
}

/** An end is missing exactly when the event is marked as open. */
private fun FieldReader.checkRange(start: String, end: String?, isOpen: Boolean) {
    if ((end == null) != isOpen || end != null && end < start) problem("selesai")
}

private fun FieldReader.words(name: String): String = text(name).also { if (it.isEmpty()) problem(name) }

private fun FieldReader.small(name: String): Int =
    integerFrom(1, name).also { if (it > Int.MAX_VALUE) problem(name) }.coerceIn(0, Int.MAX_VALUE.toLong()).toInt()

private fun FieldReader.webAddress(name: String): String = text(name).also { if (Address.parse(it) == null) problem(name) }

private fun <T : Any> FieldReader.oneOf(name: String, known: Map<String, T>): T? = known[text(name)] ?: null.also { problem(name) }

private const val STAND_IN_DAY = "2000-01-01"

private fun FieldReader.day(name: String): String {
    val value = text(name)
    if (isRealDay(value)) return value
    problem(name)
    return STAND_IN_DAY
}

private fun FieldReader.dayOrNull(name: String): String? = if (textOrNull(name) == null) null else day(name)

/** Also refuses a day that does not exist: 1.2.0 takes "2026-13-40" and fails later, where the date is used. */
private fun isRealDay(text: String): Boolean {
    if (text.length != 10 || text.withIndex().any { (i, char) -> if (i == 4 || i == 7) char != '-' else char !in '0'..'9' }) return false
    if (text.substring(5, 7).toInt() !in 1..12) return false
    return parseDateKey(text).toString() == text
}

private fun isStudyYear(text: String): Boolean =
    text.length == 9 && text.withIndex().all { (i, char) -> if (i == 4) char == '/' else char in '0'..'9' }

/** Small letters and digits, in parts joined by single hyphens. */
private fun FieldReader.stableId(): String {
    val id = text("id")
    val isFine = id.split('-').all { part -> part.isNotEmpty() && part.all { it in 'a'..'z' || it in '0'..'9' } }
    if (!isFine) problem("id")
    return id
}
