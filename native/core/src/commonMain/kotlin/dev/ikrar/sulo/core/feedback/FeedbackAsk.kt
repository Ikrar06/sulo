package dev.ikrar.sulo.core.feedback

import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.coreJson
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.remote.BothLanguages
import dev.ikrar.sulo.core.remote.RemoteConfig
import dev.ikrar.sulo.core.remote.child
import dev.ikrar.sulo.core.remote.readRemoteConfig
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.text.trimSpace
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

private const val DAY = 86_400L
private const val LATER_SEC = 3 * DAY
private const val NEW_INSTALL_WAIT_SEC = 3 * DAY
private const val MOST_TIMES = 2
private const val TEXT_MAX = 240
private val ID = Regex("[a-z0-9][a-z0-9-]{0,39}")

internal const val ASK_STATE_KEY: String = "global:feedbackAsk"
internal const val FIRST_OPENED_KEY: String = "global:firstOpenedAt"

/**
 * "Ada waktu untuk memberi masukan?", announced by the public config. The config names the ask and may word it; the
 * form's address is the app's own, never the config's.
 */
public data class FeedbackAsk(val id: String, /** Null: the app's words. */ val text: BothLanguages?)

/** Null when there is none, or when it is not one Sulo knows. */
public fun feedbackAsk(config: RemoteConfig): FeedbackAsk? {
    val fields = config.announcement.asObject() ?: return null
    val id = fields["id"].asText()?.takeIf(ID::matches) ?: return null
    val words = config.announcement.child("text")
    val indonesian = sentence(words, "id")
    val english = sentence(words, "en")
    return FeedbackAsk(id, if (indonesian != null && english != null) BothLanguages(indonesian, english) else null)
}

private fun sentence(words: JsonObject?, language: String): String? =
    words?.get(language).asText()?.takeIf { it.length <= TEXT_MAX }?.trimSpace()?.ifEmpty { null }

/** What the user said to one ask. */
@Serializable
internal data class AskAnswer(val laterAt: Long?, val laters: Int, val done: Boolean)

/** When Sulo was first opened here, and whether an earlier version's data was there already. */
@Serializable
internal data class FirstOpened(val at: Long, val existing: Boolean)

/** What else is on the screen. The ask is never beside a release notice or a problem. */
public data class AskMoment(val isOnboarded: Boolean, val hasReleaseNotice: Boolean, val hasProblem: Boolean)

/** Why the ask shows or not, in the order it is judged. */
public enum class AskVerdict { NO_ASK, NO_FIRST_OPEN, NOT_ONBOARDED, RELEASE_NOTICE, PROBLEM, NEW_INSTALL, DONE, LATER, SHOW }

internal fun askVerdict(ask: FeedbackAsk?, answer: AskAnswer?, first: FirstOpened?, moment: AskMoment, now: Long): AskVerdict = when {
    ask == null -> AskVerdict.NO_ASK
    first == null -> AskVerdict.NO_FIRST_OPEN
    !moment.isOnboarded -> AskVerdict.NOT_ONBOARDED
    moment.hasReleaseNotice -> AskVerdict.RELEASE_NOTICE
    moment.hasProblem -> AskVerdict.PROBLEM
    !first.existing && now - first.at < NEW_INSTALL_WAIT_SEC -> AskVerdict.NEW_INSTALL
    answer == null -> AskVerdict.SHOW
    answer.done -> AskVerdict.DONE
    answer.laterAt != null && now - answer.laterAt < LATER_SEC -> AskVerdict.LATER
    else -> AskVerdict.SHOW
}

/** [ask] is set only for SHOW. */
public data class AskDecision(val verdict: AskVerdict, val ask: FeedbackAsk?)

public suspend fun decideAsk(store: KeyValueStore, now: Long, moment: AskMoment): AskDecision {
    val ask = feedbackAsk(readRemoteConfig(store))
    val answer = ask?.let { readAnswers(store)[it.id] }
    val verdict = askVerdict(ask, answer, store.readJson<FirstOpened>(FIRST_OPENED_KEY), moment, now)
    return AskDecision(verdict, ask.takeIf { verdict == AskVerdict.SHOW })
}

public enum class AskReply {
    OPENED,

    /** Asked once more after three days; the second time ends it. */
    LATER,
    NEVER,
}

public suspend fun answerAsk(store: KeyValueStore, ask: FeedbackAsk, reply: AskReply, now: Long) {
    val answers = readAnswers(store)
    val before = answers[ask.id] ?: AskAnswer(laterAt = null, laters = 0, done = false)
    val laters = before.laters + 1
    val next = if (reply == AskReply.LATER) AskAnswer(now, laters, done = laters >= MOST_TIMES) else before.copy(done = true)
    store.writeJson(ASK_STATE_KEY, answers + (ask.id to next))
}

/** One answer that cannot be read is dropped; the others stay. */
private suspend fun readAnswers(store: KeyValueStore): Map<String, AskAnswer> {
    val stored = store.readJson<JsonObject>(ASK_STATE_KEY) ?: return emptyMap()
    val answers = mutableMapOf<String, AskAnswer>()
    for ((id, value) in stored) {
        if (!ID.matches(id)) continue
        try {
            answers[id] = coreJson.decodeFromJsonElement<AskAnswer>(value)
        } catch (_: SerializationException) {
            continue
        } catch (_: IllegalArgumentException) {
            continue
        }
    }
    return answers
}

/** At every start of the app or its worker, before anything syncs. Writes only the first time. */
public suspend fun noteStart(store: KeyValueStore, now: Long) {
    if (store.readJson<FirstOpened>(FIRST_OPENED_KEY) != null) return
    val userId = currentUser(store)
    val hadData = userId != null && readUser(store, userId, UserKeys.sync).lastSyncAt != null
    store.writeJson(FIRST_OPENED_KEY, FirstOpened(now, hadData))
}
