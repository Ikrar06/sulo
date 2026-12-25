package dev.ikrar.sulo.core.remote

import dev.ikrar.sulo.core.json.asBoolean
import dev.ikrar.sulo.core.json.asInteger
import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.text.trimSpace
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** A new version. Sulo never downloads or installs it: the button opens the maintainer's release in the browser. */
public data class Release(
    val versionCode: Int,
    val versionName: String,
    val url: String,
    /** Small letters. */
    val sha256: String,
    /** Below this one the update is required, for security fixes only; 0 when there is none. */
    val minVersionCode: Int,
    /** When it becomes required; null for at once. */
    val requiredFrom: Long?,
    val notes: BothLanguages?,
    /** iPhone only: the file's size in bytes. */
    val size: Long? = null,
    /** iPhone only: "Lihat data terakhir" may be offered while an update is required. */
    val isReadOnlyAllowed: Boolean = true,
)

private const val NOTES_MAX = 300
private const val MOST_CODES = 2_100_000_000L

// No part starts with a dot, so there is no "..".
private const val PART = "[A-Za-z0-9_-][A-Za-z0-9._-]*"
private const val RELEASES = "https://github[.]com/Ikrar06/$PART/releases/download/$PART/$PART"
private val ANDROID_FILE = Regex("$RELEASES[.]apk")
private val IPHONE_FILE = Regex("$RELEASES[.]ipa")
private val VERSION = Regex("([0-9]+)[.]([0-9]+)[.]([0-9]+)")
private val SHA256 = Regex("[0-9a-fA-F]{64}")

private fun codeOf(value: JsonElement?): Long? = value.asInteger()?.takeIf { it in 1 until MOST_CODES }

/** "2.0.1" as 20001; null for anything else. */
public fun versionCodeOf(version: String): Int? {
    val (major, minor, patch) = VERSION.matchEntire(version)?.destructured?.toList()?.map { it.toLongOrNull() ?: return null } ?: return null
    if (minor > 99 || patch > 99) return null
    return (major * 10_000 + minor * 100 + patch).takeIf { it <= Int.MAX_VALUE }?.toInt()
}

/** Null when it is absent or anything in it is wrong: a broken file announces nothing. */
internal fun parseRelease(mobile: JsonElement?): Release? = mobile.child("release")?.let { read(it, ANDROID_FILE) }

internal fun parseIosRelease(mobile: JsonElement?): Release? {
    val fields = mobile.child("ios").child("release") ?: return null
    val size = codeOf(fields["size"]) ?: return null
    if ("readOnlyAllowed" in fields && fields["readOnlyAllowed"].asBoolean() == null) return null
    return read(fields, IPHONE_FILE)?.copy(size = size, isReadOnlyAllowed = fields.switch("readOnlyAllowed", default = true))
}

private fun read(fields: JsonObject, file: Regex): Release? {
    val code = codeOf(fields["versionCode"]) ?: return null
    val name = fields["versionName"].asText()?.takeIf(VERSION::matches) ?: return null
    val url = fields["url"].asText()?.takeIf(file::matches) ?: return null
    val sha256 = fields["sha256"].asText()?.takeIf(SHA256::matches) ?: return null
    val least = if ("minVersionCode" in fields) fields["minVersionCode"].asInteger() ?: return null else 0
    if (least !in 0..code) return null
    val from = if ("requiredFrom" in fields) codeOf(fields["requiredFrom"]) ?: return null else null
    val notes = if ("notes" in fields) notesOf(fields.child("notes")) ?: return null else null
    return Release(code.toInt(), name, url, sha256.lowercase(), least.toInt(), from, notes)
}

private fun notesOf(fields: JsonObject?): BothLanguages? {
    val id = fields?.get("id").asText()?.trimSpace() ?: return null
    val en = fields?.get("en").asText()?.trimSpace() ?: return null
    return BothLanguages(id, en).takeIf { id.length in 1..NOTES_MAX && en.length in 1..NOTES_MAX }
}

public fun androidRelease(config: RemoteConfig): Release? = parseRelease(config.mobile)
public fun iosRelease(config: RemoteConfig): Release? = parseIosRelease(config.mobile)

public enum class ReleaseNoticeKind {
    NONE,

    /** A card. */
    AVAILABLE,

    /** A screen of its own, and nothing leaves for SIKOLA. */
    REQUIRED,
}

/** With [requiredFrom] the card cannot be closed: it says when the update becomes required. */
public data class ReleaseNotice(val kind: ReleaseNoticeKind, val requiredFrom: Long? = null)

@Serializable
public data class ReleaseDismissal(val versionCode: Int, val at: Long)

private const val DISMISSED_KEY = "mobile:releaseDismissed"
private const val SHOW_AGAIN_SEC = 3 * 86_400L

public fun releaseNotice(release: Release?, installed: Int, dismissed: ReleaseDismissal?, now: Long): ReleaseNotice {
    if (release == null || release.versionCode <= installed) return ReleaseNotice(ReleaseNoticeKind.NONE)
    if (installed < release.minVersionCode) {
        val from = release.requiredFrom?.takeIf { now < it }
        return if (from == null) ReleaseNotice(ReleaseNoticeKind.REQUIRED) else ReleaseNotice(ReleaseNoticeKind.AVAILABLE, from)
    }
    val isClosed = dismissed != null && dismissed.versionCode == release.versionCode && now - dismissed.at < SHOW_AGAIN_SEC
    return ReleaseNotice(if (isClosed) ReleaseNoticeKind.NONE else ReleaseNoticeKind.AVAILABLE)
}

public suspend fun readDismissal(store: KeyValueStore): ReleaseDismissal? = store.readJson<ReleaseDismissal>(DISMISSED_KEY)

public suspend fun dismissRelease(store: KeyValueStore, release: Release, now: Long): Unit =
    store.writeJson(DISMISSED_KEY, ReleaseDismissal(release.versionCode, now))
