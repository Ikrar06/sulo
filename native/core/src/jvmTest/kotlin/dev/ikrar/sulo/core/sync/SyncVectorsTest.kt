package dev.ikrar.sulo.core.sync

import dev.ikrar.sulo.core.account.useNewAccount
import dev.ikrar.sulo.core.model.SyncTrigger
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.platform.HttpClient
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.platform.coreJson
import dev.ikrar.sulo.core.presensi.AttendanceOutcome
import dev.ikrar.sulo.core.request.GateHost
import dev.ikrar.sulo.core.request.STEPS_OF_1_2_0
import dev.ikrar.sulo.core.request.TAPS_PAST_A_LOST_LINE
import dev.ikrar.sulo.core.request.SikolaGate
import dev.ikrar.sulo.core.request.TestClock
import dev.ikrar.sulo.core.request.reply
import dev.ikrar.sulo.core.secret.SecretKeeper
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.support.MemoryShelf
import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.MemoryVault
import dev.ikrar.sulo.core.support.bool
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.int
import dev.ikrar.sulo.core.support.long
import dev.ikrar.sulo.core.support.plain
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.support.textOrNull
import dev.ikrar.sulo.core.tasks.GradeOutcome
import dev.ikrar.sulo.core.tasks.GradeResult
import dev.ikrar.sulo.core.time.IdleState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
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

/** The core over the answers of one recorded story. */
private class Student : HttpClient, GateHost {
    val store = MemoryStore()
    val clock = TestClock()
    val turn = StoreTurn()
    val sent = mutableListOf<JsonElement>()
    val stages = mutableListOf<String>()
    var answers = ArrayDeque<HttpReply>()
    private val gate = SikolaGate(Scheduler(this, store, clock, { 1.0 }, dispatcher = Dispatchers.Unconfined, backoffMinutes = STEPS_OF_1_2_0, sikolaTaps = TAPS_PAST_A_LOST_LINE), store, clock, this, dispatcher = Dispatchers.Unconfined)
    private val sikola = SikolaReads(gate, store, clock, turn, { 1.0 }, { "satu" }, Dispatchers.Unconfined)

    override suspend fun send(request: HttpRequest): HttpReply {
        val calls = request.body?.let(Json::parseToJsonElement)?.jsonArray?.map { JsonArray(listOf(it["methodname"], it["args"])) }
        sent += JsonObject(mapOf("url" to JsonPrimitive(request.url), "calls" to (calls?.let(::JsonArray) ?: JsonNull)))
        return answers.removeFirst()
    }

    override suspend fun sesskey(): String = "SESSKEY001"
    override suspend fun updateRequired(): Boolean = false
    override suspend fun waitBeforeConfirming(): Unit = Unit
    override suspend fun onSessionEnded(why: String): Unit = Unit

    suspend fun run(step: JsonElement): JsonElement = when (step["op"].text) {
        "sync" -> coreJson.encodeToJsonElement(sikola.sync(request(step)) { stage, isOk -> stages += "${stage.name.lowercase()}:${if (isOk) "ok" else "failed"}" })
        "recap" -> written(sikola.refreshAttendance(step["again"].bool))
        "detail" -> written(sikola.refreshAttendance(step["id"].long, step["again"].bool))
        "task" -> written(sikola.taskGrade(step["id"].long, step["again"].bool), isTask = true)
        "course" -> written(sikola.courseGrades(step["id"].long, step["again"].bool), isTask = false)
        "sweep" -> sikola.sweepGrades().let { JsonObject(mapOf("read" to JsonPrimitive(it.read), "markedDone" to JsonPrimitive(it.markedDone))) }
        "put" -> JsonNull.also { store.set(step["key"].text, step["value"].toString()) }
        else -> JsonPrimitive(useNewAccount(store, turn, SecretKeeper(MemoryVault()), MemoryShelf()))
    }

    private fun request(step: JsonElement) = SyncRequest(
        SyncTrigger.valueOf(step["trigger"].text.uppercase()),
        step["idle"].textOrNull?.let { IdleState.valueOf(it.uppercase()) },
        wantsCourseList = step["list"] !is JsonNull,
        watchActiveMinutes = step["watch"].let { if (it is JsonNull) 15 else it["activeMinutes"].int },
        watchIdleMinutes = step["watch"].let { if (it is JsonNull) 30 else it["idleMinutes"].int },
    )

    private fun written(outcome: AttendanceOutcome) = buildJsonObject {
        put("status", outcome.status.key)
        put("retryAt", outcome.retryAt)
        put("reason", outcome.reason)
    }

    private fun written(outcome: GradeOutcome, isTask: Boolean) = buildJsonObject {
        put("status", outcome.status.name.lowercase())
        put("retryAt", outcome.retryAt)
        put("reason", outcome.reason)
        if (outcome.status != GradeResult.OK) return@buildJsonObject
        put("fetchedAt", outcome.fetchedAt)
        put("cached", outcome.isCached)
        if (isTask) {
            put("grade", coreJson.encodeToJsonElement(outcome.grade))
            put("markedDone", outcome.markedDone.isNotEmpty())
        } else {
            put("graded", outcome.graded)
            put("markedDone", JsonArray(outcome.markedDone.map(::JsonPrimitive)))
        }
    }
}

class SyncVectorsTest {
    /** Request for request, and after every step the same store. */
    @Test
    fun wholeWeeks() {
        val wrong = coreVectors("sync").getValue("stories").jsonArray.mapIndexedNotNull { index, story ->
            runCatching { replay(story.jsonArray) }.exceptionOrNull()?.let { "story ${index + 1}, $it" }
        }
        assertEquals(emptyList(), wrong)
    }

    private fun replay(steps: JsonArray) = runBlocking {
        val student = Student()
        val expected = mutableMapOf<String, JsonElement>()
        for ((index, step) in steps.withIndex()) {
            val out = step["out"]
            val name = "step $index ${JsonObject(step.jsonObject - "answers" - "out" - "value")}"
            student.clock.now += step["advance"].long
            student.answers = ArrayDeque(step["answers"].jsonArray.map(::reply))
            student.sent.clear()
            student.stages.clear()
            val outcome = student.run(step)
            assertEquals(out["sent"].plain(), JsonArray(student.sent).plain(), "$name: sent")
            assertEquals(out["outcome"].plain(), outcome.plain(), "$name: outcome")
            assertEquals(out["stages"].jsonArray.map { it.text }, student.stages, "$name: stages")
            expected += out["changed"].jsonObject
            expected -= out["removed"].jsonArray.map { it.text }.toSet()
            for (key in expected.keys + student.store.data.keys) {
                if (key != SYNC_LOCK_KEY) assertEquals((expected[key] ?: JsonNull).plain(), student.store.json(key).plain(), "$name: $key")
            }
        }
    }
}
