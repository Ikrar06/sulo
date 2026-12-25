package dev.ikrar.sulo.core.storage

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One change of the stored data at a time. A sync's answer and a tap on "Selesai" may come in the same moment, and
 * both read, change and write the same list. Never held while waiting for SIKOLA, and never taken twice.
 */
public class StoreTurn {
    private val mutex = Mutex()

    internal suspend fun <T> run(change: suspend () -> T): T = mutex.withLock { change() }
}
