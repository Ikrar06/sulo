package dev.ikrar.sulo.core.token

import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.model.SessionState
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.request.readSession
import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.secret.md5Hex
import kotlin.io.encoding.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

public const val SIKOLA_TOKEN_KEY: String = "global:sikolaToken"

/** What may be known about the token outside the vault: times only. */
@Serializable
public data class TokenNote(
    /** When Sulo first had this token. SIKOLA does not tell how long one lasts, so its age is learned. */
    val since: Long? = null,
    val endedAt: Long? = null,
    /** The last try for a new one that failed. */
    val failedAt: Long? = null,
    /** The last request for a sign-in key (WebSession.kt). */
    val webKeyAt: Long? = null,
    /** SIKOLA's app service was found off; null again with the next answer. */
    val serviceOffAt: Long? = null,
) {
    /** The token can be used, as far as Sulo knows. */
    val reads: Boolean get() = since != null && endedAt == null && serviceOffAt == null
}

public suspend fun readTokenNote(store: KeyValueStore): TokenNote = store.readJson<TokenNote>(SIKOLA_TOKEN_KEY) ?: TokenNote()

/** Nothing reads SIKOLA any more: the web session is over and there is no token either. Only then "Masuk lagi" is right. */
public suspend fun needsSignIn(store: KeyValueStore): Boolean =
    readSession(store).state == SessionState.EXPIRED && !readTokenNote(store).reads

internal suspend fun noteToken(store: KeyValueStore, change: (TokenNote) -> TokenNote): Unit =
    store.writeJson(SIKOLA_TOKEN_KEY, change(readTokenNote(store)))

/** The token and the account it belongs to, stored as one entry so they can never be mixed up. */
internal class TokenKeys(
    val user: Long,
    val token: Secret,
    /** Only makes web sessions. Null when SIKOLA did not give it along. */
    val privateToken: Secret?,
) {
    fun packed(): Secret = Secret("$user:${token.reveal()}:${privateToken?.reveal().orEmpty()}")

    companion object {
        fun unpack(entry: Secret?): TokenKeys? {
            val parts = entry?.reveal()?.split(':')?.takeIf { it.size == 3 } ?: return null
            val user = parts[0].toLongOrNull()?.takeIf { it > 0 } ?: return null
            if (!isTokenText(parts[1])) return null
            return TokenKeys(user, Secret(parts[1]), parts[2].takeIf(::isTokenText)?.let(::Secret))
        }
    }
}

/** Moodle's tokens and keys are plain letters and digits. */
internal fun isTokenText(text: String): Boolean =
    text.length in 16..255 && text.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' }

/** The pair as SIKOLA gave it, before it is known whose it is. */
internal class GivenToken(val token: Secret, val privateToken: Secret?)

/** The pair as SIKOLA's sign-in address gives it. */
internal fun tokenInAnswer(fields: JsonObject): GivenToken? {
    val token = fields["token"].asText()?.takeIf(::isTokenText) ?: return null
    return GivenToken(Secret(token), fields["privatetoken"].asText()?.takeIf(::isTokenText)?.let(::Secret))
}

/** SIKOLA answers with the scheme "moodlemobile" even when asked for "sulo". */
private val tokenAddress = Regex("(?:sulo|moodlemobile)://token=([A-Za-z0-9+/]+={0,2})")

/**
 * The token in the address SIKOLA sends the browser to, or, for an iPhone, in the link on the page it shows instead.
 * Its first part is md5(site + passport): only an answer to this very question is taken.
 */
internal fun readGivenToken(text: String, isPage: Boolean, site: String, passport: String): GivenToken? {
    val match = (if (isPage) tokenAddress.find(text) else tokenAddress.matchEntire(text.trim())) ?: return null
    val plain = try {
        Base64.decode(match.groupValues[1]).decodeToString()
    } catch (_: IllegalArgumentException) {
        return null
    }
    val parts = plain.split(":::")
    if (parts.size !in 2..3 || parts[0] != md5Hex(site + passport) || !isTokenText(parts[1])) return null
    return GivenToken(Secret(parts[1]), parts.getOrNull(2)?.takeIf(::isTokenText)?.let(::Secret))
}
