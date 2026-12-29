package dev.ikrar.sulo.core.request

import dev.ikrar.sulo.core.model.RequestSource
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.time.Clock
import kotlinx.serialization.Serializable

internal const val FALLBACK_KEY: String = "global:sesskeyFallback"

@Serializable
internal data class FallbackState(val lastPopupAttemptAt: Long)

public enum class FallbackKind(public val key: String) {
    RECOVERED("recovered"),
    TOO_SOON("too_soon"),
    LOGIN_REQUIRED("login_required"),
    NOT_FOUND("not_found"),
    FAILED("failed"),
}

/** [sesskey] is set only for RECOVERED, [reason] only for FAILED. */
public class FallbackResult internal constructor(
    public val kind: FallbackKind,
    public val sesskey: String? = null,
    public val reason: String? = null,
)

/** The session key in the settings every SIKOLA page carries. Only the first one counts. */
public fun sesskeyInHtml(html: String): String? {
    val marker = "\"sesskey\":\""
    var from = html.indexOf(marker)
    while (from >= 0) {
        val value = html.substring(from + marker.length).substringBefore('"', "")
        if (value.isNotEmpty()) return value.takeIf(::isValidSesskey)
        from = html.indexOf(marker, from + 1)
    }
    return null
}

/** Reads /my/ for a missing session key. Only when the user asked, and not again within six hours, even if it failed. */
public suspend fun trySesskeyFallback(client: MoodleClient, store: KeyValueStore, clock: Clock): FallbackResult {
    val now = clock.nowSeconds()
    val last = store.readJson<FallbackState>(FALLBACK_KEY)
    if (last != null && now - last.lastPopupAttemptAt in 0 until Limits.SESSKEY_FALLBACK_GAP_H * 3600L) return FallbackResult(FallbackKind.TOO_SOON)
    store.writeJson(FALLBACK_KEY, FallbackState(now))
    val page = client.fetchPage(MY_PAGE, RequestOptions(RequestSource.SESSKEY_FALLBACK))
    if (page.kind == OutcomeKind.LOGIN_REQUIRED) return FallbackResult(FallbackKind.LOGIN_REQUIRED)
    if (page.kind != OutcomeKind.OK) return FallbackResult(FallbackKind.FAILED, reason = page.refusal?.name ?: page.kind.key)
    val sesskey = sesskeyInHtml(page.html.orEmpty()) ?: return FallbackResult(FallbackKind.NOT_FOUND)
    return FallbackResult(FallbackKind.RECOVERED, sesskey = sesskey)
}
