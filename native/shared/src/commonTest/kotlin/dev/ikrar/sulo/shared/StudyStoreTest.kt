package dev.ikrar.sulo.shared

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class StudyStoreTest {
    private val zone = TimeZone.of("Asia/Makassar")
    private val now = LocalDateTime.parse("2026-11-16T13:48").toInstant(zone).epochSeconds
    private val drawn = sampleRecord(now, SampleStart.FULL)

    private fun TestScope.store(record: StudyRecord? = drawn, shown: Boolean = true): StudyStore {
        val cover = GradeCover().apply { if (shown) toggle() }
        return StudyStore({ now }, zone, record, backgroundScope, cover)
    }

    private fun course(name: String, letter: String?, semester: String? = "1", credits: Int = 3, counted: Boolean = true) =
        GradedCourse(name, name, credits, letter, semester, counted)

    @Test
    fun theLettersWeighWhatTheyDid() {
        assertEquals(listOf(400, 375, 350, 300, 275, 250, 200, 100, 0), StudyTexts.letters.map { averageOf(listOf(3 to it)) })
        assertEquals(375, averageOf(listOf(2 to " a- ")))
        assertNull(averageOf(listOf(3 to "T", 3 to null, 0 to "A")))
        // Rounded once, at the end, half upwards: 3,5378 and 3,625.
        assertEquals(354, drawn.transcript.average())
        assertEquals(363, averageOf(listOf(1 to "A-", 1 to "B+")))
        assertEquals("3,05", gradeLabel(305))
    }

    @Test
    fun theThreeLinesStayTightAndNeverPassFour() {
        assertEquals(listOf("3,4", "3,5", "3,6"), axisOf(listOf(342, 348, 354)).labels)
        assertEquals(listOf("3,8", "3,9", "4,0"), axisOf(listOf(392, 400)).labels)
        assertEquals(listOf("3,00", "3,25", "3,50"), axisOf(listOf(302, 345)).labels)
        assertEquals(listOf("2,0", "3,0", "4,0"), axisOf(listOf(210, 390)).labels)
        assertEquals(listOf("0,0", "2,0", "4,0"), axisOf(listOf(0, 400)).labels)
        assertEquals(listOf("3,8", "3,9", "4,0"), axisOf(emptyList()).labels)
        assertEquals(0.5f, axisOf(listOf(342, 354)).share(350))
        // Whatever the grades, every point lies between the lines.
        for (low in 0..400 step 7) for (high in low..400 step 9) axisOf(listOf(low, high)).let { assertTrue(it.low <= low && it.high >= high && it.high <= 400, "$low $high $it") }
    }

    @Test
    fun asDrawn() = runTest {
        val s = store().current()
        assertEquals(StudyShow.READY, s.shows)
        assertEquals(listOf("3,54", "86 dari 144 SKS lulus", "Sisa masa studi 10 semester", "Sekarang semester 5 dari maksimal 14"), listOf(s.average, s.credits, s.left, s.leftMore))
        assertEquals(listOf("3,42", "3,55", "3,48", "3,70"), s.semesters.map { it.average })
        // The line is the IPK so far, not the IPS of each. Figma says 3,49 in the second, which no letters give.
        assertEquals(listOf("3,42", "3,48", "3,48", "3,54"), s.semesters.map { it.point?.label })
        assertEquals(listOf(false, false, false, true), s.semesters.map { it.chosen })
        assertEquals("4 semester, data 14 November", s.count)
        assertEquals(listOf("Semester 4", "IPS 3,70 dari 22 SKS", "8 mata kuliah"), s.open?.run { listOf(title, line, count) })
        assertEquals(listOf("Di transkrip 8 SKS", "Semester ini 3 SKS", "Belum di NEOSIA 2 SKS", "Belum dikonversi 4 SKS"), s.mkpk?.lines?.map { "${it.label} ${it.value}" })
        assertEquals("26 mata kuliah", s.mkpk?.offered)
        assertEquals("Dari NEOSIA dan SIPAKAMASE. Pastikan lagi ke dosen PA atau prodimu.", s.source)
        assertEquals("", s.chartNote)
        assertFalse(s.narrow)
        assertEquals(StudyLine("Kimia Dasar", "3 SKS, semester 1"), s.improvable.single().run { StudyLine(name, credits) })
    }

    @Test
    fun whileCoveredNoGradeIsAnywhere() = runTest {
        val store = store(shown = false)
        val s = store.current()
        assertTrue(s.covered)
        // Everything the page holds, the words for a screen reader included.
        val all = s.toString()
        listOf("3,54", "3,42", "3,70", "A-", "B+", "Kimia Dasar, 3 SKS, nilai C").forEach { assertFalse(it in all, it) }
        assertTrue(s.semesters.all { it.point == null && it.average.isEmpty() })
        assertTrue(s.improvable.isEmpty() && s.improvableCount.isEmpty() && s.simulation.repeats.isEmpty())
        assertEquals("IPK disembunyikan", s.spokenAverage)
        assertEquals("22 SKS", s.open?.line)
        // Credits and the time that is left give no grade away.
        assertEquals(listOf("86 dari 144 SKS lulus", "Sisa masa studi 10 semester"), listOf(s.credits, s.left))
        store.toggle()
        assertEquals("3,54", store.current().average)
    }

    @Test
    fun oneCoverForHariIniAndStudi() = runTest {
        val cover = GradeCover()
        val study = StudyStore({ now }, zone, drawn, backgroundScope, cover)
        runCurrent()
        cover.toggle()
        runCurrent()
        assertFalse(study.current().covered)
    }

    @Test
    fun anotherSemesterCanBeOpened() = runTest {
        val store = store()
        store.choose("1")
        assertEquals("Semester 1", store.current().open?.title)
        assertEquals(listOf(true, false, false, false), store.current().semesters.map { it.chosen })
        store.choose("nowhere")
        assertEquals("Semester 4", store.current().open?.title)
    }

    @Test
    fun manySemestersOnlyShowNumbers() = runTest {
        val s = store(sampleRecord(now, SampleStart.TEN)).current()
        assertTrue(s.narrow)
        assertEquals((1..10).map { "$it" }, s.semesters.map { it.number })
        assertEquals("144 dari 144 SKS lulus", s.credits)
    }

    @Test
    fun whatNeosiaDoesNotCountIsShownButNotSummed() = runTest {
        val s = store(
            StudyRecord(
                neosiaAt = now, gpa = 300, transcript = listOf(
                    course("A1", "A", "9"), course("B1", "E", "10", counted = false), course("C1", null, "10"),
                    course("D1", "B", null).copy(transfer = true),
                ),
            ),
        ).current()
        // "10" comes after "9".
        assertEquals(listOf("9", "10"), s.semesters.map { it.id })
        assertEquals(listOf("4,00", "4,00"), s.semesters.map { it.point?.label })
        assertEquals(listOf("Tidak dihitung", ""), s.open?.rows?.map { it.note })
        assertEquals(listOf("E", "-"), s.open?.rows?.map { it.letter })
        assertEquals(listOf("Tanpa semester", "Alih kredit"), s.loose?.run { listOf(title, rows.single().note) })
        assertEquals("6 dari 144 SKS lulus", s.credits)
        // 3,50 by Sulo's sum, 3,00 by NEOSIA's: NEOSIA's stands on top, and the line says why it ends elsewhere.
        assertEquals("3,00", s.average)
        assertEquals(StudyTexts.CHART_NOTE, s.chartNote)
        assertEquals(listOf("", "", null), listOf(s.left, s.leftMore, s.mkpk))
        assertTrue(s.improvable.isEmpty())
    }

    @Test
    fun theSimulationStartsWithoutAnyGrade() = runTest {
        val store = store()
        val first = store.current().simulation
        assertEquals(listOf("11 SKS", "3,54", "Pilih nilai untuk mulai"), listOf(first.credits, first.average, first.change))
        assertFalse(first.changed)
        listOf("1" to "A", "3" to "A-", "6" to "A", "5" to "A").forEach { (id, letter) -> store.grade(id, letter) }
        val then = store.current().simulation
        assertEquals(listOf("3,58", "Naik 0,04 dari IPK sekarang"), listOf(then.average, then.change))
        assertTrue(then.changed)
        // What was really earned stays what it is.
        assertEquals("3,54", store.current().average)
        listOf("1", "3", "6", "5").forEach { store.grade(it, "C") }
        assertEquals("Turun 0,18 dari IPK sekarang", store.current().simulation.change)
        store.reset()
        assertEquals(first, store.current().simulation)
    }

    @Test
    fun coursesCanBeAddedRepeatedAndTakenAway() = runTest {
        val store = store()
        store.add("  Statistika Lanjut ", 2)
        store.add("", 3)
        assertEquals(listOf("Statistika Lanjut", "Mata kuliah lain"), store.current().simulation.courses.takeLast(2).map { it.name })
        assertEquals("16 SKS", store.current().simulation.credits)
        val chemistry = store.current().simulation.repeats.single()
        store.repeat(chemistry.id)
        store.repeat(chemistry.id)
        assertTrue(store.current().simulation.repeats.isEmpty())
        val again = store.current().simulation.courses.last()
        assertTrue(again.repeats)
        // Without a new letter the old one still counts; with one it does not.
        assertEquals("3,54", store.current().simulation.average)
        store.grade(again.id, "A")
        assertEquals("3,61", store.current().simulation.average)
        store.remove(again.id)
        assertEquals("3,54", store.current().simulation.average)
        assertNotNull(store.current().simulation.repeats.singleOrNull())
    }

    @Test
    fun aCoveredSimulationTellsNothing() = runTest {
        val store = store(shown = false)
        store.grade("1", "A")
        val s = store.current().simulation
        assertEquals(listOf("", ""), listOf(s.average, s.change))
        // The letter was the student's own guess.
        assertEquals("A", s.courses.first().letter)
        assertTrue("NEOSIA 14 November" in s.note && "konfirmasi ke PA atau KPS" in s.note)
    }

    @Test
    fun nothingReadIsNotTheSameAsLoading() = runTest {
        assertEquals(StudyShow.LOADING, store(null).current().shows)
        assertEquals(StudyShow.NONE_YET, store(StudyRecord()).current().shows)
        assertEquals(StudyShow.NONE_YET, store(StudyRecord(neosiaAt = now)).current().shows)
        val store = store(null)
        store.load(drawn)
        assertEquals(StudyShow.READY, store.current().shows)
        assertEquals(4, store.current().simulation.courses.size)
    }
}
