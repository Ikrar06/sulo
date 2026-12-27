package dev.ikrar.sulo.core.check

import dev.ikrar.sulo.core.request.CallResult
import dev.ikrar.sulo.core.request.GateOutcome
import dev.ikrar.sulo.core.request.MoodleCall
import dev.ikrar.sulo.core.request.NOT_RUN
import dev.ikrar.sulo.core.request.NativeLimits
import dev.ikrar.sulo.core.request.OutcomeKind
import dev.ikrar.sulo.core.request.RequestOptions
import dev.ikrar.sulo.core.token.SikolaToken

/** Moodle stops at the first function that fails, so each failure costs one more request. */
private const val MOST_FAILURES = 4

/** One result per call in the same order; NOT_RUN for what was never reached. */
internal class Asked(
    val results: List<CallResult>,
    /** The request that ended it early. */
    val failure: GateOutcome? = null,
    /** SIKOLA's time at the first answer. */
    val servedAt: Long? = null,
)

/** Asks everything, in as few requests as SIKOLA allows, one after the other. */
internal suspend fun SikolaToken.askAll(calls: List<MoodleCall>, options: RequestOptions): Asked {
    val results = MutableList(calls.size) { CallResult(null, NOT_RUN) }
    val most = (calls.size + NativeLimits.CALLS_PER_REQUEST - 1) / NativeLimits.CALLS_PER_REQUEST + MOST_FAILURES
    var servedAt: Long? = null
    var next = 0
    repeat(most) {
        if (next >= calls.size) return@repeat
        val part = calls.subList(next, minOf(calls.size, next + NativeLimits.CALLS_PER_REQUEST))
        val outcome = callBatch(part, options)
        if (outcome.kind != OutcomeKind.OK) return Asked(results, outcome, servedAt)
        servedAt = servedAt ?: outcome.servedAt
        val reached = outcome.results.takeWhile { it.errorcode != NOT_RUN }
        reached.forEachIndexed { index, result -> results[next + index] = result }
        next += reached.size
    }
    return Asked(results, servedAt = servedAt)
}
