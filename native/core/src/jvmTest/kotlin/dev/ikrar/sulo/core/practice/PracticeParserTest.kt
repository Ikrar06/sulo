package dev.ikrar.sulo.core.practice

import dev.ikrar.sulo.core.html.buildTree
import dev.ikrar.sulo.core.html.elements
import dev.ikrar.sulo.core.moodle.Parsed
import dev.ikrar.sulo.core.moodle.parseCalendar
import dev.ikrar.sulo.core.moodle.parseCourseState
import dev.ikrar.sulo.core.moodle.parseCourses
import dev.ikrar.sulo.core.moodle.parseNotifications
import dev.ikrar.sulo.core.moodle.parseSession
import dev.ikrar.sulo.core.request.MoodleCalls
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Answers of a real Moodle, for a usual student, one without courses and one with very many. */
class PracticeParserTest {
    private fun <T : Any> Parsed<T>.fine(): T = assertNotNull(data, "$where: $errorcode $problems")

    /** Everything Sulo reads, with the words that depend on the language left out. */
    private suspend fun readAll(phone: Phone): List<Any?> {
        phone.clock.ahead += 900
        val first = phone.gate.callBatch(listOf(MoodleCalls.sessionTimeRemaining()))
        val session = parseSession(assertNotNull(first.results.singleOrNull(), "${first.logLine} ${first.detail}")).fine()
        val asked = listOf(
            MoodleCalls.calendarActionEvents(phone.clock.nowSeconds()), MoodleCalls.enrolledCourses(), MoodleCalls.popupNotifications(session.userId),
        )
        val (calendar, courses, notifications) = phone.gate.callBatch(asked).results
        val list = parseCourses(courses).fine()
        val states = list.chunked(6).flatMap { part ->
            phone.clock.ahead += 900
            phone.gate.callBatch(part.map { MoodleCalls.courseState(it.id) }).results.map { parseCourseState(it).fine() }
        }
        val events = parseCalendar(calendar).fine()
        val news = parseNotifications(notifications).fine()
        println("courses ${list.size}, events ${events.size}, notifications ${news.size}, items ${states.sumOf { it.items.size }}")
        println("modules ${states.flatMap { it.items }.map { it.module }.toSet()}, kinds ${news.map { "${it.component}/${it.eventType}" }.toSet()}")
        assertEquals(list.map { it.id }, states.map { it.courseId })
        return listOf(session.userId, events.map { listOf(it.id, it.module, it.dueAt, it.courseId, it.url) }, list.map { it.id }, states.map { state -> state.items.map { listOf(it.id, it.module, it.url) } })
    }

    /** The language is read while signing in, so changing it ends the session. */
    private fun speak(admin: PracticeSession, phone: Phone, language: String) {
        admin.press("sesi.bahasa", "akun" to "mahasiswa1", "bahasa" to language)
        phone.session.signIn()
    }

    @Test
    fun theLanguageOfSikolaChangesNothing() = practice { admin, phone ->
        admin.press("sesi.lonceng", "akun" to "mahasiswa1", "keadaan" to "lengkap")
        admin.press("skenario.semua_kabar", "akun" to "mahasiswa1")
        speak(admin, phone, "id")
        val indonesian = readAll(phone)
        speak(admin, phone, "en")
        assertEquals(indonesian, readAll(phone))
        val page = buildTree(phone.gate.fetchPage("/my/").html!!)
        assertTrue(page.elements("a").any { "/login/logout.php" in it.attributes["href"].orEmpty() })
    }

    @Test
    fun noCourses() = practice("mahasiswa3") { _, phone -> readAll(phone) }

    @Test
    fun veryManyCourses() = practice("mahasiswa4") { _, phone -> readAll(phone) }
}
