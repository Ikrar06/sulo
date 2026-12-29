package dev.ikrar.sulo.core.device

internal actual fun newTurn(): Turn = object : Turn {
    override fun <T> hold(task: () -> T): T = synchronized(this, task)
}
