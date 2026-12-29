package dev.ikrar.sulo.core.device

import platform.Foundation.NSRecursiveLock

internal actual fun newTurn(): Turn = object : Turn {
    private val lock = NSRecursiveLock()

    override fun <T> hold(task: () -> T): T {
        lock.lock()
        try {
            return task()
        } finally {
            lock.unlock()
        }
    }
}
