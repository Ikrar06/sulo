package dev.ikrar.sulo.core.sipakamase

import dev.ikrar.sulo.core.model.Change
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.radar.logNews

private const val GONE_KEY = "${SIPAKAMASE_DATA_PREFIX}gone"

/** What a page shows for the first time. The first read of a page is no news. No score is ever known here. */
internal fun activityNews(before: SipakamaseData, after: SipakamaseData, gone: Map<String, Activity>): List<Change> {
    val old = gone + byName(before)
    val running = after.parts.running.orEmpty().associateBy { nameKey(it.name) }
    val added = if (before.parts.running == null) emptyList() else running.filterKeys { it !in old }.map { (key, it) -> Change(ChangeKind.ACTIVITY_NEW, name = it.name, key = key) }
    val filled = byName(after).flatMap { (key, activity) ->
        val from = old[key] ?: return@flatMap emptyList()
        listOfNotNull(
            Change(ChangeKind.ACTIVITY_COMPANION, name = activity.name, key = key).takeIf { from.hasCompanion == false && activity.hasCompanion == true },
            Change(ChangeKind.ACTIVITY_SCORED, name = activity.name, key = key).takeIf { !from.hasScore && activity.hasScore },
        )
    }
    val waiting = before.parts.claim?.passed.orEmpty().filter { it.inNeosia == false }.map { nameKey(it.name) }.toSet()
    val arrived = after.parts.claim?.passed.orEmpty().filter { it.inNeosia == true && nameKey(it.name) in waiting }
    return added + filled + arrived.map { Change(ChangeKind.COURSE_IN_NEOSIA, name = it.name, key = nameKey(it.name)) }
}

/** Compares one read with what was known and tells the difference. Call it inside the store's turn. */
internal suspend fun tellNews(store: KeyValueStore, before: SipakamaseData, after: SipakamaseData, now: Long) {
    val gone = store.readJson<Map<String, Activity>>(GONE_KEY).orEmpty()
    val status = statusNews(before, after, now, gone)
    if (status.isNotEmpty()) writeNews(store, readNews(store) + status)
    logNews(store, status.map { Change(ChangeKind.ACTIVITY_STATUS, name = it.name, toName = it.to, key = "${it.at}:${it.name}") } + activityNews(before, after, gone), now)

    val listed = byName(after)
    val left = (gone + byName(before)).filterKeys { it !in listed }
    // Once the history was read too, what is still nowhere was deleted there.
    val isHistoryNewer = (after.readAt[Fragment.HISTORY] ?: 0) >= (after.changedAt[Fragment.RUNNING] ?: 0) && after.parts.history !== before.parts.history
    val next = if (isHistoryNewer) emptyMap() else left
    if (next != gone) store.writeJson(GONE_KEY, next)
}
