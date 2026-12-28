package dev.ikrar.sulo.core.remote

import dev.ikrar.sulo.core.calendar.BUNDLED_CALENDAR
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.platform.CachePolicy
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.request.TestClock
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.assertSame
import dev.ikrar.sulo.core.support.bool
import dev.ikrar.sulo.core.support.checkEach
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.double
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.int
import dev.ikrar.sulo.core.support.long
import dev.ikrar.sulo.core.support.plain
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.support.textOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonArray

private const val START = 1_800_000_000L

class ConfigReadTest {
    private val vectors = coreVectors("status")

    private fun reply(index: Int): HttpReply {
        val answer = vectors.getValue("answers")[index]
        if (answer["status"].int == 0) return HttpReply(HttpReplyKind.NETWORK_ERROR)
        return HttpReply(HttpReplyKind.ANSWER, answer["status"].int, listOfNotNull(answer["modified"].textOrNull?.let { "last-modified" to it }).toMap(), answer["body"].text)
    }

    private class Phone(val store: MemoryStore = MemoryStore(), random: Double = 0.0) {
        val clock = TestClock(START)
        val server = PublicServer()
        val data = PublicData(Scheduler(server, store, clock, { 1.0 }), store, clock, { random }, BUNDLED_CALENDAR.toString(), StoreTurn())
    }

    @Test
    fun theSameReadsAndTheSameConfigInForce() = vectors.checkEach("configs") { story, out ->
        val phone = Phone(random = story["random"].double)
        runBlocking {
            for ((step, expected) in story["steps"].jsonArray.zip(out.jsonArray)) {
                phone.clock.now += step["wait"].long
                phone.server.answer = reply(step["answer"].int)
                assertSame(expected["inForce"], phone.data.refreshConfig(step["opened"].bool))
                assertEquals(expected["sent"].int, phone.server.asked.size)
                assertEquals(expected["state"], phone.store.json(CONFIG_FILE_KEY))
                assertEquals(expected["stored"].plain(), phone.store.json(REMOTE_CONFIG_KEY).plain())
            }
        }
        for (request in phone.server.asked) {
            assertEquals("https://ikrar06.github.io/sulo-data/config.json", request.url)
            assertFalse(request.sendsCookies)
            assertNull(request.body)
            assertEquals(CachePolicy.REVALIDATE, request.cache)
        }
    }

    /** What is stored but unreadable means off. The same file must bring it back, although its digest is known. */
    @Test
    fun aBrokenStoredConfigIsReadAgain() = runBlocking {
        val phone = Phone()
        phone.server.answer = reply(0)
        assertTrue(phone.data.refreshConfig(isOpened = true).enabled)
        phone.store.set(REMOTE_CONFIG_KEY, "{\"enabled\":")
        assertFalse(readRemoteConfig(phone.store).enabled)
        phone.clock.now += 60
        assertTrue(phone.data.refreshConfig(isOpened = false).enabled)
        assertTrue(readRemoteConfig(phone.store).enabled)
    }

    @Test
    fun aBrokenStoredConfigStaysOffWhileNothingAnswers() = runBlocking {
        val phone = Phone(MemoryStore(mapOf(REMOTE_CONFIG_KEY to "x")))
        assertFalse(phone.data.refreshConfig(isOpened = true).enabled)
        assertFalse(readRemoteConfig(phone.store).enabled)
    }
}
