package dev.ikrar.sulo.core.sync

import dev.ikrar.sulo.core.model.SkipReason
import dev.ikrar.sulo.core.model.SyncOutcome
import dev.ikrar.sulo.core.model.SyncResult
import dev.ikrar.sulo.core.request.TestClock
import dev.ikrar.sulo.core.support.MemoryStore
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield

class SingleFlightTest {
    private val store = MemoryStore()
    private val clock = TestClock()
    private val ids = AtomicInteger()
    private val done = SyncOutcome(SyncResult.OK)

    /** What each process holds; the store is the part they share. */
    private fun process() = SingleFlight(store, clock, { "sync ${ids.incrementAndGet()}" }, Dispatchers.Default)

    @Test
    fun everybodyGetsTheRunningSync() = runBlocking {
        val flight = process()
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val runs = AtomicInteger()
        val sync = suspend { runs.incrementAndGet(); started.complete(Unit); gate.await(); done }
        val first = async { flight.run(sync) }
        started.await()
        val others = List(40) { async(start = CoroutineStart.UNDISPATCHED) { flight.run(sync) } }
        yield()
        gate.complete(Unit)
        assertEquals(List(41) { done }, (others + first).awaitAll())
        assertEquals(1, runs.get())
        assertFalse(isSyncRunning(store, clock.now))
    }

    @Test
    fun aClosedScreenDoesNotStopIt() = runBlocking {
        val flight = process()
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val ended = CompletableDeferred<Unit>()
        val screen = launch { flight.run { started.complete(Unit); gate.await(); ended.complete(Unit); done } }
        started.await()
        screen.cancelAndJoin()
        gate.complete(Unit)
        ended.await()
    }

    @Test
    fun anotherProcessIsBusyUntilTheLockIsOld() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val first = async(Dispatchers.Default) { process().run { started.complete(Unit); gate.await(); done } }
        started.await()
        val busy = SyncOutcome(SyncResult.SKIPPED, reason = SkipReason.BUSY)
        assertEquals(busy, process().run { error("must not run") })
        clock.now += 119
        assertEquals(busy, process().run { error("must not run") })
        clock.now += 1
        val second = CompletableDeferred<Unit>()
        val taken = async(Dispatchers.Default) { process().run { second.await(); done } }
        while (store.readLock()?.cycleId != "sync 4") kotlinx.coroutines.delay(1)
        gate.complete(Unit)
        first.await()
        assertEquals("sync 4", store.readLock()?.cycleId, "the late one leaves the lock of the new one alone")
        second.complete(Unit)
        taken.await()
        assertEquals(null, store.readLock())
    }

    @Test
    fun aFailureFreesTheLock() = runBlocking {
        val flight = process()
        assertTrue(runCatching { flight.run { error("broken") } }.isFailure)
        assertEquals(done, flight.run { done })
    }

    private suspend fun MemoryStore.readLock(): SyncLock? = get(SYNC_LOCK_KEY)?.let { kotlinx.serialization.json.Json.decodeFromString<SyncLock>(it) }
}
