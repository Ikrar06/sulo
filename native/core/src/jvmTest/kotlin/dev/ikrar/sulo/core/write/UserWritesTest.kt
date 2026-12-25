package dev.ikrar.sulo.core.write

import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.platform.HttpClient
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.platform.PickedFile
import dev.ikrar.sulo.core.request.GateHost
import dev.ikrar.sulo.core.request.SikolaGate
import dev.ikrar.sulo.core.request.SikolaWriter
import dev.ikrar.sulo.core.request.TestClock
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.tasks.OwnTask
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** What a list of answers cannot show: a closed screen, two taps at once, a key that cannot be read. */
class UserWritesTest {
    private val handInStory = coreVectors("write").getValue("stories").jsonArray.first { it["in"]["name"].text == "hand in" }["in"]
    private val file = PickedFile("laporan.pdf", "application/pdf", 4, "r")
    private fun store() = MemoryStore(handInStory["store"].jsonObject.mapValues { it.value.toString() })
    private val answers = handInStory["steps"][0]["answers"].jsonArray.map {
        HttpReply(HttpReplyKind.ANSWER, it["status"].text.toInt(), mapOf("content-type" to it["type"].text), if (it["status"].text == "303") "" else it["body"].text)
    }

    private open class Host : GateHost {
        override suspend fun sesskey(): String? = "SESSKEY001"
        override suspend fun updateRequired(): Boolean = false
        override suspend fun waitBeforeConfirming() = Unit
        override suspend fun onSessionEnded(why: String) = Unit
    }

    private fun writes(store: MemoryStore, host: GateHost = Host(), send: suspend (HttpRequest) -> HttpReply): UserWrites {
        val http = object : HttpClient {
            override suspend fun send(request: HttpRequest) = send(request)
        }
        return UserWrites(SikolaWriter(SikolaGate(Scheduler(http, store, TestClock(), { 1.0 }), store, TestClock(), host)), store, TestClock(), StoreTurn())
    }

    @Test
    fun aClosedScreenDoesNotLeaveAFileHalfway() = runBlocking {
        val store = store()
        val uploading = CompletableDeferred<Unit>()
        val goOn = CompletableDeferred<Unit>()
        val finished = CompletableDeferred<Unit>()
        var sent = 0
        val writes = writes(store) {
            val answer = answers[sent++]
            if (it.upload != null) {
                uploading.complete(Unit)
                goOn.await()
            }
            if (sent == answers.size) finished.complete(Unit)
            answer
        }
        val screen = launch(Dispatchers.Default) { writes.handIn(4242, file) }
        uploading.await()
        assertTrue(writes.wasInterrupted(4242))
        screen.cancelAndJoin()
        goOn.complete(Unit)
        withTimeout(5_000) { finished.await() }
        // The queue is free again only after the mark is gone.
        writes.forgetInterrupted(0)
        assertFalse(writes.wasInterrupted(4242))
        assertEquals(answers.size, sent)
    }

    @Test
    fun aSecondTapWaitsForTheFirst() = runBlocking {
        var sent = 0
        val writes = writes(store()) { answers.getOrElse(sent++) { HttpReply(HttpReplyKind.NETWORK_ERROR) } }
        val first = async(start = CoroutineStart.UNDISPATCHED) { writes.handIn(4242, file) }
        val second = async(start = CoroutineStart.UNDISPATCHED) { writes.handIn(4242, file) }
        assertEquals(HandInKind.SUBMITTED, first.await().kind)
        assertEquals(HandInKind.FAILED, second.await().kind)
    }

    @Test
    fun aKeyThatCannotBeReadEndsTheActionOnly() = runBlocking {
        val broken = object : Host() {
            override suspend fun sesskey(): String = error("the key store is locked")
        }
        val store = store()
        val writes = writes(store, broken) { error("nothing may be sent") }
        assertEquals(HandInResult(HandInKind.FAILED, why = "threw"), writes.handIn(4242, file))
        assertEquals(WriteResult.FAILED, writes.markCompletion(1, isDone = true))
        assertFalse(writes.wasInterrupted(4242))
    }

    @Test
    fun aHandInCutOffIsRememberedUntilItWasTold() = runBlocking {
        val store = store()
        store.set("u:7:sikolaWrites", """{"noCompletion":[55],"calendar":{},"submitting":{"cmid":30,"at":5}}""")
        val writes = writes(store) { error("nothing may be sent") }
        assertTrue(writes.wasInterrupted(30))
        writes.forgetInterrupted(31)
        assertTrue(writes.wasInterrupted(30))
        writes.forgetInterrupted(30)
        assertFalse(writes.wasInterrupted(30))
        assertEquals("55", store.json("u:7:sikolaWrites")["noCompletion"][0].text)
    }

    @Test
    fun whichAddedTasksAnEditTouched() {
        val (a, b, c) = listOf(-1L, -2L, -3L).map { OwnTask(it, "x", createdAt = 0) }
        val renamed = b.copy(title = "Baru")
        val savedAgain = b.copy()
        assertEquals(listOf(OwnTaskEdit(b, renamed), OwnTaskEdit(null, c)), ownTaskChanges(listOf(a, b), listOf(a, renamed, c)))
        assertEquals(listOf(OwnTaskEdit(b, null)), ownTaskChanges(listOf(a, b), listOf(a)))
        assertEquals(listOf(OwnTaskEdit(b, savedAgain)), ownTaskChanges(listOf(a, b), listOf(a, savedAgain)))
        assertEquals(emptyList(), ownTaskChanges(listOf(a), listOf(a)))
    }
}
