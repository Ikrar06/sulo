package dev.ikrar.sulo.core.device

/** One at a time, for calls that cannot wait as a coroutine does. The same thread may enter again. */
internal interface Turn {
    fun <T> hold(task: () -> T): T
}

internal expect fun newTurn(): Turn
