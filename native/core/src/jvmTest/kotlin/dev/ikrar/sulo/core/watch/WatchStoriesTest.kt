package dev.ikrar.sulo.core.watch

import dev.ikrar.sulo.core.account.ACCOUNT_PENDING_KEY
import dev.ikrar.sulo.core.model.SyncOutcome
import dev.ikrar.sulo.core.notify.numericId
import dev.ikrar.sulo.core.platform.coreJson
import dev.ikrar.sulo.core.request.TestClock
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.bool
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.int
import dev.ikrar.sulo.core.support.long
import dev.ikrar.sulo.core.support.plain
import dev.ikrar.sulo.core.support.text
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** The app and its worker over one recorded story. */
private class WatchedPhone(story: JsonElement) {
    val store = MemoryStore(story["initial"].jsonObject.mapValues { it.value.toString() })
    private val clock = TestClock()
    private val turn = StoreTurn()
    private var plan: WatchPlan? = null
    private var memory = EMPTY_MEMORY
    private var held = emptyList<WatchNews>()
    private var queue = emptyList<WatchAnswer>()

    suspend fun open(step: JsonElement): JsonElement {
        clock.now = step["now"].long
        if (step["op"].text == "answered") store.remove(listOf(ACCOUNT_PENDING_KEY))
        if (step["op"].text == "other-account") store.set(ACCOUNT_PENDING_KEY, """{"userId":9,"detectedAt":${clock.now},"lastCheckAt":${clock.now}}""")
        val applied = applyWatchAnswers(store, clock, turn, { 1.0 }, if (step["isReversed"].bool) queue.reversed() else queue)
        val told = markChangesHandled(store, turn, clock.now)
        plan = readWatchPlan(store, clock.now, step["on"].bool, step["connected"].bool)
        memory = EMPTY_MEMORY
        held = emptyList()
        queue = emptyList()
        val outcomes = applied.map { JsonObject(mapOf("ranAt" to JsonPrimitive(it.ranAt), "outcome" to coreJson.encodeToJsonElement<SyncOutcome?>(it.outcome))) }
        return JsonObject(mapOf("applied" to JsonArray(outcomes), "told" to JsonPrimitive(told), "plan" to coreJson.encodeToJsonElement(plan)))
    }

    fun check(step: JsonElement): JsonElement {
        val now = step["now"].long
        val radarIds = longs(step["radarIds"])
        val plan = checkNotNull(plan)
        val (outcome, found) = check(plan, memory, now, step["body"].text, radarIds)
        val notices = found?.let { watchNotices(plan, it.news, held, now, step["minute"].int) }
        memory = found?.memory ?: memory
        held = notices?.hold ?: held
        // The gate's own reading, written down again, must be as good as Moodle's text.
        val kept = watchAnswer(now, now - 60, radarIds, outcome)
        queue = queue + (kept ?: WatchAnswer(now, now - 60, radarIds, step["body"].text))
        return JsonObject(
            mapOf(
                "found" to (found?.let { JsonObject(mapOf("news" to coreJson.encodeToJsonElement(it.news), "memory" to coreJson.encodeToJsonElement(it.memory))) } ?: JsonNull),
                "send" to (notices?.send?.map(::written)?.let(::JsonArray) ?: JsonNull),
                "hold" to coreJson.encodeToJsonElement(notices?.hold),
            ),
        )
    }

    /** With the vectors' bare words. */
    private fun written(notice: WatchNotice): JsonElement {
        val course = notice.courseName ?: "?"
        val (title, body) = when (notice.news?.kind) {
            null -> "${notice.count}" to if (notice.courses > 0) "${notice.courses}" else course
            NewsKind.GRADE_FEEDBACK, NewsKind.FORUM -> "" to course
            else -> notice.name.orEmpty() to course
        }
        val id = numericId(notice.id)
        return JsonObject(mapOf("id" to JsonPrimitive(notice.id), "numericId" to JsonPrimitive(id), "title" to JsonPrimitive(title), "body" to JsonPrimitive(body)))
    }
}

class WatchStoriesTest {
    @Test
    fun checksAnswersAndPlans() {
        val wrong = coreVectors("watch").getValue("stories").jsonArray.mapIndexedNotNull { index, story ->
            runCatching { replay(story) }.exceptionOrNull()?.let { "story ${index + 1}, $it" }
        }
        assertEquals(emptyList(), wrong)
    }

    private fun replay(story: JsonElement) = runBlocking {
        val phone = WatchedPhone(story)
        val expected = story["initial"].jsonObject.toMutableMap()
        for ((index, step) in story["steps"].jsonArray.withIndex()) {
            val out = step["out"].jsonObject
            val isCheck = step["op"].text == "check"
            val got = if (isCheck) phone.check(step) else phone.open(step)
            for ((key, value) in got.jsonObject) assertEquals(out.getValue(key).plain(), value.plain(), "step $index $key")
            if (isCheck) continue
            expected += out.getValue("changed").jsonObject
            expected -= out.getValue("removed").jsonArray.map { it.text }.toSet()
            for (key in expected.keys + phone.store.data.keys) {
                assertEquals((expected[key] ?: JsonNull).plain(), phone.store.json(key).plain(), "step $index $key")
            }
        }
    }

    private val day = 86_400L

    @Test
    fun twoWeeksWithoutSulo() = runBlocking {
        val store = MemoryStore()
        assertFalse(pauseIfIdle(store, 100 * day), "never before a first opening")
        assertNull(markOpened(store, 0))
        assertFalse(pauseIfIdle(store, 13 * day))
        assertEquals(0L, markOpened(store, 13 * day))
        assertFalse(pauseIfIdle(store, 27 * day - 1))
        assertTrue(pauseIfIdle(store, 27 * day))
        assertFalse(pauseIfIdle(store, 28 * day), "told once")
        assertEquals(27 * day, readIdlePause(store))
        assertEquals(13 * day, markOpened(store, 30 * day))
        assertFalse(pauseIfIdle(store, 29 * day), "the clock was set back")
        assertTrue(pauseIfIdle(store, 43 * day), "two weeks from then on")
        markOpened(store, 43 * day)
        assertNull(readIdlePause(store))
    }

    @Test
    fun twoLateChecksInARow() {
        fun late(by: Long) = CheckTiming(ranAt = 10_000 + by, plannedAt = 10_000)
        val limit = 7200L
        assertFalse(isSleepHelpDue(emptyList()))
        assertFalse(isSleepHelpDue(listOf(late(limit + 60))))
        assertFalse(isSleepHelpDue(listOf(late(limit), late(limit))))
        assertFalse(isSleepHelpDue(listOf(late(limit + 60), late(60), late(limit + 60))))
        assertTrue(isSleepHelpDue(listOf(late(0), late(limit + 60), late(limit + 1))))
    }

    @Test
    fun aPlanLastsTwoDays() {
        val plan = coreJson.decodeFromString<WatchPlan>(coreVectors("watch").getValue("stories").jsonArray[0]["steps"][0]["out"]["plan"].toString())
        assertFalse(isPlanStale(plan, plan.writtenAt + 2 * day))
        assertTrue(isPlanStale(plan, plan.writtenAt + 2 * day + 1))
    }
}
