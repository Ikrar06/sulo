package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.calendar.AcademicCalendar
import dev.ikrar.sulo.core.courses.parseCourseName
import dev.ikrar.sulo.core.model.CourseRecord
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.shared.AccountStatus
import dev.ikrar.sulo.shared.ClassSlot
import dev.ikrar.sulo.shared.StudyFacts
import dev.ikrar.sulo.shared.StudyRecord
import dev.ikrar.sulo.shared.creditLabel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest

private const val AT = 1_798_000_000L

private class Kept(vararg pairs: Pair<String, String>) : KeyValueStore {
    private val all = pairs.toMap().toMutableMap()
    override suspend fun get(key: String): String? = all[key]
    override suspend fun set(key: String, value: String) { all[key] = value }
    override suspend fun remove(keys: List<String>) { all -= keys.toSet() }
    override suspend fun keys(prefix: String): List<String> = all.keys.filter { it.startsWith(prefix) }
}

private fun answer(id: String, data: String) =
    "neosia:snap:$id" to """{"endpoint":"$id","v":2,"data":$data,"changedAt":$AT,"seenAt":$AT,"unknownShapeAt":null}"""

private val ON = "global:neosia" to """{"enabled":true,"changedAt":$AT}"""
private val TRANSCRIPT = answer(
    "getTranskripMahasiswa",
    """{"transkrip":[
        {"kode_mata_kuliah":"23D01110103","nama_mata_kuliah":"KALKULUS DASAR","sks":"3","id_semester":9,"nilai_huruf":"A-","is_used":1},
        {"kode_mata_kuliah":"23U02130102","nama_mata_kuliah":"KOMUNIKASI DAN KERJASAMA","sks":2,"id_semester":10,"nilai_huruf":"B","is_used":1}],
        "current_indeks_prestasi":{"indeks_prestasi_kumulatif":"3,45","jumlah_sks":5}}""",
)
private val KRS = answer(
    "belanja_krs",
    """{"kartu_rencana_studi":{"is_approved":false,"is_current":true,"kelas_kuliahs":[
        {"nama":"A","sks":3,"mata_kuliah":{"kode":"23D01110402","nama_resmi":"STATISTIKA"},"dosens":[{"nama":"Dr. Contoh Satu"}],
         "jadwal_kuliahs":[{"day_of_week":1,"start_time":"08:00:00","end_time":"10:30:00","ruang":{"nama":"A1"}}]},
        {"nama":"B","sks":2,"mata_kuliah":{"kode":"23D01110502","nama_resmi":"GEOLOGI"},
         "jadwal_kuliahs":[{"day_of_week":7,"start_time":"13:00:00","end_time":"14:40:00","ruang":null}]}]}}""",
)
private val WINDOW = answer("checkJadwalBelanjaKRS", """{"prodiSemesterJadwalKrses":[{"tanggal_mulai":"2027-01-04","tanggal_berakhir":"2027-02-12"}]}""")

class LiveStudyTest {
    private val statistics = "Statistika A [23D01110402]".let { CourseRecord(4, it, it, 0, 0, parseCourseName(it), inProgress = true, past = false, 3, emptyList(), null, null, null) }

    private val dates = AcademicCalendar("2026/2027", 1, "2027-06-30", "2026-07-01", "", "", "", emptyList(), emptyList(), null, null)

    @Test
    fun whoNeverConnectedAnythingIsToldNothing() = runTest {
        val kept = readStudy(Kept(TRANSCRIPT, KRS))
        assertEquals(StudyRecord(), recordOf(kept))
        assertEquals(StudyFacts(), factsOf(kept, dates, "2026-12-28"))
        assertEquals(AccountStatus.NOT_CONNECTED to AccountStatus.NOT_CONNECTED, kept.neosiaStatus to kept.sipakamaseStatus)
    }

    @Test
    fun theTranscriptComesAsNeosiaCountsIt() = runTest {
        val record = recordOf(readStudy(Kept(ON, TRANSCRIPT, KRS)))
        assertEquals(345 to 5, record.gpa to record.creditsDone)
        assertEquals(AT, record.neosiaAt)
        assertEquals(listOf("Kalkulus Dasar" to "A-", "Komunikasi dan Kerjasama" to "B"), record.transcript.map { it.name to it.letter })
        assertEquals(listOf("Statistika" to 3, "Geologi" to 2), record.enrolled.map { it.name to it.credits })
        assertEquals(2, record.mkpk?.inTranscript)
        assertNull(record.mkpk?.notConverted, "SIPAKAMASE was never read, which is not zero")
    }

    @Test
    fun whatNeosiaDidNotSayIsNotClaimed() = runTest {
        val open = factsOf(readStudy(Kept(ON, WINDOW)), dates, "2027-01-10").krs
        assertEquals(listOf(null, null, null), listOf(open?.chosen, open?.paid, open?.survey))
        val sent = factsOf(readStudy(Kept(ON, WINDOW, KRS)), dates, "2027-01-10").krs
        assertEquals(listOf(true, true, false), listOf(sent?.chosen, sent?.sent, sent?.approved))
    }

    @Test
    fun aClassGoesToItsCourseOrWaitsToBeLinked() = runTest {
        val kept = readStudy(Kept(ON, KRS))
        val timetable = timetableOf(kept, listOf(statistics))
        val course = timetable.on(coursesOf(listOf(statistics)).single())
        assertEquals(listOf(ClassSlot(day = 0, start = 480, end = 630, room = "A1")), course.slots)
        assertEquals("Dr. Contoh Satu" to 3, course.lecturer to course.credits)
        assertEquals(listOf(Triple("Geologi", 6, false)), timetable.loose.map { Triple(it.name, it.slots.single().day, it.settled) })
    }

    @Test
    fun whatTheStudentLinkedStays() = runTest {
        val linked = Kept(ON, KRS, "neosia:courseMap" to """{"23D01110502":4,"23D01110402":null}""")
        val timetable = timetableOf(readStudy(linked), listOf(statistics))
        assertEquals(listOf(6), timetable.on(coursesOf(listOf(statistics)).single()).slots.map { it.day })
        assertEquals(listOf("Statistika" to true), timetable.loose.map { it.name to it.settled })
    }

    @Test
    fun partsOfACreditAreWritten() {
        assertEquals(listOf("2", "1,75", "1,5", "0,58"), listOf(2.0, 1.75, 1.5, 0.58).map(::creditLabel))
    }
}
