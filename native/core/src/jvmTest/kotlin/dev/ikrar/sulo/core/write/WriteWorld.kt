package dev.ikrar.sulo.core.write

import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.platform.HttpClient
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.platform.PickedFile
import dev.ikrar.sulo.core.platform.coreJson
import dev.ikrar.sulo.core.request.GateHost
import dev.ikrar.sulo.core.request.GateSettings
import dev.ikrar.sulo.core.request.STEPS_OF_1_2_0
import dev.ikrar.sulo.core.request.TAPS_PAST_A_LOST_LINE
import dev.ikrar.sulo.core.request.SikolaGate
import dev.ikrar.sulo.core.request.SikolaWriter
import dev.ikrar.sulo.core.request.TestClock
import dev.ikrar.sulo.core.request.reply
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.bool
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.long
import dev.ikrar.sulo.core.support.longOrNull
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.support.textOrNull
import dev.ikrar.sulo.core.tasks.OwnTask
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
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

/** The user's writes over a store and written answers, as `world` in core-vectors-write.test.ts. */
class WriteWorld(private val setup: JsonElement) : HttpClient, GateHost {
    val store = MemoryStore(setup["store"].jsonObject.mapValues { it.value.toString() })
    private val clock = TestClock()
    private var answers = ArrayDeque<HttpReply>()
    val sent = mutableListOf<HttpRequest>()
    val told = mutableListOf<JsonElement>()
    private var prepared: PreparedForm? = null

    private val gate = SikolaGate(
        Scheduler(this, store, clock, { 1.0 }, dispatcher = Dispatchers.Unconfined, backoffMinutes = STEPS_OF_1_2_0, sikolaTaps = TAPS_PAST_A_LOST_LINE), store, clock, this,
        GateSettings(confirmsLogin = setup["confirm"].bool), dispatcher = Dispatchers.Unconfined,
    )
    val writes = UserWrites(SikolaWriter(gate), store, clock, StoreTurn(), dispatcher = Dispatchers.Unconfined)

    override suspend fun send(request: HttpRequest): HttpReply {
        sent += request
        return answers.removeFirst()
    }

    override suspend fun sesskey(): String? = setup["sesskey"].textOrNull
    override suspend fun updateRequired(): Boolean = false
    override suspend fun waitBeforeConfirming() = Unit
    override suspend fun onSessionEnded(why: String) = Unit

    fun act(action: JsonElement, given: JsonElement): JsonElement {
        answers = ArrayDeque(given.jsonArray.map(::reply))
        sent.clear()
        told.clear()
        return runBlocking { run(action) }.also { clock.now += 900 }
    }

    private suspend fun run(action: JsonElement): JsonElement = when (action["do"].text) {
        "completion" -> written(writes.markCompletion(action["eventId"].long, action["done"].bool))
        "news" -> written(writes.markNewsRead(action["id"].text))
        "calendar" -> written(writes.updateCalendar(OwnTaskEdit(ownTask(action["before"]), ownTask(action["after"]))))
        else -> handIn(action, action["cmid"].long)
    }

    private suspend fun handIn(action: JsonElement, cmId: Long): JsonElement = when (action["do"].text) {
        "prepare" -> writes.prepareHandIn(cmId).also { prepared = it.prepared }.let(::written)
        "handIn" -> {
            val files = action["files"].jsonArray.map { PickedFile(it["name"].text, it["type"].text, it["size"].long, "r") }
            val order = HandInOrder(files, action["drop"].jsonArray.map { it.text }, action["keep"].bool, action["agreed"].text)
            written(writes.handIn(cmId, order, prepared.takeIf { action["prepared"].bool }) { told += written(it) })
        }
        "finish" -> written(writes.finishDraft(cmId, action["agreed"].text))
        "check" -> written(writes.checkHandIn(cmId, action["sent"].jsonArray.map { StoredFile(it["name"].text, it["size"].longOrNull) }, action["gone"].jsonArray.map { it.text }))
        "withdraw" -> written(writes.withdraw(cmId))
        "lookWithdrawn" -> written(writes.checkWithdrawn(cmId))
        else -> error("unknown action")
    }

    private fun ownTask(value: JsonElement): OwnTask? = if (value is JsonNull) null else coreJson.decodeFromString(value.toString())
    private fun written(result: WithdrawAnswer): JsonElement = JsonPrimitive(result.name.lowercase())
    private fun written(result: WriteResult): JsonElement = JsonPrimitive(result.name.lowercase())

    fun sentJson(): JsonElement = JsonArray(
        sent.map { request ->
            buildJsonObject {
                put("url", request.url)
                put("method", request.method)
                put("type", request.contentType)
                put("body", request.body)
                request.upload?.let { upload ->
                    put("upload", buildJsonObject {
                        put("first", upload.fileField)
                        put("name", upload.file.name)
                        put("type", upload.file.type)
                        put("size", upload.file.size)
                        put("fields", JsonArray(upload.fields.map { JsonArray(listOf(JsonPrimitive(it.name), JsonPrimitive(it.value))) }))
                    })
                }
            }
        },
    )

    fun dump(): JsonObject = JsonObject(store.data.mapValues { Json.parseToJsonElement(it.value) })

    /** In the extension its window writes down what was handed in, not the core (HandInRecordsTest); all the rest is held to the vectors. */
    fun dumpWithoutRecords(): JsonObject {
        val before = setup["store"].jsonObject
        return JsonObject(
            dump().mapNotNull { (key, value) ->
                when {
                    key.endsWith(":taskState") || key.endsWith(":tasks") -> before[key]?.let { key to it }
                    else -> key to value
                }
            }.toMap(),
        )
    }
}
