package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.net.TechLogEntry
import dev.ikrar.sulo.shared.Failure

/** How a request ends that did what it was for. */
private val FINE = setOf("ok", "page", "json", "redirected")

/** For the report. Of a long list of functions the first says enough. */
internal fun failuresIn(log: List<TechLogEntry>): List<Failure> =
    log.filter { it.status !in FINE }.map { Failure(it.at, it.fn.substringBefore('+'), it.status) }
