package dev.ikrar.sulo.core.remote

import dev.ikrar.sulo.core.json.asArray
import dev.ikrar.sulo.core.json.asInteger
import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.text.trimSpace
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

// Messages from the owner to everyone, told by the config's `broadcasts`: the file Sulo already reads, so no new
// request. Never a notification, and never a link: the button comes from a fixed list. The rules are those of
// packages/core/src/remote/broadcast.ts.

/** The most pressing first. */
public enum class BroadcastLevel(internal val key: String) { IMPORTANT("penting"), TROUBLE("gangguan"), INFO("info") }

public enum class BroadcastAction(internal val key: String) { NONE("none"), OPEN_SIKOLA("open-sikola"), OPEN_UPDATE("open-update") }

public enum class SuloApp(internal val key: String) { ANDROID("android"), IOS("ios"), EXTENSION("extension") }

public data class Broadcast(
    val id: String,
    val level: BroadcastLevel,
    val title: BothLanguages,
    /** The one short line under the title in the row. */
    val line: BothLanguages,
    val body: BothLanguages,
    val start: Long,
    /** Exclusive. Required in the file, so a forgotten message still goes away. */
    val end: Long,
    val apps: Set<SuloApp>,
    /** versionCode, both inclusive. */
    val versions: LongRange,
    val action: BroadcastAction,
) {
    /** An important one stays until it ends. */
    public val canClose: Boolean get() = level != BroadcastLevel.IMPORTANT
}

private const val MOST = 10
private const val LONGEST_SEC = 60 * 86_400L
private const val TITLE_MAX = 45
private const val BODY_MAX = 500
private const val VERSION_MAX = 2_100_000_000L
private val LINK = Regex("""https?:|www\.""", RegexOption.IGNORE_CASE)
internal val PUBLIC_ID = Regex("[a-z0-9][a-z0-9-]{0,39}")

/** Those meant for this app and version now, the most pressing first, then the newest. Closed ones too: they stay in Kabar until they end. */
public fun RemoteConfig.broadcastsFor(app: SuloApp, versionCode: Long, now: Long): List<Broadcast> = parseBroadcasts(broadcasts)
    .filter { app in it.apps && versionCode in it.versions && now >= it.start && now < it.end }
    .sortedWith(compareBy<Broadcast> { it.level }.thenByDescending { it.start })

/** Each is read by itself: one that is not entirely valid is left out. Of two with one id the first counts. */
internal fun parseBroadcasts(raw: JsonElement?): List<Broadcast> = raw.asArray().orEmpty().take(MOST).mapNotNull(::parseOne).distinctBy { it.id }

private fun parseOne(raw: JsonElement): Broadcast? {
    val fields = raw.asObject() ?: return null
    val start = fields.whole("start", null) ?: return null
    val end = fields.whole("end", null)?.takeIf { it > start && it - start <= LONGEST_SEC } ?: return null
    val least = fields.whole("minVersion", 0) ?: return null
    val most = fields.whole("maxVersion", VERSION_MAX)?.takeIf { it >= least } ?: return null
    return Broadcast(
        id = fields["id"].asText()?.takeIf(PUBLIC_ID::matches) ?: return null,
        level = fields["level"].asText().let { key -> BroadcastLevel.entries.firstOrNull { it.key == key } } ?: return null,
        title = bothLanguages(fields["title"], TITLE_MAX) ?: return null,
        line = bothLanguages(fields["line"], TITLE_MAX) ?: return null,
        body = bothLanguages(fields["body"], BODY_MAX) ?: return null,
        start = start,
        end = end,
        apps = if ("apps" in fields) appsIn(fields["apps"]) ?: return null else SuloApp.entries.toSet(),
        versions = least..most,
        action = if ("action" in fields) fields["action"].asText().let { key -> BroadcastAction.entries.firstOrNull { it.key == key } } ?: return null else BroadcastAction.NONE,
    )
}

private fun JsonObject.whole(name: String, default: Long?): Long? = if (name in this) this[name].asInteger()?.takeIf { it >= 0 } else default

private fun appsIn(raw: JsonElement?): Set<SuloApp>? {
    val named = raw.asArray()?.map { item -> SuloApp.entries.firstOrNull { it.key == item.asText() } } ?: return null
    return named.filterNotNull().toSet().takeIf { named.isNotEmpty() && null !in named }
}

/** Both languages, trimmed, neither empty nor longer than [max], and without a link. */
internal fun bothLanguages(raw: JsonElement?, max: Int): BothLanguages? {
    val fields = raw.asObject() ?: return null
    return BothLanguages(publicLine(fields["id"].asText() ?: return null, max) ?: return null, publicLine(fields["en"].asText() ?: return null, max) ?: return null)
}

/** Trimmed; null when it is empty, longer than [max] or holds a link. */
internal fun publicLine(text: String, max: Int): String? = text.trimSpace().takeIf { it.isNotEmpty() && it.length <= max && !LINK.containsMatchIn(it) }
