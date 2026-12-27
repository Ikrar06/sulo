package dev.ikrar.sulo.core.watch

import dev.ikrar.sulo.core.model.BackoffState
import dev.ikrar.sulo.core.model.BudgetState
import dev.ikrar.sulo.core.model.RequestSource
import dev.ikrar.sulo.core.notify.numericId
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.coreJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.radar.FAR_TASK_DAYS
import dev.ikrar.sulo.core.radar.TASK_MODULES
import dev.ikrar.sulo.core.remote.KeepAlive
import dev.ikrar.sulo.core.reminders.MAX_COURSE_NOTICES
import dev.ikrar.sulo.core.request.BUDGET_KEY
import dev.ikrar.sulo.core.request.GateOutcome
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.request.OutcomeKind
import dev.ikrar.sulo.core.request.Reservation
import dev.ikrar.sulo.core.request.afterFailure
import dev.ikrar.sulo.core.request.afterNetworkFailure
import dev.ikrar.sulo.core.request.interpretBatch
import dev.ikrar.sulo.core.request.readBudget
import dev.ikrar.sulo.core.request.reserveRequest
import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.assertSame
import dev.ikrar.sulo.core.support.bool
import dev.ikrar.sulo.core.support.double
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.int
import dev.ikrar.sulo.core.support.intOrNull
import dev.ikrar.sulo.core.support.long
import dev.ikrar.sulo.core.support.longOrNull
import dev.ikrar.sulo.core.support.plain
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.support.textOrNull
import dev.ikrar.sulo.core.support.vectors
import dev.ikrar.sulo.core.time.Clock
import dev.ikrar.sulo.core.time.DayWindow
import dev.ikrar.sulo.core.time.localDateKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray

/** One check's answer as the worker sees it: read by the gate first, then compared. Null: nothing may be said. */
internal fun check(plan: WatchPlan, memory: WatchMemory, now: Long, body: String, radarIds: List<Long>): Pair<GateOutcome, WatchFindings?> {
    val reply = HttpReply(HttpReplyKind.ANSWER, 200, mapOf("content-type" to "application/json"), body)
    val outcome = interpretBatch(reply, watchCalls(plan, now, radarIds))
    return outcome to if (outcome.kind == OutcomeKind.OK) findNews(plan, memory, now, outcome.results, radarIds) else null
}

internal fun longs(list: JsonElement): List<Long> = list.jsonArray.map { it.long }

/** The app's words around a notice, as the plan of 1.2.0 carried them. */
private fun words(notice: WatchNotice): Pair<String, String> {
    val course = notice.courseName ?: "Mata kuliah lain"
    return when (notice.news?.kind) {
        null -> if (notice.courses > 0) "${notice.count} kabar baru dari ${notice.courses} mata kuliah" to "Buka Sulo untuk melihat semuanya."
        else "${notice.count} hal baru di $course" to "Buka Sulo untuk melihatnya."
        NewsKind.TASK_ADDED, NewsKind.TASK_ACTIVITY -> "Tugas baru: ${notice.name}" to course
        NewsKind.DUE_CHANGED -> "Tenggat berubah: ${notice.name}" to course
        NewsKind.GRADE_FEEDBACK -> "Nilai baru keluar untuk $course" to "Buka untuk melihatnya di SIKOLA."
        NewsKind.FORUM -> "Kabar baru di forum $course" to ""
        NewsKind.MATERIAL -> "Materi baru di $course" to notice.name.orEmpty()
    }
}

/** packages/core/src/watch/vectors.json, which 1.2.0's worker follows too. */
class SharedWatchVectorsTest {
    private val all = vectors("packages/core/src/watch/vectors.json")
    private val plan = coreJson.decodeFromJsonElement<WatchPlan>(all.getValue("plan"))
    private val pace = checkNotNull(plan.remote.config).keepAlive

    private fun each(group: String, test: (JsonElement) -> Unit) {
        val cases = all.getValue(group).jsonArray
        val wrong = cases.mapNotNull { case -> runCatching { test(case) }.exceptionOrNull()?.let { "$group ${case["name"].textOrNull ?: case}: $it" } }
        assertEquals(emptyList(), wrong)
        check(cases.isNotEmpty())
    }

