package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.reminders.CycleRequest
import dev.ikrar.sulo.core.reminders.Notice
import dev.ikrar.sulo.core.reminders.runNotifyCycle
import dev.ikrar.sulo.core.storage.StoreTurn

/** A notification and its time. */
public class PlannedNotice(public val at: Long, public val notice: PhoneNotice)

/**
 * A phone that never runs Sulo at an alarm, as the iPhone. It is given everything ahead and shows it by itself, so
 * [wakeAt] means nothing to it.
 */
public interface PlanningBoard : NoticeBoard {
    /** All that comes, in place of what was planned before. False when the phone took none of it. */
    public suspend fun plan(notices: List<PlannedNotice>): Boolean
}

/** As long as Sulo goes on without being opened. */
internal const val AHEAD_SEC = 14 * 86_400L

/** iOS keeps 64 and drops the rest without a word. */
internal const val AHEAD_MOST = 60

private const val CYCLES_MOST = 200
private const val PLAN_KEY = "global:noticePlan"

/** What the phone will be told when, if nothing changes until then. Nothing is written down. */
internal suspend fun noticesAhead(store: KeyValueStore, first: Long?, now: Long, request: (at: Long) -> CycleRequest): List<Pair<Long, Notice>> {
    val copy = CopyOnWrite(store)
    val turn = StoreTurn()
    val out = mutableListOf<Pair<Long, Notice>>()
    var at = first
    var cycles = 0
    while (at != null && at <= now + AHEAD_SEC && out.size < AHEAD_MOST && cycles++ < CYCLES_MOST) {
        val time = at
        val result = runNotifyCycle(copy, turn, request(time)) { _, notice -> out += time to notice }
        at = result.nextAt?.takeIf { it > time }
    }
    return out.take(AHEAD_MOST)
}

/** The times the phone was given. */
internal suspend fun readPlan(store: KeyValueStore): List<Long> =
    store.get(PLAN_KEY).orEmpty().trim('[', ']').split(',').mapNotNull { it.trim().toLongOrNull() }

internal suspend fun keepPlan(store: KeyValueStore, times: List<Long>): Unit =
    if (times.isEmpty()) store.remove(listOf(PLAN_KEY)) else store.set(PLAN_KEY, times.distinct().joinToString(",", "[", "]"))

/** Reads what is stored and keeps its own changes to itself. */
private class CopyOnWrite(private val base: KeyValueStore) : KeyValueStore {
    /** Null: taken away. Also what was read, because every cycle reads the same again. */
    private val own = mutableMapOf<String, String?>()

    override suspend fun get(key: String): String? = if (key in own) own[key] else base.get(key).also { own[key] = it }

    override suspend fun set(key: String, value: String) {
        own[key] = value
    }

    override suspend fun remove(keys: List<String>) = keys.forEach { own[it] = null }

    override suspend fun keys(prefix: String): List<String> =
        (base.keys(prefix).filter { it !in own } + own.filter { it.key.startsWith(prefix) && it.value != null }.keys)
}
