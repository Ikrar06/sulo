package dev.ikrar.sulo.core.feedback

import dev.ikrar.sulo.core.remote.BothLanguages
import dev.ikrar.sulo.core.remote.REMOTE_CONFIG_KEY
import dev.ikrar.sulo.core.remote.RemoteConfig
import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.bool
import dev.ikrar.sulo.core.support.checkEach
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.int
import dev.ikrar.sulo.core.support.long
import dev.ikrar.sulo.core.support.read
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.support.textOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

private const val START = 1_800_000_000L

class FeedbackAskTest {
    private val vectors = coreVectors("status")

    private fun configWith(announcement: JsonElement) = RemoteConfig(true, 120, "", 0, announcement = announcement)

    @Test
    fun onlyAnAskSuloKnows() = vectors.checkEach("asks") { input, out ->
        val expected = if (out is JsonNull) null else FeedbackAsk(out["id"].text, out["text"].let { if (it is JsonNull) null else BothLanguages(it["id"].text, it["en"].text) })
        assertEquals(expected, feedbackAsk(configWith(input)))
    }

    @Test
    fun theOrderOfTheRules() = vectors.checkEach("verdicts") { input, out ->
        val ask = if (input["ask"].bool) FeedbackAsk("a", null) else null
        val moment = AskMoment(input["onboarded"].bool, input["releaseNotice"].bool, input["problem"].bool)
        assertEquals(out.text, askVerdict(ask, input["answer"].read(), input["first"].read(), moment, START).name.lowercase())
    }

    @Test
    fun answersAreRemembered() = vectors.checkEach("askStories") { story, out ->
        val kept = vectors.getValue("kept")[story["kept"].int].jsonObject
        val store = MemoryStore(kept.mapValues { it.value.toString() })
        var now = START
        runBlocking {
            for ((step, expected) in story["steps"].jsonArray.zip(out.jsonArray)) {
                now += step["wait"].long
                val id = step["id"].textOrNull
                val announcement = if (id == null) "" else ""","announcement":{"id":"$id"}"""
                store.set(REMOTE_CONFIG_KEY, """{"enabled":true,"minIntervalMinutes":120,"message":"","fetchedAt":0$announcement}""")
                if (step["start"].bool) noteStart(store, now)
                val decision = decideAsk(store, now, AskMoment(isOnboarded = true, hasReleaseNotice = false, hasProblem = step["problem"].bool))
                assertEquals(expected["verdict"].text, decision.verdict.name.lowercase())
                assertEquals(if (decision.verdict == AskVerdict.SHOW) id else null, decision.ask?.id)
                val reply = step["reply"].textOrNull
                if (reply != null && id != null) answerAsk(store, FeedbackAsk(id, null), AskReply.valueOf(reply.uppercase()), now)
                assertEquals(expected["state"], store.json(ASK_STATE_KEY))
                assertEquals(expected["first"], store.json(FIRST_OPENED_KEY))
            }
        }
    }
}