    private fun context(it: JsonElement) = CheckContext(it["minuteOfDay"].int, it["powerSave"].bool, it["usedToday"].int, it["callsToday"].int)

    /** What the old plan carried is a constant of the core now. */
    @Test
    fun theLimitsAreTheSame() {
        val budget = all.getValue("plan")["budget"]
        val limits = listOf(
            Limits.SOFT_DAILY_POSTS, Limits.WATCH_STOP_POSTS, Limits.WATCH_STOP_CALLS, Limits.DAILY_BUDGET, Limits.DAILY_CALL_BUDGET,
            Limits.LOOP_GUARD_POSTS, Limits.LOOP_GUARD_WINDOW_SEC, Limits.LOOP_GUARD_PAUSE_SEC,
        )
        val names = listOf("softPosts", "watchStopPosts", "watchStopCalls", "hardPosts", "callLimit", "loopPosts", "loopWindowSec", "loopPauseSec")
        assertEquals(names.map { budget[it].int }, limits)
        val old = all.getValue("plan")
        assertEquals(old["farTaskSec"].long, FAR_TASK_DAYS * 86_400L)
        assertEquals(old["maxCourseNotices"].int, MAX_COURSE_NOTICES)
        assertEquals(old["taskModules"].jsonArray.map { it.text }.toSet(), TASK_MODULES)
        assertEquals(old["schedule"]["radarMax"].int, Limits.RADAR_AUTO_MAX)
    }

    @Test
    fun whenToCheck() {
        each("delay") { assertEquals(it["out"].intOrNull, nextDelayMinutes(pace, context(it["ctx"]))) }
        each("radarDue") { assertEquals(it["out"].bool, isRadarDue(pace, context(it["ctx"]), it["index"].int)) }
        each("radarFits") { assertEquals(it["out"].bool, radarFits(it["callsToday"].int, it["base"].int, it["radar"].int)) }
        each("stopped") { assertEquals(it["out"].bool, isWatchDone(it["used"].int, it["calls"].int)) }
        each("quiet") {
            val quiet = it["quiet"]
            assertEquals(it["out"].bool, quiet["enabled"].bool && DayWindow(quiet["startMin"].int, quiet["endMin"].int).contains(it["minute"].int))
        }
        each("pickRadar") {
            val turn = pickRadar(longs(it["courseIds"]), it["cursor"].int, it["max"].int)
            assertEquals(longs(it["out"]["ids"]) to it["out"]["cursor"].int, turn.courseIds to turn.cursor)
        }
        each("numericId") { assertEquals(it["out"].int, numericId(it["id"].text)) }
    }

    /** The gate's own budget and backoff do what the worker's copies did. */
    @Test
    fun theSharedBudgetAndBackoff() {
        each("reserve") {
            val store = MemoryStore()
            val clock = object : Clock {
                override fun nowSeconds() = it["now"].long
                override fun timeZone() = "Asia/Makassar"
            }
            // The vectors name a day of their own; the core asks the clock.
            val today = localDateKey(it["now"].long, "Asia/Makassar")
            fun dated(state: JsonElement) = coreJson.decodeFromJsonElement<BudgetState>(state).let { s -> s.copy(date = if (s.date == it["today"].text) today else "2000-01-01") }
            val (isOk, next) = runBlocking {
                if (it["state"] !is JsonNull) store.writeJson(BUDGET_KEY, dated(it["state"]))
                val wanted = Reservation(RequestSource.WATCH, it["calls"].int, dailyBudget = Limits.WATCH_STOP_POSTS, dailyCallBudget = Limits.WATCH_STOP_CALLS)
                reserveRequest(store, clock, wanted) to readBudget(store, clock)
            }
            assertEquals(it["out"]["ok"].bool, isOk)
            assertEquals(dated(it["out"]["next"]), next)
        }
        fun previous(it: JsonElement) = if (it["prev"] is JsonNull) BackoffState(0, 0) else coreJson.decodeFromJsonElement(it["prev"])
        each("backoff") { assertSame(it["out"], afterFailure(previous(it), it["now"].long, it["retryAfter"].longOrNull) { it["random"].double }) }
        each("networkBackoff") { assertSame(it["out"], afterNetworkFailure(previous(it), it["now"].long) { it["random"].double }) }
    }

