package dev.ikrar.sulo.core.write

import dev.ikrar.sulo.core.support.bool
import dev.ikrar.sulo.core.support.checkEach
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.long
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.support.withoutNulls
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** Module 16 against what the 2.0.0 extension answers (core-vectors-hand-in.test.ts). */
class HandInVectorsTest {
    private val vectors = coreVectors("hand-in")

    @Test
    fun readsTheForm() = vectors.checkEach("editPages") { input, out ->
        val read = readEditPage(input.text, 4242, 7)
        assertEquals(out["kind"].text, read.kind.name.lowercase())
        val prepared = read.prepared
        assertEquals((out["form"] as? JsonObject)?.let(::form), prepared?.form)
        if (prepared != null) {
            assertEquals(out["files"].withoutNulls(), (written(prepared) as JsonElement)["files"].withoutNulls())
            assertEquals(out["statement"].text, prepared.statement)
        }
    }

    @Test
    fun readsTheStatus() = vectors.checkEach("statusPages") { input, out ->
        val read = readStatusPage(input.text)
        val expected = if (out is JsonNull) null else out.let {
            StatusRead(SubmissionCode.valueOf(it["code"].text.uppercase()), it["canHandIn"].bool, it["canWithdraw"].bool, it["graded"].bool, it["alone"].bool)
        }
        assertEquals(expected, read)
    }

    @Test
    fun readsTheQuestion() = vectors.checkEach("confirmPages") { input, out ->
        assertEquals(if (out is JsonNull) null else out["statement"].text, readConfirmPage(input.text, 4242))
    }

    @Test
    fun allowedSteps() {
        assertEquals(SESSKEY_FORM_MARKER, vectors.getValue("marker").text)
        vectors.checkEach("steps") { input, out ->
            val cmId = input["cmid"].long
            val isAgreed = input.jsonObject["agreed"]?.bool ?: false
            val step = when (input["kind"].text) {
                "read" -> SubmitStep.Read(SubmissionPage.entries.first { it.key == input["page"].text }, cmId)
                "save" -> SubmitStep.Save(cmId, input["body"].text, isAgreed)
                "handIn" -> SubmitStep.HandIn(cmId, input["body"].text, isAgreed)
                "drop" -> SubmitStep.Drop(cmId, input["body"].text)
                else -> SubmitStep.Withdraw(cmId, input["body"].text)
            }
            assertEquals(out.bool, isAllowed(step, user = 7))
        }
        // The gate compares the account too: nobody else's submission is ever taken back.
        assertTrue(!isAllowed(SubmitStep.Withdraw(4242, withdrawBody(4242, 8)), user = 7))
    }

    /** Every action from start to end: each request, what the user is told, the mark, and what is stored afterwards. */
    @Test
    fun stories() = vectors.checkEach("stories") { input, out ->
        val world = WriteWorld(input)
        var wasBack = false
        for (step in input["steps"].jsonArray) {
            val what = "${input["name"].text}, ${step["action"]["do"].text}"
            val result = world.act(step["action"], step["answers"])
            assertEquals(step["sent"].withoutNulls(), world.sentJson().withoutNulls(), what)
            assertEquals(step["result"].withoutNulls(), result.withoutNulls(), what)
            assertEquals(step["told"], JsonArray(world.told), what)
            assertEquals(step["mark"].bool, runBlocking { world.writes.wasInterrupted(step["action"]["cmid"].long) }, what)
            when (step["action"]["do"].text) {
                "withdraw" -> wasBack = true
                "handIn", "finish" -> wasBack = false
            }
            assertEquals(step["mark"].bool && wasBack, runBlocking { world.writes.wasTakingBack(step["action"]["cmid"].long) }, what)
            assertTrue("SESSKEY001" !in result.toString() + world.dump(), what)
        }
        // Only the phone's app notes when work was handed in or taken back, and only when SIKOLA really did it.
        val writes = world.dump()["u:7:sikolaWrites"] as? JsonObject
        val isWithdrawn = input["steps"].jsonArray.any { "withdrawn" in it["result"].toString() }
        assertEquals(isWithdrawn, writes?.get("takenBack") != null, input["name"].text)
        val isHandedIn = input["steps"].jsonArray.any { (it["result"] as? JsonObject)?.get("kind").toString() == "\"handed_in\"" }
        assertEquals(isHandedIn, writes?.get("handedIn") != null, input["name"].text)
        val dump = writes?.let { JsonObject(world.dumpWithoutRecords() + ("u:7:sikolaWrites" to phoneless(it))) } ?: world.dumpWithoutRecords()
        assertEquals(out.withoutNulls(), dump.withoutNulls())
    }

