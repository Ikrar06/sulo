package dev.ikrar.sulo.core.request

import dev.ikrar.sulo.core.json.asArray
import dev.ikrar.sulo.core.json.asBoolean
import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.json.parseJson
import dev.ikrar.sulo.core.platform.HttpReply
import kotlinx.serialization.json.JsonElement

private val loginCodes = setOf("servicerequireslogin", "requireloginerror")
private const val SESSKEY_CODE = "invalidsesskey"

/** A call Moodle never ran, because an earlier one in its batch failed. */
internal const val NOT_RUN: String = "not_run"

/**
 * Reads a batch. The session counts as gone only when the whole answer says so (a redirect, a page, an error for the
 * whole request) or when the session call itself does. One course that cannot be opened is that call's error.
 */
internal fun interpretBatch(reply: HttpReply, calls: List<MoodleCall>): GateOutcome {
    if (reply.isRedirect) return loginRequired("redirect")
    if (!reply.isSuccess) return httpError(reply.status)
    val contentType = reply.header("content-type").orEmpty()
    if (contentType.contains("text/html")) return loginRequired("html")
    if (!contentType.contains("json")) return badResponse("content-type ${contentType.ifEmpty { "missing" }}")
    val json = parseJson(reply.body) ?: return badResponse("invalid json")
    topLevelError(json)?.let { return classify(it, "top") }
    val results = readResults(json) ?: return badResponse("schema mismatch")

    val sessionCode = calls.indexOfFirst { it.methodname == MoodleCalls.SESSION }.let(results::getOrNull)?.errorcode
    if (sessionCode != null && (sessionCode in loginCodes || sessionCode == SESSKEY_CODE)) return classify(sessionCode, "session")
    // Moodle stops at the first error: what comes after it did not run, which is not a broken answer.
    val stopped = results.size < calls.size && results.isNotEmpty() && !results.last().isOk
    if (!stopped && results.size != calls.size) return badResponse("length mismatch")
    val notRun = List(calls.size - results.size) { CallResult(null, NOT_RUN) }
    return GateOutcome(OutcomeKind.OK, results = results + notRun)
}

/** The code of an error for the whole request, or null when it is not one. */
private fun topLevelError(json: JsonElement): String? {
    val fields = json.asObject() ?: return null
    val error = fields["error"]
    if (error.asText() == null && error.asBoolean() != true) return null
    return fields["errorcode"].asText()
}

private fun readResults(json: JsonElement): List<CallResult>? = json.asArray()?.map { item ->
    val fields = item.asObject() ?: return null
    when (fields["error"].asBoolean()) {
        false -> CallResult(fields["data"] ?: return null, null)
        true -> {
            val exception = fields["exception"].asObject() ?: return null
            if ("message" in exception && exception["message"].asText() == null) return null
            CallResult(null, exception["errorcode"].asText() ?: return null)
        }
        null -> return null
    }
}

private fun classify(code: String, where: String): GateOutcome = when (code) {
    in loginCodes -> loginRequired("$where:$code")
    SESSKEY_CODE -> GateOutcome(OutcomeKind.INVALID_SESSKEY)
    else -> badResponse("errorcode $code")
}

internal fun interpretPage(reply: HttpReply): GateOutcome {
    if (reply.isRedirect) return loginRequired("page_redirect")
    if (!reply.isSuccess) return httpError(reply.status)
    val contentType = reply.header("content-type").orEmpty()
    if (!contentType.contains("text/html")) return badResponse("content-type ${contentType.ifEmpty { "missing" }}")
    return GateOutcome(OutcomeKind.OK, html = reply.body)
}
