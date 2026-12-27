package dev.ikrar.sulo.core.moodle

import dev.ikrar.sulo.core.html.HtmlNode
import dev.ikrar.sulo.core.html.TokenKind
import dev.ikrar.sulo.core.html.allText
import dev.ikrar.sulo.core.html.buildTree
import dev.ikrar.sulo.core.html.childElements
import dev.ikrar.sulo.core.html.elements
import dev.ikrar.sulo.core.html.firstLine
import dev.ikrar.sulo.core.html.hasClass
import dev.ikrar.sulo.core.html.ownText
import dev.ikrar.sulo.core.html.tokenizeHtml
import dev.ikrar.sulo.core.request.CallResult
import dev.ikrar.sulo.core.support.checkEach
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.support.withoutNulls
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

class ParserVectorsTest {
    private val parsers = coreVectors("parsers")

    private fun changed(from: JsonElement, path: List<JsonPrimitive>, value: JsonElement?): JsonElement? {
        val key = path.firstOrNull() ?: return value
        return if (from is JsonArray) {
            JsonArray(from.mapIndexedNotNull { i, item -> if (i == key.int) changed(item, path.drop(1), value) else item })
        } else {
            JsonObject(from.jsonObject.mapNotNull { (k, item) -> (if (k == key.content) changed(item, path.drop(1), value) else item)?.let { k to it } }.toMap())
        }
    }

    @Test
    fun answers() = parsers.checkEach("answers") { input, out ->
        val name = input["name"].text
        val value = if ("absent" in input.jsonObject) null else input["value"]
        val answer = changed(parsers.getValue("bases")[name], input["path"].jsonArray.map { it.jsonPrimitive }, value)!!
        // The course state arrives as text with JSON inside.
        val sent = if (name == "state" && (answer as? JsonPrimitive)?.isString != true) JsonPrimitive(answer.toString()) else answer
        val (data, problems) = read(name, CallResult(sent, null))
        assertEquals(out["issues"].let { if (it is JsonNull) emptyList() else it.jsonArray.map { issue -> issue.text } }, problems.distinctBy { it.substringBefore(": ") })
        assertEquals(out["data"].withoutNulls(), (data ?: JsonNull).withoutNulls())
    }

    private fun read(name: String, result: CallResult): Pair<JsonElement?, List<String>> = when (name) {
        "session" -> parseSession(result).written { answer ->
            buildJsonObject {
                put("userid", answer.userId)
                put("timeremaining", if (answer.secondsLeft % 1 == 0.0) JsonPrimitive(answer.secondsLeft.toLong()) else JsonPrimitive(answer.secondsLeft))
            }
        }
        "calendar" -> parseCalendar(result).written { events ->
            JsonArray(events.map {
                buildJsonObject {
                    put("id", it.id); put("name", it.name); put("activityname", it.activityName); put("modulename", it.module)
                    put("instance", it.instance); put("timesort", it.dueAt); put("overdue", it.isOverdue); put("course", it.courseId); put("url", it.url)
                }
            })
        }
        "notifications" -> parseNotifications(result).written { list ->
            JsonArray(list.map {
                buildJsonObject {
                    put("id", it.id); put("subject", it.subject); put("component", it.component); put("eventtype", it.eventType)
                    put("timecreated", it.createdAt); put("read", it.isRead); put("contexturl", it.contextUrl); put("customdata", it.customData)
                }
            })
        }
        "courses" -> parseCourses(result).written { list ->
            JsonArray(list.map {
                buildJsonObject {
                    put("id", it.id); put("fullname", it.fullName); put("shortname", it.shortName); put("startdate", it.startsAt); put("enddate", it.endsAt)
                }
            })
        }
        else -> parseCourseState(result).written(::state)
    }

    private fun state(state: CourseState) = buildJsonObject {
        put("course", state.courseId)
        put("section", JsonArray(state.sections.map {
            buildJsonObject {
                put("id", it.id); put("number", it.number); put("title", it.title); put("visible", it.isVisible); put("current", it.isCurrent)
                put("cmlist", JsonArray(it.itemIds.map(::JsonPrimitive)))
            }
        }))
        put("cm", JsonArray(state.items.map {
            buildJsonObject {
                put("id", it.id); put("name", it.name); put("module", it.module); put("visible", it.isVisible)
                put("uservisible", it.isOpenToUser); put("sectionid", it.sectionId); put("url", it.url)
            }
        }))
    }

    private fun <T : Any> Parsed<T>.written(write: (T) -> JsonElement) = data?.let(write) to problems

    @Test
    fun aCallErrorIsNotABrokenAnswer() {
        for (parsed in listOf(parseCourses(CallResult(null, "servicenotavailable")), parseCourseState(CallResult(null, "servicenotavailable")))) {
            assertNull(parsed.data)
            assertEquals("servicenotavailable", parsed.errorcode)
            assertEquals(emptyList(), parsed.problems)
        }
    }

    @Test
    fun tokens() = parsers.checkEach("tokens") { input, out ->
        val tokens = tokenizeHtml(input.text).map { token ->
            when (token.kind) {
                TokenKind.OPEN -> listOf(
                    JsonPrimitive("open"), JsonPrimitive(token.text),
                    JsonArray(token.attributes.map { JsonArray(listOf(JsonPrimitive(it.name), JsonPrimitive(it.value))) }), JsonPrimitive(token.closesItself),
                )
                else -> listOf(JsonPrimitive(token.kind.name.lowercase()), JsonPrimitive(token.text))
            }.let(::JsonArray)
        }
        assertEquals(out, JsonArray(tokens))
    }

    @Test
    fun trees() = parsers.checkEach("trees") { input, out ->
        val root = buildTree(input.text)
        assertEquals(out, JsonArray((listOf(root) + root.elements()).map(::written)))
    }

    private fun written(node: HtmlNode) = buildJsonObject {
        put("tag", node.tag)
        put("attrs", JsonObject(node.attributes.mapValues { JsonPrimitive(it.value) }))
        put("parent", node.parent?.tag)
        put("kids", JsonArray(node.childElements().map { JsonPrimitive(it.tag) }))
        put("text", node.allText())
        put("first", node.firstLine())
        put("firstAll", node.firstLine(emptySet()))
        put("own", node.ownText())
        put("a", node.hasClass("a"))
        put("b", node.hasClass("b"))
    }
}
