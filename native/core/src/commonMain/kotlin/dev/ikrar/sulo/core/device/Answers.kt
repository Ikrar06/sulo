package dev.ikrar.sulo.core.device

/** Another place for the campus addresses. Only a test build has one, for the practice servers on the home network. */
public interface PracticeAddresses {
    public fun outgoing(url: String): String

    /** What an answer says, with the campus addresses again. */
    public fun incoming(text: String): String
}

/** An answer this large is no answer of these sites; files go to the shelf and are not counted. */
internal const val MAX_TEXT: Int = 16 * 1024 * 1024

/** [headers] by their names in small letters. */
internal fun isFile(headers: Map<String, String>): Boolean =
    "content-disposition" in headers || headers["content-type"]?.startsWith("application/json") != true

/**
 * A site that no longer knows the session sets a cookie for a guest. Keeping that one would throw the student's own
 * away for good, while SIKOLA is still asked a second time whether the session is really over.
 */
internal fun endsSession(location: String?, body: String): Boolean =
    location != null && LOGIN_PAGE.containsMatchIn(location) || body.length < SHORT && NOT_SIGNED_IN.any { it in body }

private const val SHORT = 4_096
private val LOGIN_PAGE = Regex("/login(/|$|\\?)")
private val NOT_SIGNED_IN = listOf("\"servicerequireslogin\"", "\"requireloginerror\"", "\"invalidsesskey\"")

/** iOS joins several Set-Cookie headers with commas, which also stand in their dates. A new one begins where a name and "=" follow. */
internal fun setCookieLines(joined: String): List<String> = joined.split(NEXT_COOKIE)

private val NEXT_COOKIE = Regex(",\\s*(?=[!#$%&'*+.^_`|~0-9A-Za-z-]+=)")
