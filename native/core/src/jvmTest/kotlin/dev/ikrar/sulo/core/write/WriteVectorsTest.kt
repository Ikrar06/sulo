package dev.ikrar.sulo.core.write

import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.model.ChangeLogEntry
import dev.ikrar.sulo.core.platform.FormField
import dev.ikrar.sulo.core.platform.PickedFile
import dev.ikrar.sulo.core.platform.coreJson
import dev.ikrar.sulo.core.remote.RemoteConfig
import dev.ikrar.sulo.core.request.BACKOFF_KEY
import dev.ikrar.sulo.core.request.BUDGET_KEY
import dev.ikrar.sulo.core.request.MoodleCall
import dev.ikrar.sulo.core.support.bool
import dev.ikrar.sulo.core.support.checkEach
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.long
import dev.ikrar.sulo.core.support.longOrNull
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.support.textOrNull
import dev.ikrar.sulo.core.support.vectors
import dev.ikrar.sulo.core.support.withoutNulls
import dev.ikrar.sulo.core.tasks.TaskGradeEntry
import dev.ikrar.sulo.core.tasks.gradedCmIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

class WriteVectorsTest {
    private val write = coreVectors("write")
    private val submit = vectors("packages/core/src/write/submit-vectors.json")

    private fun fields(value: JsonElement) = value.jsonArray.map { FormField(it[0].text, it[1].text) }
    private fun file(name: String, size: Long) = PickedFile(name, "", size, reference = "r")

    private fun form(value: JsonElement) = SubmissionForm(
        value["cmid"].long, value["lastModified"].long, value["draftItemId"].long, value["fileCount"].long,
        value["maxFiles"].long.let { if (it < 0) Long.MAX_VALUE else it }, value["maxBytes"].longOrNull,
        value["accepted"].jsonArray.map { it.text }, value["uploadRepoId"].long, value["contextId"].long, value["clientId"].text,
    )

    @Test
    fun switches() = write.checkEach("switches") { input, out ->
        val config = RemoteConfig(input["enabled"].bool, 180, "", 0, write = input["write"])
        assertEquals(out.jsonArray.map { it.text }, WriteFeature.entries.filter { writeAllowed(config, it) }.map { it.key })
    }

    @Test
    fun allowedCalls() {
        write.checkEach("calls") { input, out ->
            assertEquals(out.textOrNull, checkWrite(MoodleCall(input["methodname"].text, input["args"].jsonObject))?.key)
        }
        val shared = vectors("packages/core/src/moodle/write-vectors.json")
        assertEquals(SESSKEY_FORM_MARKER, shared.getValue("marker").text)
        for (case in shared.getValue("cases").jsonArray) assertEquals(case["allowed"].textOrNull, writeOfBody(case["body"].text), case["name"].text)
    }

    @Test
    fun calendarForm() = write.checkEach("eventForms") { input, out ->
        assertEquals(out.text, userEventForm(7, input["name"].text, input["at"].long))
    }

    @Test
    fun readsTheSubmissionForm() {
        write.checkEach("forms") { input, out ->
            val read = parseSubmissionForm(input.text, 4242)
            assertEquals(out["kind"].text, read.kind.name.lowercase())
            assertEquals(out["field"].textOrNull, read.field)
            assertEquals(out["form"].asObject()?.let(::form), read.form)
        }
        // What 1.2.0 hands to its JavaScript is read the same as the whole page.
        for (page in submit.getValue("pages").jsonArray) {
            assertEquals(parseSubmissionForm(page["html"].text, 4242), parseSubmissionForm(page["forJs"].text, 4242), page["name"].text)
        }
    }

    @Test
    fun checksTheFile() = write.checkEach("files") { input, out ->
        assertEquals(out.text, checkFile(form(input["form"]), input["name"].text, input["size"].long).name.lowercase())
    }

