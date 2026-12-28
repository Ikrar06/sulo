package dev.ikrar.sulo.core.request

import dev.ikrar.sulo.core.model.RequestSource
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.net.SessionAgeLogger
import dev.ikrar.sulo.core.platform.HttpClient
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.bool
import dev.ikrar.sulo.core.support.double
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.int
import dev.ikrar.sulo.core.support.intOrNull
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.support.textOrNull
import dev.ikrar.sulo.core.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** Fri 13 Nov 2026, 10.00 in Makassar: the moment the vectors were recorded for. */
const val NOW = 1_794_535_200L

class TestClock(var now: Long = NOW) : Clock {
    override fun nowSeconds(): Long = now
    override fun timeZone(): String = "Asia/Makassar"
}

fun reply(answer: JsonElement): HttpReply = when (answer["fail"].textOrNull) {
    "network" -> HttpReply(HttpReplyKind.NETWORK_ERROR)
    "timeout" -> HttpReply(HttpReplyKind.TIMEOUT)
    else -> HttpReply(
        HttpReplyKind.ANSWER,
        answer["status"].int,
        listOfNotNull(answer["type"].textOrNull?.let { "Content-Type" to it }, answer["retryAfter"].textOrNull?.let { "Retry-After" to it }).toMap(),
        // A redirect or an empty answer has no body, whatever the vector says.
        if (answer["status"].int.let { it == 204 || it in 300..399 }) "" else answer["body"].text,
    )
}

fun source(value: JsonElement): RequestSource =
    value.textOrNull?.let { key -> RequestSource.entries.first { it.key == key } } ?: RequestSource.MANUAL

fun calls(value: JsonElement): List<MoodleCall> = value.jsonArray.map { MoodleCall(it["methodname"].text, it["args"].jsonObject) }

/** The gate over a store, a clock and written answers, as `world` in core-vectors-gate.test.ts. */
class GateWorld(private val setup: JsonElement) : HttpClient, GateHost {
    val store = MemoryStore((setup["store"] as? JsonObject).orEmpty().mapValues { it.value.toString() })
    val clock = TestClock()
    private var answers = ArrayDeque<HttpReply>()
    val sent = mutableListOf<JsonElement>()
    var waits = 0
    val ended = mutableListOf<String>()

    private val scheduler = Scheduler(this, store, clock, { setup["random"].let { if (it is JsonNull) 1.0 else it.double } }, dispatcher = Dispatchers.Unconfined, backoffMinutes = STEPS_OF_1_2_0, sikolaTaps = TAPS_PAST_A_LOST_LINE)
    private val gate = SikolaGate(
        scheduler, store, clock, this,
        GateSettings(
            dailyBudget = setup["dailyBudget"].intOrNull ?: Limits.DAILY_BUDGET,
            dailyCallBudget = setup["dailyCallBudget"].intOrNull ?: Limits.DAILY_CALL_BUDGET,
            confirmsLogin = flag("confirm") ?: false,
            noSessionUpdate = flag("noSessionUpdate") ?: Limits.SEND_NOSESSIONUPDATE,
        ),
        if (flag("sessionAge") == true) SessionAgeLogger(store) else null,
        Dispatchers.Unconfined,
    )

    private fun flag(name: String): Boolean? = setup[name].let { if (it is JsonNull) null else it.bool }

    override suspend fun send(request: HttpRequest): HttpReply {
        sent += buildJsonObject {
            put("url", request.url)
            put("method", request.method)
            put("cookies", request.sendsCookies)
            put("follow", request.followsRedirects)
            put("fresh", request.freshConnection)
            put("type", request.contentType)
            put("body", request.body?.let(Json::parseToJsonElement) ?: JsonNull)
        }
        return answers.removeFirst()
    }

    override suspend fun sesskey(): String? = if ("sesskey" in setup.jsonObject) setup["sesskey"].textOrNull else "SESSKEY001"
    override suspend fun updateRequired(): Boolean = flag("updateRequired") ?: false
    override suspend fun waitBeforeConfirming() { waits += 1 }
    override suspend fun onSessionEnded(why: String) { ended += why }

    suspend fun run(op: JsonElement, given: JsonElement, advance: Long = 0): JsonObject {
        clock.now += advance
        answers = ArrayDeque(given.jsonArray.map(::reply))
        sent.clear()
        ended.clear()
        waits = 0
        val options = RequestOptions(
            source(op["source"]),
            withCourseList = op["withCourseList"].let { it !is JsonNull && it.bool },
            keepSession = op["keepSession"].let { it !is JsonNull && it.bool },
        )
        return when (op["op"].text) {
            "batch" -> written(gate.callBatch(calls(op["calls"]), options))
            "onceMore" -> written(gate.callBatchOnceMore(calls(op["calls"]), options))
            "page" -> written(gate.fetchPage(op["path"].text, options))
            else -> written(trySesskeyFallback(gate, store, clock))
        }
    }

    fun dump(): JsonObject = JsonObject(store.data.mapValues { Json.parseToJsonElement(it.value) })
}

/** As TypeScript writes an outcome: only the fields that belong to its kind. */
fun written(outcome: GateOutcome): JsonObject = buildJsonObject {
    put("kind", outcome.kind.key)
    if (outcome.kind == OutcomeKind.OK && outcome.html == null) put("results", JsonArray(outcome.results.map(::written)))
    outcome.html?.let { put("html", it) }
    outcome.refusal?.let { put("reason", it.name) }
    outcome.status?.let { put("status", it) }
    outcome.detail?.let { put(if (outcome.kind == OutcomeKind.BAD_RESPONSE) "detail" else "why", it) }
}

private fun written(result: CallResult): JsonObject = buildJsonObject {
    put("ok", result.isOk)
    result.data?.let { put("data", it) }
    result.errorcode?.let { put("errorcode", it) }
}

private fun written(result: FallbackResult): JsonObject = buildJsonObject {
    put("kind", result.kind.key)
    result.sesskey?.let { put("sesskey", it) }
    result.reason?.let { put("reason", it) }
}

/** JSON.stringify writes a number too large for JavaScript as null; the recorded file does so too. */
fun JsonElement.asRecorded(): JsonElement = when (this) {
    is JsonObject -> JsonObject(mapValues { it.value.asRecorded() })
    is JsonArray -> JsonArray(map { it.asRecorded() })
    is JsonPrimitive -> if (!isString && content.toDoubleOrNull()?.isInfinite() == true) JsonNull else this
}
