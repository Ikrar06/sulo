package dev.ikrar.sulo.core.request

import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.model.BackoffState
import dev.ikrar.sulo.core.model.ClientRefusal
import dev.ikrar.sulo.core.model.RequestSource
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.platform.HttpClient
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.support.MemoryStore
import kotlin.test.Test
import kotlinx.coroutines.runBlocking
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

class LimitsTest {
    /** Names that differ from limits.ts because an object there became separate constants here. */
    private val renamed = mapOf(
        "LOOP_GUARD.posts" to "LOOP_GUARD_POSTS",
        "LOOP_GUARD.windowSec" to "LOOP_GUARD_WINDOW_SEC",
        "LOOP_GUARD.pauseSec" to "LOOP_GUARD_PAUSE_SEC",
        "QUIET_HOURS.startHour" to "QUIET_START_HOUR",
        "QUIET_HOURS.endHour" to "QUIET_END_HOUR",
        "EXTENSION_WATCH.activeMinutes" to "WATCH_ACTIVE_MIN",
        "EXTENSION_WATCH.idleMinutes" to "WATCH_IDLE_MIN",
        "EXTENSION_WATCH.slackMinutes" to "WATCH_SLACK_MIN",
        "EXTENSION_WATCH.popupFreshMinutes" to "POPUP_FRESH_MIN",
        "EXTENSION_WATCH.limits.activeMinutes.max" to "WATCH_ACTIVE_MAX_MIN",
        "EXTENSION_WATCH.limits.idleMinutes.max" to "WATCH_IDLE_MAX_MIN",
        "SESSKEY_FALLBACK_POPUP_GAP_H" to "SESSKEY_FALLBACK_GAP_H",
    )

    private fun flat(name: String, value: JsonElement): List<Pair<String, String>> = when (value) {
        is JsonObject -> value.flatMap { (key, part) -> flat("$name.$key", part) }
        is JsonArray -> listOf(name to value.joinToString(", ", "[", "]"))
        else -> listOf(name to value.toString().trim('"'))
    }

    /** Every limit of limits.ts, both ways: none missing here, none that exists only here. */
    @Test
    fun theSameLimitsAsTypeScript() {
        val all = coreVectors("time").getValue("limits").jsonObject
        val watch = all.getValue("EXTENSION_WATCH")
        // The least minutes are the ordinary ones.
        for (kind in listOf("activeMinutes", "idleMinutes")) assertEquals(watch[kind], watch["limits"][kind]["min"])
        val expected = all.flatMap { (name, value) -> flat(name, value) }.filterNot { it.first.endsWith("Minutes.min") }
            .associate { (name, value) -> (renamed[name] ?: name.replace('.', '_').uppercase()) to value }
        val actual = Limits::class.java.declaredFields.filter { it.name != "INSTANCE" }
            .associate { it.isAccessible = true; it.name to it.get(Limits).toString() }
        assertEquals(expected.toSortedMap(), actual.toSortedMap())
    }

    /** The phone checks every few minutes, so one hiccup of SIKOLA costs minutes; trouble that stays is asked ever less. */
    @Test
    fun oneHiccupCostsThePhoneMinutes() = runBlocking {
        val site = Site(HttpReply(HttpReplyKind.ANSWER, 503))
        for (minutes in listOf(10, 30, 60, 180, 180)) site.assertWaits(minutes)
        // A lost line is the phone's own, and never asked more often than before.
        val line = Site(HttpReply(HttpReplyKind.NETWORK_ERROR))
        for (minutes in listOf(10, 30, 30, 30, 60, 180)) line.assertWaits(minutes, RequestSource.BACKGROUND)
        site.answer = FINE
        assertEquals(OutcomeKind.OK, site.ask().kind)
        assertEquals(BackoffState(0, 0), readBackoff(site.store))
        // SIKOLA may ask for longer, and gets it.
        site.answer = HttpReply(HttpReplyKind.ANSWER, 429, mapOf("Retry-After" to "7200"))
        site.assertWaits(120)
    }

