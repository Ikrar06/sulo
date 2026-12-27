package dev.ikrar.sulo.core.view

import dev.ikrar.sulo.core.model.BudgetState
import dev.ikrar.sulo.core.model.SessionState
import dev.ikrar.sulo.core.model.SkipReason
import dev.ikrar.sulo.core.model.SyncOutcome
import dev.ikrar.sulo.core.model.SyncResult
import dev.ikrar.sulo.core.remote.RemoteConfig
import dev.ikrar.sulo.core.request.NOW
import dev.ikrar.sulo.core.request.TestClock
import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.bool
import dev.ikrar.sulo.core.support.checkEach
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.int
import dev.ikrar.sulo.core.support.intOrNull
import dev.ikrar.sulo.core.support.longOrNull
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.support.textOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking

private const val START = 1_800_000_000L

class StatusLineTest {
    private val vectors = coreVectors("status")

    @Test
    fun theFirstThatIsTrueWins() = vectors.checkEach("lines") { state, out ->
        val outcome = state["outcome"].text.takeIf { it != "none" }?.let { SyncOutcome(SyncResult.valueOf(it.uppercase())) }
        val input = StatusInput(
            config = RemoteConfig(state["enabled"].bool, 120, "", 0),
            session = SessionState.valueOf(state["session"].text),
            lastOutcome = outcome,
            budget = BudgetState(state["date"].text, state["used"].int, calls = state["calls"].intOrNull),
            lastSyncAt = state["lastSyncAt"].longOrNull,
            now = START,
            timeZone = "Asia/Makassar",
            isSyncing = state["syncing"].bool,
            isOnline = state["online"].bool,
            areNotificationsAllowed = state["notifications"].bool,
        )
        assertEquals(out.textOrNull, statusLine(input)?.name?.lowercase()?.replace("day_limit", "limit"))
    }

    @Test
    fun aTapThatSentNothing() = vectors.checkEach("taps") { tap, out ->
        val reason = tap["reason"].textOrNull?.let(SkipReason::valueOf)
        val outcome = SyncOutcome(if (reason == null) SyncResult.OK else SyncResult.SKIPPED, reason = reason)
        assertEquals(out.bool, isAlreadyUpToDate(outcome, tap["lastSyncAt"].longOrNull, START))
    }

    /** Each stored value alone is enough for its line; with all of them the order decides. */
    @Test
    fun whatIsStoredDecides() = runBlocking {
        val clock = TestClock()
        val stored = listOf(
            StatusLine.DISABLED_REMOTELY to ("global:remoteConfig" to """{"enabled":false,"minIntervalMinutes":120,"message":"","fetchedAt":1}"""),
            StatusLine.SESSION_EXPIRED to ("global:session" to """{"state":"EXPIRED","userId":5,"checkedAt":1}"""),
            StatusLine.SYNCING to ("global:syncLock" to LOCK),
            StatusLine.PARSER_BROKEN to ("global:syncStatus" to """{"lastAttemptAt":1,"lastOutcome":{"status":"parser_broken","where":"x"}}"""),
            StatusLine.DAY_LIMIT to ("global:budget" to """{"date":"2026-11-13","used":150}"""),
            StatusLine.STALE to ("u:5:sync" to """{"lastSyncAt":1000,"lastCourseListAt":null}"""),
        )
        suspend fun line(values: Map<String, String>, isOnline: Boolean = true, mayNotify: Boolean = true) =
            readStatusLine(MemoryStore(values + ("global:currentUser" to "5")), clock, isOnline, mayNotify)
        for ((expected, value) in stored) assertEquals(expected, line(mapOf(value)))
        for (from in stored.indices) assertEquals(stored[from].first, line(stored.drop(from).associate { it.second }))
        assertEquals(null, line(emptyMap()))
        assertEquals(StatusLine.OFFLINE, line(emptyMap(), isOnline = false))
        assertEquals(StatusLine.NOTIFICATIONS_OFF, line(emptyMap(), mayNotify = false))
        val pending = "global:accountPending" to """{"userId":6,"detectedAt":1,"lastCheckAt":1,"deferredAt":null}"""
        assertEquals(null, line(stored.associate { it.second } + pending, isOnline = false))
    }

    private companion object {
        val LOCK = """{"cycleId":"t","expiresAt":${NOW + 60}}"""
    }
}
