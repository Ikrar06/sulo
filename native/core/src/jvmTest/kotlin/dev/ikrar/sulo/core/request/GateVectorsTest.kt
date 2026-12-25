package dev.ikrar.sulo.core.request

import dev.ikrar.sulo.core.model.BackoffState
import dev.ikrar.sulo.core.model.BudgetState
import dev.ikrar.sulo.core.model.ClientRefusal
import dev.ikrar.sulo.core.net.Address
import dev.ikrar.sulo.core.net.Domain
import dev.ikrar.sulo.core.net.Outgoing
import dev.ikrar.sulo.core.net.RequestLogEntry
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.net.SessionAgeEntry
import dev.ikrar.sulo.core.net.SessionAgeState
import dev.ikrar.sulo.core.net.domainOf
import dev.ikrar.sulo.core.net.isAllowedReadOnly
import dev.ikrar.sulo.core.net.isServerFailure
import dev.ikrar.sulo.core.net.medianSessionHours
import dev.ikrar.sulo.core.net.sessionAgeStats
import dev.ikrar.sulo.core.platform.CachePolicy
import dev.ikrar.sulo.core.platform.HttpClient
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.platform.coreJson
import dev.ikrar.sulo.core.sipakamase.SIPAKAMASE_READ_PATHS
import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.bool
import dev.ikrar.sulo.core.support.checkEach
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.double
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.int
import dev.ikrar.sulo.core.support.long
import dev.ikrar.sulo.core.support.longOrNull
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.support.textOrNull
import dev.ikrar.sulo.core.support.withoutNulls
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

class GateVectorsTest {
    private val gate = coreVectors("gate")

    private inline fun <reified T> read(value: JsonElement): T = coreJson.decodeFromString(value.toString())
    private inline fun <reified T> sameJson(expected: JsonElement, actual: T) =
        assertEquals(expected.withoutNulls(), coreJson.encodeToJsonElement(actual).withoutNulls())

    @Test
    fun backoff() {
        gate.checkEach("backoffDelay") { input, out -> assertEquals(out.long, backoffDelaySeconds(input.int)) }
        gate.checkEach("retryAfter") { input, out -> assertEquals(out.longOrNull, parseRetryAfter(input.textOrNull, NOW)) }
        gate.checkEach("backingOff") { input, out -> assertEquals(out.bool, isBackingOff(read(input), NOW)) }
        gate.checkEach("afterFailure") { input, out ->
            sameJson(out, afterFailure(read<BackoffState>(input["state"]), NOW, input["retryAfter"].longOrNull) { input["random"].double })
        }
        gate.checkEach("afterNetworkFailure") { input, out ->
            sameJson(out, afterNetworkFailure(read<BackoffState>(input["state"]), NOW) { input["random"].double })
        }
    }

    @Test
    fun budget() {
        gate.checkEach("reservations") { input, out ->
            val store = MemoryStore(input["state"].let { if (it is JsonNull) emptyMap() else mapOf(BUDGET_KEY to it.toString()) })
            val wanted = Reservation(source(input["source"]), input["calls"].int, input["withCourseList"].bool)
            assertEquals(out["ok"].bool, runBlocking { reserveRequest(store, TestClock(), wanted) })
            assertEquals(out["state"].withoutNulls(), store.json(BUDGET_KEY).withoutNulls())
        }
        gate.checkEach("quota") { input, out ->
            val state = read<BudgetState>(input)
            assertEquals(Quota(out["posts"].int, out["calls"].int), remainingQuota(state))
            assertEquals(out["rest"].text, restKind(state, NOW).name.lowercase())
        }
    }

    @Test
    fun whatMayBeAsked() {
        val built = listOf(
            MoodleCalls.sessionTimeRemaining(), MoodleCalls.calendarActionEvents(NOW), MoodleCalls.courseState(401),
            MoodleCalls.popupNotifications(7), MoodleCalls.popupNotifications(7, 10), MoodleCalls.enrolledCourses(), MoodleCalls.enrolledCourses(inProgressOnly = true),
        )
        assertEquals(gate.getValue("calls").jsonArray.map { it["methodname"].text to it["args"] }, built.map { it.methodname to it.args as JsonElement })
        gate.checkEach("batchPath") { input, out -> assertEquals(out.jsonArray.map { it.text }, listOf(batchPath(input.text, true), batchPath(input.text, false))) }
        gate.checkEach("domainOf") { input, out -> assertEquals(out.textOrNull, domainOf(input.text)?.id) }
        gate.checkEach("pages") { input, out -> assertEquals(out.bool, allowedPageUrl(input.text) != null) }
        gate.checkEach("readOnly") { input, out ->
            val address = Address.parse(input["url"].text)!!
            assertEquals(out.bool, isAllowedReadOnly(address, input["method"].text, input["body"] !is JsonNull, SIPAKAMASE_READ_PATHS))
        }
        gate.checkEach("sesskey") { input, out -> assertEquals(out.bool, isValidSesskey(input.text)) }
        gate.checkEach("sesskeyInHtml") { input, out -> assertEquals(out.textOrNull, sesskeyInHtml(input.text)) }
    }

