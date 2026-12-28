package dev.ikrar.sulo.core.write

import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.platform.HttpClient
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.platform.PickedFile
import dev.ikrar.sulo.core.request.BACKOFF_KEY
import dev.ikrar.sulo.core.request.BUDGET_KEY
import dev.ikrar.sulo.core.request.GateHost
import dev.ikrar.sulo.core.request.SikolaGate
import dev.ikrar.sulo.core.request.SikolaWriter
import dev.ikrar.sulo.core.request.TestClock
import dev.ikrar.sulo.core.request.reply
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.tasks.OwnTask
import dev.ikrar.sulo.core.time.localDate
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** What a list of answers cannot show: a closed screen, two taps at once, a key that cannot be read. */
class UserWritesTest {
    private val handInStory = coreVectors("hand-in").getValue("stories").jsonArray.first { it["in"]["name"].text == "one file" }["in"]
    private val order = HandInOrder(listOf(PickedFile("laporan.pdf", "application/pdf", 3, "r")))
    private fun store() = MemoryStore(handInStory["store"].jsonObject.mapValues { it.value.toString() } + ("global:prefs" to """{"doneToSikola":true}"""))
    private val answers = handInStory["steps"][0]["answers"].jsonArray.map(::reply)
    private val failed = HandInAnswer.Problem(HandInProblem.FAILED)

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
        val saving = CompletableDeferred<Unit>()
        val goOn = CompletableDeferred<Unit>()
        val finished = CompletableDeferred<Unit>()
        var sent = 0
        val writes = writes(store) {
            val answer = answers[sent++]
            if (it.body.orEmpty().contains("savesubmission")) {
                saving.complete(Unit)
                goOn.await()
            }
            if (sent == answers.size) finished.complete(Unit)
            answer
        }
        val screen = launch(Dispatchers.Default) { writes.handIn(4242, order) }
        saving.await()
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
        val first = async(start = CoroutineStart.UNDISPATCHED) { writes.handIn(4242, order) }
        val second = async(start = CoroutineStart.UNDISPATCHED) { writes.handIn(4242, order) }
        assertEquals(HandInAnswer.HandedIn, first.await())
        assertEquals(failed, second.await())
    }

    @Test
    fun aKeyThatCannotBeReadEndsTheActionOnly() = runBlocking {
        val broken = object : Host() {
            override suspend fun sesskey(): String = error("the key store is locked")
        }
        val store = store()
        val writes = writes(store, broken) { error("nothing may be sent") }
        assertEquals(failed, writes.handIn(4242, order))
        assertEquals(WriteResult.FAILED, writes.markCompletion(4243, isDone = true))
        assertFalse(writes.wasInterrupted(4242))
    }

    /** The day is used up and the loop guard paused Sulo: a hand-in still goes through, and nothing else does. */
    @Test
    fun handingInHasNoQuota() = runBlocking {
        val store = store()
        val full = """{"date":"${TestClock().localDate()}","used":150,"bySource":{"manual":150},"calls":1000,"recent":[1],"pausedUntil":${TestClock().now + 900}}"""
        store.set(BUDGET_KEY, full)
        val sent = mutableListOf<HttpRequest>()
        val writes = writes(store) { sent += it; answers[sent.size - 1] }
        assertEquals(HandInAnswer.HandedIn, writes.handIn(4242, order))
        val noted = full.replace("\"manual\":150", "\"manual\":150,\"submit\":${answers.size}")
        assertEquals(Json.parseToJsonElement(noted), store.json(BUDGET_KEY))
        assertEquals(sent.map { if (it.upload != null) 240_000 else 20_000 }, sent.map { it.timeoutMs })
        assertEquals(1, sent.count { it.upload != null })

        assertEquals(WriteResult.FAILED, writes.markCompletion(4243, isDone = true))
        assertEquals(answers.size, sent.size)
    }

    @Test
    fun onlyAnUploadMayRunOutOfTimeWithoutAPause() = runBlocking {
        val upload = answers.indices.first { uploadAt(it) }
        for (at in listOf(0, upload)) {
            val store = store()
            var sent = 0
            val writes = writes(store) { if (sent++ == at) HttpReply(HttpReplyKind.TIMEOUT) else answers[sent - 1] }
            assertEquals(failed, writes.handIn(4242, order))
            assertEquals(at != upload, store.data[BACKOFF_KEY].orEmpty().contains("\"failures\":1"), "request $at")
        }
    }

    /** Whether the hand-in's request number [at] carries the file. */
    private suspend fun uploadAt(at: Int): Boolean {
        val sent = mutableListOf<HttpRequest>()
        writes(store()) { sent += it; answers[sent.size - 1] }.handIn(4242, order)
        return sent[at].upload != null
    }

    /** Known before SIKOLA is asked anything. The extension has no such limit of its own. */
    @Test
    fun whatSuloDoesNotCarryNeverLeaves() = runBlocking {
        val writes = writes(store()) { error("nothing may be sent") }
        fun files(vararg files: Pair<String, Long>) = HandInOrder(files.map { (name, size) -> PickedFile(name, "", size, "r") })
        val over = files("a.pdf" to 1, "b.pdf" to SUBMIT_MAX_BYTES + 1)
        assertEquals(HandInAnswer.Problem(HandInProblem.OVER_SULO, listOf(1)), writes.handIn(4242, over))
        assertEquals(HandInAnswer.Problem(HandInProblem.BAD_NAME, listOf(0)), writes.handIn(4242, files("a/b.pdf" to 1, "c.pdf" to 1)))
        val many = files(*Array(HAND_IN_MAX_FILES + 1) { "$it.pdf" to 1L })
        assertEquals(HandInAnswer.Problem(HandInProblem.TOO_MANY), writes.handIn(4242, many))
    }

    @Test
    fun aFileThatIsGoneIsNamed() = runBlocking {
        val store = store()
        var sent = 0
        val writes = writes(store) { if (it.upload != null) HttpReply(HttpReplyKind.FILE_UNREADABLE) else answers[sent++] }
        assertEquals(HandInAnswer.Problem(HandInProblem.UNREADABLE, listOf(0)), writes.handIn(4242, order))
        assertFalse(writes.wasInterrupted(4242))
        // The phone's own trouble is not SIKOLA's: no pause.
        assertFalse(store.data[BACKOFF_KEY].orEmpty().contains("\"failures\":1"))
    }

    /** From the save on, an error of the phone means that nobody knows; before it, that nothing happened. */
    @Test
    fun anErrorAfterTheSaveLeavesTheMark() = runBlocking {
        val keys = object : Host() {
            var left = Int.MAX_VALUE
            override suspend fun sesskey(): String = if (left-- > 0) "SESSKEY001" else error("the key store is locked")
        }
        for ((left, isKnown) in listOf(1 to true, 2 to false, answers.size - 2 to false)) {
            keys.left = Int.MAX_VALUE
            val store = store()
            var sent = 0
            val writes = writes(store, keys) { request ->
                if (sent == left) keys.left = 0
                answers[sent++].also { check(request.url.isNotEmpty()) }
            }
            val answer = writes.handIn(4242, order)
            assertEquals(if (isKnown) failed else HandInAnswer.CutOff(listOf(StoredFile("laporan.pdf", 3))), answer, "after $left")
            assertEquals(!isKnown, writes.wasInterrupted(4242))
        }
    }

    @Test
    fun aHandInCutOffIsRememberedUntilItWasTold() = runBlocking {
        val store = store()
        store.set("u:7:sikolaWrites", """{"noCompletion":[55],"calendar":{},"submitting":{"cmid":30,"at":5}}""")
        val writes = writes(store) { error("nothing may be sent") }
        assertTrue(writes.wasInterrupted(30))
        assertFalse(writes.wasTakingBack(30))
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
