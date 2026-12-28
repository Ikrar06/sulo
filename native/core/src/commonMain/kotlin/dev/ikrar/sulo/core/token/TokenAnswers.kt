package dev.ikrar.sulo.core.token

import dev.ikrar.sulo.core.json.asArray
import dev.ikrar.sulo.core.json.asBoolean
import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.json.parseJson
import dev.ikrar.sulo.core.net.httpDate
import dev.ikrar.sulo.core.platform.FormField
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.request.CallResult
import dev.ikrar.sulo.core.request.GateOutcome
import dev.ikrar.sulo.core.request.MoodleCall
import dev.ikrar.sulo.core.request.NOT_RUN
import dev.ikrar.sulo.core.request.OutcomeKind
import dev.ikrar.sulo.core.request.badResponse
import dev.ikrar.sulo.core.request.httpError
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull

internal const val INVALID_TOKEN: String = "invalidtoken"

/** A token past its time is answered with this once and then deleted. A service that is off answers it every time. */
internal const val ACCESS_EXCEPTION: String = "accessexception"

internal val GateOutcome.doubtsToken: Boolean get() = errorcode == INVALID_TOKEN || errorcode == ACCESS_EXCEPTION

/** One function's answer. Moodle reports its errors with HTTP 200, so only the body tells. */
internal fun interpretToken(reply: HttpReply): GateOutcome {
    if (!reply.isSuccess) return httpError(reply.status)
    val contentType = reply.header("content-type").orEmpty()
    if (!contentType.contains("json")) return badResponse("content-type ${contentType.ifEmpty { "missing" }}")
    val json = parseJson(reply.body) ?: return badResponse("invalid json")
    val fields = json.asObject()
    if (fields != null && ("exception" in fields || "errorcode" in fields)) {
        return GateOutcome(OutcomeKind.BAD_RESPONSE, errorcode = codeOf(fields["errorcode"]))
    }
    return GateOutcome(OutcomeKind.OK, data = json)
}

/** Some of the file came, not all of it. */
internal const val CUT_SHORT: String = "file cut short"

/** Kept whole, or SIKOLA's reason why there is no file. */
internal fun interpretFile(reply: HttpReply): GateOutcome {
    val expected = reply.header("content-length")?.toLongOrNull()
    return when {
        reply.isSuccess && reply.savedBytes != null && (expected == null || expected == reply.savedBytes) -> GateOutcome(OutcomeKind.OK)
        reply.savedBytes != null -> badResponse(CUT_SHORT)
        // Moodle also refuses with 403 or 404 and its code in the body.
        else -> interpretToken(reply.copy(status = 200)).let { if (it.errorcode != null) it else if (reply.isSuccess) badResponse("no file") else httpError(reply.status) }
    }
}

/** Codes are written to the technical log, so anything that does not look like one is not repeated. */
private fun codeOf(value: JsonElement?): String =
    value.asText()?.takeIf { text -> text.length in 1..60 && text.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '_' } } ?: "unknown"

/** Several functions in one request, each with its arguments as JSON text. */
internal const val BATCH_FUNCTION: String = "tool_mobile_call_external_functions"

internal fun batchFields(calls: List<MoodleCall>): List<FormField> = calls.flatMapIndexed { index, call ->
    listOf(FormField("requests[$index][function]", call.methodname), FormField("requests[$index][arguments]", call.args.toString()))
}

internal fun interpretTokenBatch(reply: HttpReply, calls: List<MoodleCall>): GateOutcome {
    val outcome = interpretToken(reply)
    if (outcome.kind != OutcomeKind.OK) return outcome
    val results = outcome.data.asObject()?.get("responses").asArray()?.map { readResult(it) ?: return badResponse("schema mismatch") }
        ?: return badResponse("schema mismatch")
    // Moodle stops at the first error: what comes after it did not run.
    val stopped = results.size < calls.size && results.isNotEmpty() && !results.last().isOk
    if (!stopped && results.size != calls.size) return badResponse("length mismatch")
    return GateOutcome(OutcomeKind.OK, results = results + List(calls.size - results.size) { CallResult(null, NOT_RUN) }, servedAt = reply.header("date")?.let(::httpDate))
}

private fun readResult(item: JsonElement): CallResult? {
    val fields = item.asObject() ?: return null
    return when (fields["error"].asBoolean()) {
        false -> CallResult(fields["data"].asText()?.let(::parseJson) ?: JsonNull, null)
        true -> CallResult(null, codeOf(fields["exception"].asText()?.let(::parseJson).asObject()?.get("errorcode")))
        null -> null
    }
}