    @Test
    fun allowedSteps() {
        write.checkEach("steps") { input, out ->
            val allowed = when (input["kind"].text) {
                "form" -> input["cmid"].long > 0
                "upload" -> isSubmissionUpload(fields(input["fields"]), file(input["name"].text, input["size"].long))
                else -> isSubmissionSave(input["cmid"].long, input["body"].text)
            }
            assertEquals(out.bool, allowed)
        }
        assertEquals(SUBMIT_MAX_BYTES, submit.getValue("maxBytes").long)
        for (case in submit.getValue("uploads").jsonArray) {
            assertEquals(case["allowed"].bool, isSubmissionUpload(fields(case["fields"]), file(case["fileName"].text, case["size"].long)), case["name"].text)
        }
        for (case in submit.getValue("saves").jsonArray) {
            assertEquals(case["allowed"] !is JsonNull, isSubmissionSave(case["allowed"].longOrNull ?: 4242, case["body"].text), case["name"].text)
        }
    }

    @Test
    fun uploadAnswers() = write.checkEach("uploadAnswers") { input, out ->
        val answer = readUploadAnswer(input)
        assertEquals(out["kind"].text, answer.kind.name.lowercase())
        assertEquals(out["file"].textOrNull ?: out["code"].textOrNull, answer.detail)
    }

    @Test
    fun gradedAssignments() = write.checkEach("graded") { input, out ->
        val changes = coreJson.decodeFromString<List<ChangeLogEntry>>(input["changes"].toString())
        val answers = coreJson.decodeFromString<Map<String, TaskGradeEntry>>(input["answers"].toString())
        assertEquals(out.jsonArray.map { it.long }, gradedCmIds(changes, answers).sorted())
    }

    /** Every action from start to end: what was sent, what the user is told, and what is stored afterwards. */
    @Test
    fun stories() = write.checkEach("stories") { input, out ->
        val world = WriteWorld(input)
        for (step in input["steps"].jsonArray) {
            val result = world.act(step["action"], step["answers"])
            assertEquals(step["sent"].withoutNulls(), world.sentJson().withoutNulls())
            assertEquals(step["result"].withoutNulls(), result.withoutNulls())
        }
        // Handing in has no quota any more (owner's decision, 26 Dec 2026), while these stories were recorded with one:
        // until feat/extension-2.0.0 is merged and they are recorded again, their count for the day is left out.
        // UserWritesTest holds what it must be now.
        val handsIn = input["steps"].jsonArray.any { it["action"]["do"].text in setOf("prepare", "handIn") }
        // An upload that runs out of its four minutes starts no backoff any more either.
        val changed = listOfNotNull(BUDGET_KEY.takeIf { handsIn }, BACKOFF_KEY.takeIf { input["name"].text == "hand in: upload, timeout" })
        fun compared(store: JsonElement) = JsonObject(store.jsonObject - changed.toSet()).withoutNulls()
        assertEquals(compared(out), compared(world.dump()))
    }

    @Test
    fun theSesskeyIsNowhereButInTheRequest() {
        val stories = write.getValue("stories").jsonArray
        for (story in stories) {
            val world = WriteWorld(story["in"])
            for (step in story["in"]["steps"].jsonArray) {
                val result = world.act(step["action"], step["answers"])
                assertTrue("SESSKEY001" !in result.toString() + world.dump())
            }
        }
    }
}

internal fun written(result: PrepareResult): JsonElement = buildJsonObject {
    put("kind", result.kind.name.lowercase())
    result.why?.let { put("why", it) }
    result.form?.let { form ->
        put("form", coreJson.parseToJsonElement(formJson(form)))
        put("facts", buildJsonObject {
            put("graded", result.isGraded)
            put("late", result.isLate)
        })
    }
}

private fun formJson(form: SubmissionForm): String =
    """{"cmid":${form.cmId},"lastModified":${form.lastModified},"draftItemId":${form.draftItemId},"fileCount":${form.fileCount},""" +
        """"maxFiles":${form.maxFiles},"maxBytes":${form.maxBytes},"accepted":[${form.accepted.joinToString(",") { "\"$it\"" }}],""" +
        """"uploadRepoId":${form.uploadRepoId},"contextId":${form.contextId},"clientId":"${form.clientId}"}"""
