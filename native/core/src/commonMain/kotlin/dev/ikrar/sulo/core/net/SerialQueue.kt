package dev.ikrar.sulo.core.net

import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.yield

/**
 * One task at a time, in the order they were asked. A task belongs to the queue, not to its caller: when the caller
 * is cancelled it stops waiting, but the task runs to its end. SIKOLA ends the user's session when a request is cut
 * off halfway (seen on a real phone), so a closed screen must never reach a request.
 */
internal class SerialQueue(dispatcher: CoroutineDispatcher) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val turn = Mutex()

    suspend fun <T> run(task: suspend () -> T): T {
        // Already cancelled before asking: nothing has started, so nothing needs protecting.
        coroutineContext.ensureActive()
        // Undispatched, so the place in line is taken now and not when a thread is free.
        val running = scope.async(start = CoroutineStart.UNDISPATCHED) {
            turn.withLock {
                // Leaves the caller's thread, which may be the one that draws the screen.
                yield()
                task()
            }
        }
        return running.await()
    }
}
