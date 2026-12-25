package dev.ikrar.sulo.core.request

import dev.ikrar.sulo.core.support.coreVectors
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
        "SESSKEY_FALLBACK_POPUP_GAP_H" to "SESSKEY_FALLBACK_GAP_H",
    )

    private fun flat(name: String, value: JsonElement): List<Pair<String, String>> = when (value) {
        is JsonObject -> value.map { (key, part) -> "$name.$key" to part.toString() }
        is JsonArray -> listOf(name to value.joinToString(", ", "[", "]"))
        else -> listOf(name to value.toString().trim('"'))
    }

    /** Every limit of limits.ts, both ways: none missing here, none that exists only here. */
    @Test
    fun theSameLimitsAsTypeScript() {
        // The extension's own watching while a computer is idle or locked; the phone has the watch plan instead.
        val limits = coreVectors("time").getValue("limits").jsonObject - "EXTENSION_WATCH"
        val expected = limits.flatMap { (name, value) -> flat(name, value) }
            .associate { (name, value) -> (renamed[name] ?: name.replace('.', '_').uppercase()) to value }
        val actual = Limits::class.java.declaredFields.filter { it.name != "INSTANCE" }
            .associate { it.isAccessible = true; it.name to it.get(Limits).toString() }
        assertEquals(expected.toSortedMap(), actual.toSortedMap())
    }
}
