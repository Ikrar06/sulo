package dev.ikrar.sulo.core.device

/** This target is only compiled, never run. */
internal actual fun newTurn(): Turn = object : Turn {
    override fun <T> hold(task: () -> T): T = task()
}
