package dev.ikrar.sulo.core.request

import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import kotlin.test.Test
import kotlin.test.assertEquals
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
        // Owner's decision of 26 Dec 2026. limits.ts has it once feat/extension-2.0.0 is merged; the same value then.
        val decided = mapOf("UPLOAD_TIMEOUT_MS" to "240000")
        val actual = Limits::class.java.declaredFields.filter { it.name != "INSTANCE" }
            .associate { it.isAccessible = true; it.name to it.get(Limits).toString() }
        assertEquals((expected + decided).toSortedMap(), actual.toSortedMap())
    }
}