    @Test
    fun whatIsAsked() = each("batch") {
        val calls = watchCalls(plan, it["now"].long, longs(it["radarIds"]))
        assertEquals(it["out"].jsonArray.map { call -> call["methodname"].text to call["args"].plain() }, calls.map { call -> call.methodname to call.args.plain() })
    }

    @Test
    fun whatIsNews() = each("detect") {
        val memory = coreJson.decodeFromJsonElement<WatchMemory>(it["overlay"])
        val (outcome, found) = check(plan, memory, it["now"].long, it["results"].toString(), longs(it["radarIds"]))
        val expected = it["out"]
        assertEquals(expected["status"].text, if (outcome.kind == OutcomeKind.LOGIN_REQUIRED) "expired" else if (found == null) "unsure" else "ok")
        if (found != null) {
            assertSame(expected["changes"], found.news)
            assertSame(expected["overlay"], found.memory)
        }
    }

    @Test
    fun whatIsSaid() = each("notices") {
        fun news(name: String) = it[name].jsonArray.map { item -> coreJson.decodeFromJsonElement<WatchNews>(item) }
        val notices = watchNotices(plan, news("changes"), news("held"), it["now"].long, it["minute"].int)
        val expected = it["out"]["send"].jsonArray.map { n -> listOf(n["id"].text, n["numericId"].text, n["title"].text, n["body"].text) }
        assertEquals(expected, notices.send.map { n -> words(n).let { (title, body) -> listOf(n.id, "${numericId(n.id)}", title, body) } })
        assertEquals(it["out"]["hold"].jsonArray.map { n -> n["key"].text }, notices.hold.map { n -> n.key })
    }

    @Test
    fun theConfigIsReadAsPermissionOnlyWhenItIsWhole() {
        each("remoteParse") {
            val body = it["body"].textOrNull
            val status = it["status"].int
            val reply = if (status == 0) HttpReply(HttpReplyKind.NETWORK_ERROR) else HttpReply(HttpReplyKind.ANSWER, status, body = body.orEmpty())
            val read = readWorkerConfig(reply)
            assertEquals(it["out"]["kind"].text, read.kind.name.lowercase())
            assertSame(it["out"]["config"], read.config)
        }
        each("remoteReadDue") { assertEquals(it["out"].bool, isConfigReadDue(it["lastReadAt"].long, it["now"].long)) }
    }

    @Test
    fun whatTheWorkerMayDo() = each("remoteDecide") {
        val state = it["state"]
        val config = state["config"].takeIf { c -> c !is JsonNull }?.let { c -> coreJson.decodeFromJsonElement<WorkerConfig>(c) }
        val decision = decideWatch(RemoteState(state["now"].long, state["lastAppAt"].long, state["configOkAt"].long, config, state["installedCode"].intOrNull))
        assertEquals(it["out"].plain(), written(decision).plain())
    }

    private fun written(decision: WatchDecision): JsonObject {
        fun schedule(pace: KeepAlive) = JsonObject(
            mapOf(
                "dayIntervalMin" to JsonPrimitive(pace.dayIntervalMinutes), "nightIntervalMin" to JsonPrimitive(pace.nightIntervalMinutes),
                "softDayIntervalMin" to JsonPrimitive(pace.softDayIntervalMinutes), "radarEvery" to JsonPrimitive(pace.radarEvery),
            ),
        )
        return when (decision.action) {
            WatchAction.PAUSE -> JsonObject(mapOf("action" to JsonPrimitive("paused")))
            WatchAction.HOLD -> JsonObject(
                mapOf("action" to JsonPrimitive("hold"), "reason" to JsonPrimitive(decision.reason?.name?.lowercase()), "intervalMin" to JsonPrimitive(HOLD_INTERVAL_MIN)),
            )
            WatchAction.CHECK -> JsonObject(mapOf("action" to JsonPrimitive("check"), "schedule" to schedule(checkNotNull(decision.pace))))
        }
    }
}
