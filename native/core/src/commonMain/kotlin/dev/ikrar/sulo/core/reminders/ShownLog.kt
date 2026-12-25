package dev.ikrar.sulo.core.reminders

import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.coreJson
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

private const val SHOWN_LOG_KEY = "global:notifyLog"
private const val SHOWN_MAX = 20
private const val TEST_KIND = "test"

/** One shown notification for the bug report: its kind and time, never a task, a course or a word of it. */
@Serializable
public data class ShownEntry(val at: Long, val kind: String, /** Minutes before the due time, or "snooze". */ val stage: String? = null)

internal fun shownEntry(notice: Notice, at: Long): ShownEntry {
    val stage = if (notice.kind == NoticeKind.TASK) notice.key.split(':').getOrNull(2) else null
    return ShownEntry(at, notice.kind.key, stage)
}

/** Newest first. Entries that cannot be read are left out. */
public suspend fun readShownLog(store: KeyValueStore): List<ShownEntry> {
    val kinds = NoticeKind.entries.map { it.key } + TEST_KIND
    return store.readJson<List<JsonElement>>(SHOWN_LOG_KEY).orEmpty().mapNotNull { entry ->
        try {
            coreJson.decodeFromJsonElement(ShownEntry.serializer(), entry).takeIf { it.kind in kinds }
        } catch (_: IllegalArgumentException) {
            null
        }
    }.take(SHOWN_MAX)
}

internal suspend fun recordShown(store: KeyValueStore, entries: List<ShownEntry>) {
    if (entries.isNotEmpty()) store.writeJson(SHOWN_LOG_KEY, (entries.reversed() + readShownLog(store)).take(SHOWN_MAX))
}
