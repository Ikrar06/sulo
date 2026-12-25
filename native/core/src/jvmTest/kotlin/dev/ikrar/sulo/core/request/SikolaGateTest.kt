package dev.ikrar.sulo.core.request

import dev.ikrar.sulo.core.model.ClientRefusal
import dev.ikrar.sulo.core.net.Domain
import dev.ikrar.sulo.core.net.Outgoing
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.platform.HttpClient
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.remote.REMOTE_CONFIG_KEY
import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.int
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/** What input and output alone cannot show: order, cancellation, and a restart. */
class SikolaGateTest {
    private val fine = HttpReply(
        HttpReplyKind.ANSWER, 200, mapOf("content-type" to "application/json"),
        """[{"error":false,"data":{"userid":7,"timeremaining":100}}]""",
    )
    private val ask = listOf(MoodleCalls.sessionTimeRemaining())

    private object Host : GateHost {
        override suspend fun sesskey(): String = "SESSKEY001"
        override suspend fun updateRequired(): Boolean = false
        override suspend fun waitBeforeConfirming() = Unit
        override suspend fun onSessionEnded(why: String) = Unit
    }

    private fun gate(store: MemoryStore, clock: TestClock = TestClock(), send: suspend (HttpRequest) -> HttpReply): SikolaGate {
        val http = object : HttpClient {
            override suspend fun send(request: HttpRequest) = send(request)
        }
        return SikolaGate(Scheduler(http, store, clock, { 1.0 }), store, clock, Host)
    }

    @Test
    fun neverTwoAtOnceHoweverManyAsk() = runBlocking {
        val active = AtomicInteger()
        val most = AtomicInteger()
        val store = MemoryStore()
        val gate = gate(store) {
            most.accumulateAndGet(active.incrementAndGet(), ::maxOf)
            delay(2)
            active.decrementAndGet()
            fine
        }
        // Grade pages do not count for the loop guard, so all of them are really sent.
        val options = RequestOptions(dev.ikrar.sulo.core.model.RequestSource.ASSIGN)
        val outcomes = List(60) { async(Dispatchers.Default) { gate.callBatch(ask, options) } }.awaitAll()
        assertTrue(outcomes.all { it.kind == OutcomeKind.OK })
        assertEquals(1, most.get())
        assertEquals(60, store.json(BUDGET_KEY)["used"].int)
    }

    @Test
    fun inTheOrderTheyWereAsked() = runBlocking {
        val sent = mutableListOf<Int>()
        val gate = gate(MemoryStore()) { request ->
            sent += Regex("\"courseid\":(\\d+)").find(request.body!!)!!.groupValues[1].toInt()
            delay(1)
            fine
        }
        List(9) { i -> async(start = CoroutineStart.UNDISPATCHED) { gate.callBatch(listOf(MoodleCalls.courseState(i.toLong()))) } }.awaitAll()
        assertEquals((0 until 9).toList(), sent)
    }

    /** SIKOLA ends the user's session when a request is cut off, so a closed screen must not reach it. */
    @Test
    fun aCancelledCallerDoesNotCutTheRequest() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val answer = CompletableDeferred<HttpReply>()
        val finished = CompletableDeferred<Unit>()
        val store = MemoryStore()
        val sent = AtomicInteger()
        val gate = gate(store) {
            if (sent.incrementAndGet() > 1) return@gate fine
            started.complete(Unit)
            answer.await().also { finished.complete(Unit) }
        }
        val screen = launch(Dispatchers.Default) { gate.callBatch(ask) }
        started.await()
        withTimeout(5_000) { screen.cancelAndJoin() }
        assertTrue(screen.isCancelled)
        assertFalse(finished.isCompleted)

        // The next one waits for the first to end by itself.
        val next = async(Dispatchers.Default) { gate.callBatch(ask) }
        delay(30)
        assertEquals(1, sent.get())
        answer.complete(HttpReply(HttpReplyKind.ANSWER, 503))
        // The first answer was read although nobody waited for it: SIKOLA is left alone now.
        assertEquals(ClientRefusal.BACKING_OFF, withTimeout(5_000) { next.await() }.refusal)
        assertTrue(finished.isCompleted)
        assertEquals(1, sent.get())
    }

    @Test
    fun aCallerCancelledBeforeAskingSendsNothing() = runBlocking {
        val sent = AtomicInteger()
        val gate = gate(MemoryStore()) { sent.incrementAndGet(); fine }
        val job = launch {
            coroutineContext[kotlinx.coroutines.Job]!!.cancel()
            assertFailsWith<CancellationException> { gate.callBatch(ask) }
        }
        job.join()
        assertEquals(0, sent.get())
    }

    @Test
    fun theDaysCountSurvivesARestartAndEndsAtLocalMidnight() = runBlocking {
        val store = MemoryStore(mapOf(BUDGET_KEY to """{"date":"2026-11-13","used":149}"""))
        assertEquals(OutcomeKind.OK, gate(store) { fine }.callBatch(ask).kind)
        // A new gate over the same storage, as after a restart.
        assertEquals(ClientRefusal.BUDGET_EXHAUSTED, gate(store) { fine }.callBatch(ask).refusal)
        val beforeMidnight = NOW + 14 * 3600 - 1
        assertEquals(ClientRefusal.BUDGET_EXHAUSTED, gate(store, TestClock(beforeMidnight)) { fine }.callBatch(ask).refusal)
        assertEquals(OutcomeKind.OK, gate(store, TestClock(beforeMidnight + 1)) { fine }.callBatch(ask).kind)
    }

    @Test
    fun aPlatformThatThrowsIsANetworkErrorAndTheQueueGoesOn() = runBlocking {
        var first = true
        val clock = TestClock()
        val gate = gate(MemoryStore(), clock) { if (first) { first = false; error("broken") } else fine }
        assertEquals(OutcomeKind.NETWORK_ERROR, gate.callBatch(ask).kind)
        clock.now += 3600
        assertEquals(OutcomeKind.OK, gate.callBatch(ask).kind)
    }

    /** Stricter than 1.2.0 on purpose: a stored switch nobody can read is not permission. */
    @Test
    fun anUnreadableSwitchMeansOff() = runBlocking {
        for (stored in listOf("{", "{}", """{"enabled":"yes"}""")) {
            val gate = gate(MemoryStore(mapOf(REMOTE_CONFIG_KEY to stored))) { error("nothing may be sent") }
            assertEquals(ClientRefusal.DISABLED_REMOTELY, gate.callBatch(ask).refusal, stored)
        }
    }

    @Test
    fun oneDomainDoesNotHoldUpAnother() = runBlocking {
        val hold = CompletableDeferred<HttpReply>()
        val http = object : HttpClient {
            override suspend fun send(request: HttpRequest) = if ("sikola" in request.url) hold.await() else fine
        }
        val scheduler = Scheduler(http, MemoryStore(), TestClock(), { 1.0 })
        val sikola = async(Dispatchers.Default) { scheduler.request(Domain.SIKOLA, Outgoing(Limits.SIKOLA_ORIGIN + "/my/", "GET", trigger = "uji")) }
        val data = withTimeout(5_000) { scheduler.request(Domain.SULO_DATA, Outgoing("https://ikrar06.github.io/sulo-data/config.json", "GET", trigger = "uji")) }
        assertEquals(200, data.reply?.status)
        assertFalse(sikola.isCompleted)
        hold.complete(fine)
        assertEquals(200, sikola.await().reply?.status)
    }
}
