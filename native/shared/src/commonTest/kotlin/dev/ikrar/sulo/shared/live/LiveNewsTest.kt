package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.model.Change
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.model.ChangeLogEntry
import dev.ikrar.sulo.core.model.KeptNotification
import dev.ikrar.sulo.shared.News
import dev.ikrar.sulo.shared.NewsKind
import dev.ikrar.sulo.shared.NewsTexts
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val AT = 1_795_000_000L

class LiveNewsTest {
    private fun told(change: Change): List<News> =
        newsOf(listOf(ChangeLogEntry("x", AT, change, notify = true, seen = false, opens = 0)), KeptTasks(), TimeZone.UTC)

    private fun note(subject: String) = KeptNotification(1, subject, "mod_forum", "posts", AT, read = false, contexturl = "https://contoh.test/forum")

    @Test
    fun everyKindHasASentence() {
        for (kind in ChangeKind.entries) {
            for (name in listOf("Contoh", null)) {
                val news = told(Change(kind, name = name, toName = name, notification = name?.let(::note))).single()
                assertTrue(NewsTexts.title(news).isNotBlank(), "$kind, $name")
            }
        }
    }

    @Test
    fun aMeetingWithoutPointsIsNeverCalledAbsent() {
        val news = told(Change(ChangeKind.NO_POINTS)).single()
        assertEquals("Ada presensi tanpa poin", NewsTexts.title(news))
        assertFalse("hadir" in NewsTexts.title(news))
    }

    @Test
    fun aQuizIsATaskAndAFileIsMaterial() {
        assertEquals(NewsKind.TASK, told(Change(ChangeKind.ADDED, module = "quiz", name = "Kuis 1")).single().kind)
        assertEquals(NewsKind.MATERIAL, told(Change(ChangeKind.ADDED, module = "resource", name = "Bab 1")).single().kind)
    }

    @Test
    fun newsOfACourseThatIsNotKeptIsLeftOutUnlessAnotherSiteTellsIt() {
        assertEquals(emptyList(), told(Change(ChangeKind.ADDED, courseId = 9, module = "resource", name = "Bab 1")))
        assertEquals("", told(Change(ChangeKind.NEOSIA_GRADE, courseId = 9, name = "Etika")).single().course)
    }

    @Test
    fun sikolasOwnSentenceAboutAGradeIsNotRepeated() {
        val news = told(Change(ChangeKind.GRADE_FEEDBACK, notification = note("Someone has given feedback"))).single()
        assertEquals("Nilai baru keluar", NewsTexts.title(news))
        assertEquals("https://contoh.test/forum", news.link)
    }

    @Test
    fun aMovedDateOpensItsLastDay() {
        val news = told(Change(ChangeKind.CALENDAR_MOVED, name = "Pengisian KRS", startDay = "2027-01-03", endDay = "2027-02-12")).single()
        assertEquals("Kalender akademik, sampai 12 Februari", NewsTexts.line(news, "", 1_799_000_000, TimeZone.UTC))
    }

    @Test
    fun theNewStatusIsTold() {
        val news = told(Change(ChangeKind.ACTIVITY_STATUS, name = "Magang", toName = "Disetujui")).single()
        assertEquals("Status Magang berubah" to "Dari SIPAKAMASE, sekarang Disetujui", NewsTexts.title(news) to NewsTexts.line(news, "", AT, TimeZone.UTC))
    }
}