    @Test
    fun logs() {
        gate.checkEach("statusOf") { input, out ->
            val kind = OutcomeKind.entries.first { it.key == input["kind"].text }
            val refusal = input["reason"].textOrNull?.let(ClientRefusal::valueOf)
            assertEquals(out.text, GateOutcome(kind, refusal = refusal, status = input["status"].longOrNull?.toInt()).logLine)
        }
        gate.checkEach("sessionAge") { input, out ->
            val state = read<SessionAgeState>(input)
            sameJson(out["success"], state.onSuccess(NOW))
            sameJson(out["expired"], state.onExpired(NOW))
            sameJson(out["fresh"], state.onNewSession())
        }
        gate.checkEach("sessionAgeStats") { input, out ->
            val entries = read<List<SessionAgeEntry>>(input)
            val stats = sessionAgeStats(entries)
            fun number(value: JsonElement) = if (value is JsonNull) null else value.double
            assertEquals(out["count"].int, stats.count)
            assertEquals(number(out["median"]), stats.medianMinutes)
            assertEquals(out["min"].longOrNull, stats.shortestMinutes)
            assertEquals(number(out["hours"]), medianSessionHours(entries))
        }
    }

    /** The scheduler alone: every domain's fixed rules and what the development log holds. */
    @Test
    fun domains() = gate.checkEach("domainRuns") { input, out ->
        val store = MemoryStore()
        val sent = mutableListOf<JsonElement>()
        val log = mutableListOf<RequestLogEntry>()
        val http = object : HttpClient {
            override suspend fun send(request: HttpRequest): HttpReply {
                sent += buildJsonObject {
                    put("url", request.url)
                    put("cookies", request.sendsCookies)
                    put("follow", request.followsRedirects)
                    put("cache", when (request.cache) { CachePolicy.DEFAULT -> null; CachePolicy.REVALIDATE -> "no-cache"; CachePolicy.NO_STORE -> "no-store" })
                }
                return reply(input["answer"])
            }
        }
        val scheduler = Scheduler(http, store, TestClock(), { 1.0 }, { log += it }, Dispatchers.Unconfined)
        val domain = Domain.entries.first { it.id == input["domain"].text }
        val result = runBlocking { scheduler.request(domain, Outgoing(input["url"].text, "GET", trigger = "uji", calls = 2)) }
        assertEquals(out["reason"].textOrNull, result.refusal?.name)
        assertEquals(out["kind"].text, result.reply?.let(::kindOf) ?: "refused")
        assertEquals(out["status"].longOrNull?.toInt(), result.reply?.takeIf { it.kind == HttpReplyKind.ANSWER }?.status)
        assertEquals(out["sent"], JsonArray(sent))
        sameJson(out["log"], log.toList())
        // How long to wait is spread by chance in TypeScript here; that there is a wait is what counts.
        assertEquals(out["store"].jsonObject.keys, store.data.keys)
    }

    private fun kindOf(reply: HttpReply): String = when {
        reply.kind != HttpReplyKind.ANSWER -> reply.kind.name.lowercase()
        isServerFailure(reply) -> "http_error"
        else -> "response"
    }

    @Test
    fun theOrderOfTheChecks() = runs("refusals")

    @Test
    fun oddAnswers() = runs("answers")

    private fun runs(group: String) = gate.checkEach(group) { input, out ->
        val world = GateWorld(input["setup"])
        val outcome = runBlocking { world.run(input["op"], input["answers"]) }
        assertEquals(out["outcome"], outcome.asRecorded())
        assertEquals(out["sent"], JsonArray(world.sent))
        assertEquals(out["waits"].int, world.waits)
        assertEquals(out["ended"].jsonArray.map { it.text }, world.ended)
        assertEquals(out["store"].withoutNulls(), world.dump().withoutNulls())
    }

    @Test
    fun longDays() {
        for ((run, day) in gate.getValue("days").jsonArray.withIndex()) {
            val world = GateWorld(day["setup"])
            for ((index, step) in day["steps"].jsonArray.withIndex()) {
                val outcome = runBlocking { world.run(step["op"], step["answers"], step["advance"].long) }
                val actual = JsonObject(
                    mapOf(
                        "kind" to outcome.getValue("kind"), "reason" to (outcome["reason"] ?: JsonNull), "sent" to JsonPrimitive(world.sent.size),
                        "budget" to world.store.json(BUDGET_KEY), "backoff" to world.store.json(BACKOFF_KEY),
                    ),
                )
                assertEquals(step["out"].withoutNulls(), actual.withoutNulls(), "day $run, step $index")
            }
        }
    }
}