    /** As the extension stores it, without what only the phone's app notes. */
    private fun phoneless(writes: JsonObject): JsonObject = JsonObject(
        (writes - setOf("takenBack", "handedIn")).mapValues { (key, value) -> if (key == "submitting" && value is JsonObject) JsonObject(value - "back") else value },
    )
}

internal fun form(value: JsonElement) = SubmissionForm(
    value["cmid"].long, value["lastModified"].long, value["draftItemId"].long, value["fileCount"].long,
    value["maxFiles"].long.let { if (it < 0) Long.MAX_VALUE else it }, value["maxBytes"].let { if ("$it" == "null") null else it.long },
    value["accepted"].jsonArray.map { it.text }, value["uploadRepoId"].long, value["contextId"].long, value["clientId"].text,
)

private fun written(form: SubmissionForm) = buildJsonObject {
    put("cmid", form.cmId)
    put("lastModified", form.lastModified)
    put("draftItemId", form.draftItemId)
    put("fileCount", form.fileCount)
    put("maxFiles", form.maxFiles)
    put("maxBytes", form.maxBytes)
    put("accepted", JsonArray(form.accepted.map(::JsonPrimitive)))
    put("uploadRepoId", form.uploadRepoId)
    put("contextId", form.contextId)
    put("clientId", form.clientId)
}

private fun written(files: List<StoredFile>) = JsonArray(files.map { buildJsonObject { put("name", it.name); put("size", it.size) } })

private fun written(prepared: PreparedForm) = buildJsonObject {
    put("form", written(prepared.form))
    prepared.files?.let { put("files", written(it)) }
    put("statement", prepared.statement)
}

/** As the extension writes it. */
internal fun written(result: Preparation): JsonElement = buildJsonObject {
    val prepared = result.prepared
    put("kind", if (prepared == null) "problem" else "ready")
    if (prepared != null) {
        put("prepared", written(prepared))
        put("drafts", result.usesDrafts)
        put("statement", result.statement)
    }
    result.problem?.let { put("problem", it.name.lowercase()) }
    put("facts", buildJsonObject {
        put("graded", result.isGraded)
        put("late", result.isLate)
    })
}

internal fun written(answer: HandInAnswer): JsonElement = buildJsonObject {
    when (answer) {
        HandInAnswer.HandedIn -> put("kind", "handed_in")
        is HandInAnswer.Draft -> {
            put("kind", "draft")
            put("statement", answer.statement)
            put("elsewhere", answer.elsewhere)
        }
        is HandInAnswer.Problem -> {
            put("kind", "problem")
            put("problem", answer.problem.name.lowercase())
            if (answer.which.isNotEmpty()) put("which", JsonArray(answer.which.map(::JsonPrimitive)))
        }
        is HandInAnswer.CutOff -> {
            put("kind", "cut_off")
            put("sent", written(answer.sent))
            if (answer.gone.isNotEmpty()) put("gone", JsonArray(answer.gone.map(::JsonPrimitive)))
        }
    }
}

internal fun written(step: HandInStep): JsonElement = buildJsonObject {
    when (step) {
        is HandInStep.File -> { put("step", "file"); put("at", step.at) }
        HandInStep.Saving -> put("step", "saving")
        HandInStep.MakingSure -> put("step", "makingSure")
    }
}