    /** Only the phone lost its signal: the student's own tap goes out at once, and what Sulo does by itself waits. */
    @Test
    fun aTapDoesNotWaitForALostLine() = runBlocking {
        val taps = setOf(RequestSource.MANUAL, RequestSource.ATTENDANCE, RequestSource.SUBMIT, RequestSource.SIGN_IN, RequestSource.MATERIAL)
        for (source in RequestSource.entries) {
            val site = Site(HttpReply(HttpReplyKind.NETWORK_ERROR))
            site.ask(RequestSource.BACKGROUND)
            site.answer = FINE
            assertEquals(if (source in taps) null else ClientRefusal.BACKING_OFF, site.ask(source).refusal, "$source")
        }
        // Tapping without a signal starts no wait either.
        val offline = Site(HttpReply(HttpReplyKind.NETWORK_ERROR))
        repeat(3) { assertEquals(null, offline.ask().refusal) }
        assertEquals(BackoffState(0, 0), readBackoff(offline.store))
        // SIKOLA in trouble is left alone, whoever asks.
        for (source in taps) {
            val site = Site(HttpReply(HttpReplyKind.ANSWER, 503))
            site.ask(RequestSource.BACKGROUND)
            site.answer = FINE
            assertEquals(ClientRefusal.BACKING_OFF, site.ask(source).refusal, "$source")
        }
    }

    /** What Sulo does by itself can never use up what the student may still tap today. */
    @Test
    fun checksByThemselvesLeaveRoomForTaps() = runBlocking {
        val days = mapOf(
            """"used":${NativeLimits.DAILY_BUDGET - NativeLimits.TAP_RESERVE_POSTS}""" to """"used":${NativeLimits.DAILY_BUDGET}""",
            """"used":5,"calls":${NativeLimits.DAILY_CALL_BUDGET - NativeLimits.TAP_RESERVE_CALLS}""" to """"used":5,"calls":${NativeLimits.DAILY_CALL_BUDGET}""",
        )
        for ((reserved, over) in days) {
            for (source in RequestSource.entries) {
                val isByItself = source in setOf(RequestSource.BACKGROUND, RequestSource.WATCH, RequestSource.STARTUP, RequestSource.IDLE)
                assertEquals(if (isByItself) ClientRefusal.BUDGET_EXHAUSTED else null, Site(FINE, reserved).ask(source).refusal, "$source $reserved")
                assertEquals(if (source == RequestSource.SUBMIT) null else ClientRefusal.BUDGET_EXHAUSTED, Site(FINE, over).ask(source).refusal, "$source $over")
            }
        }
    }

    /**
     * Fifteen courses on a tablet that stays open for twelve hours, on Wi-Fi the rest of the day, with sixty openings and
     * pulls: the day has to be enough. The numbers are those of CheckPace and CheckRun.
     */
    @Test
    fun aHeavyDayFits() {
        val courses = 15
        val quick = 2 + courses
        val whole = quick + 2 * courses + 2
        fun posts(calls: Int) = (calls + NativeLimits.CALLS_PER_REQUEST - 1) / NativeLimits.CALLS_PER_REQUEST
        val byItself = 12 * 30 + 5 * 12 + 7
        val byTap = 60
        val automatic = Quota(byItself, byItself * quick)
        val all = Quota(automatic.posts + byTap * (1 + posts(whole - quick)), automatic.calls + byTap * whole)
        assertTrue(automatic.posts <= NativeLimits.DAILY_BUDGET - NativeLimits.TAP_RESERVE_POSTS && all.posts <= NativeLimits.DAILY_BUDGET, "$automatic $all")
        assertTrue(automatic.calls <= NativeLimits.DAILY_CALL_BUDGET - NativeLimits.TAP_RESERVE_CALLS && all.calls <= NativeLimits.DAILY_CALL_BUDGET, "$automatic $all")
    }

    private class Site(var answer: HttpReply, day: String = """"used":0""") : HttpClient, GateHost {
        val store = MemoryStore(mapOf(BUDGET_KEY to """{"date":"2026-11-13",$day}"""))
        val clock = TestClock()
        private val gate = SikolaGate(Scheduler(this, store, clock, { 1.0 }), store, clock, this, NativeLimits.gateSettings())

        override suspend fun send(request: HttpRequest): HttpReply = answer
        override suspend fun sesskey(): String = "SESSKEY001"
        override suspend fun updateRequired(): Boolean = false
        override suspend fun waitBeforeConfirming() = Unit
        override suspend fun onSessionEnded(why: String) = Unit

        suspend fun ask(source: RequestSource = RequestSource.MANUAL) = gate.callBatch(listOf(MoodleCalls.sessionTimeRemaining()), RequestOptions(source))

        suspend fun assertWaits(minutes: Int, source: RequestSource = RequestSource.MANUAL) {
            assertEquals(null, ask(source).refusal)
            clock.now += minutes * 60L - 1
            assertEquals(ClientRefusal.BACKING_OFF, ask(source).refusal, "$minutes minutes")
            clock.now += 1
        }
    }
}

private val FINE = HttpReply(HttpReplyKind.ANSWER, 200, mapOf("Content-Type" to "application/json"), """[{"error":false,"data":{"userid":7,"timeremaining":900}}]""")
