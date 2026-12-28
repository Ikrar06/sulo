package dev.ikrar.sulo.core.remote

import dev.ikrar.sulo.core.calendar.BUNDLED_CALENDAR
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.platform.CachePolicy
import dev.ikrar.sulo.core.platform.HttpClient
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.request.TestClock
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.bool
import dev.ikrar.sulo.core.support.checkEach
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.double
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.int
import dev.ikrar.sulo.core.support.long
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.support.textOrNull
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonArray

/** Answers what it is told, and keeps what was asked. */
class PublicServer : HttpClient {
    var answer = HttpReply(HttpReplyKind.NETWORK_ERROR)
    val asked = mutableListOf<HttpRequest>()

    override suspend fun send(request: HttpRequest): HttpReply = answer.also { asked += request }
}

class PublicDataTest {
    private val vectors = coreVectors("calendar")

    private fun reply(index: Int): HttpReply {
        val answer = vectors.getValue("answers")[index]
        if (answer["status"].int == 0) return HttpReply(HttpReplyKind.NETWORK_ERROR)
        return HttpReply(HttpReplyKind.ANSWER, answer["status"].int, listOfNotNull(answer["modified"].textOrNull?.let { "last-modified" to it }).toMap(), answer["body"].text)
    }

    @Test
    fun theCalendarIsReadOnceADay() = vectors.checkEach("reads") { story, out ->
        val store = MemoryStore()
        val clock = TestClock(1_800_000_000)
        val server = PublicServer()
        val data = PublicData(Scheduler(server, store, clock, { 1.0 }), store, clock, { story["random"].double }, BUNDLED_CALENDAR.toString(), StoreTurn())
        runBlocking {
            for ((step, expected) in story["steps"].jsonArray.zip(out.jsonArray)) {
                clock.now += step["wait"].long
                server.answer = reply(step["answer"].int)
                assertEquals(expected["result"].text, data.refreshCalendar(step["opened"].bool).name.lowercase())
                assertEquals(expected["sent"].int, server.asked.size)
                assertEquals(expected["slot"], store.json("global:fetchSlot"))
                assertEquals(expected["state"], store.json(CALENDAR_FILE_KEY))
                assertEquals(expected["stored"].bool, CALENDAR_KEY in store.data)
                assertEquals(expected["year"].text to expected["revision"].long, data.calendar().let { it.year to it.revision })
            }
        }
        for (request in server.asked) {
            assertEquals("https://ikrar06.github.io/sulo-data/calendar/latest.json", request.url)
            assertFalse(request.sendsCookies)
            assertNull(request.body)
            assertEquals(CachePolicy.REVALIDATE, request.cache)
        }
    }

    @Test
    fun aDownloadFromBeforeTheAppWasUpdatedGivesWay() = runBlocking {
        val current = BUNDLED_CALENDAR.toString()
        val older = current.replace("2026/2027", "2025/2026")
        for (stored in listOf(older, current, "{}", "broken")) {
            val store = MemoryStore(mapOf(CALENDAR_KEY to stored))
            val clock = TestClock()
            val data = PublicData(Scheduler(PublicServer(), store, clock, { 1.0 }), store, clock, { 0.0 }, current, StoreTurn())
            assertEquals("2026/2027", data.calendar().year)
        }
    }

    @Test
    fun theDigest() {
        val sha = MessageDigest.getInstance("SHA-256")
        for (text in listOf("", "abc", "é✓😀") + (50..70).map { "x".repeat(it) } + (117..130).map { "ab".repeat(it) }) {
            assertEquals(sha.digest(text.toByteArray()).joinToString("") { "%02x".format(it) }, sha256Hex(text), "${text.length}")
        }
    }
}
