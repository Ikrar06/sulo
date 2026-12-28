package dev.ikrar.sulo.core.device

/** Where the cookies of the three sites rest: encrypted, for this device only. They never reach a log or the store. */
public interface CookieVault {
    /** By host. */
    public fun read(host: String): String?

    /** Null deletes them. */
    public fun write(host: String, cookies: String?)
}

/** What one request took along, and which session that was. */
internal class LentCookies(val header: String?, val session: Int)

/** One session for each host, by the cookies' names. One per app. */
public class SiteCookies(private val vault: CookieVault) {
    /** Counts the sessions of each host: a new one begins when the app deletes or replaces its cookies. */
    private var sessions: Map<String, Int> = emptyMap()

    @Synchronized
    internal fun lend(host: String): LentCookies =
        LentCookies(of(host).takeIf { it.isNotEmpty() }?.entries?.joinToString("; ") { "${it.key}=${it.value}" }, sessionOf(host))

    /**
     * What an answer set, as its Set-Cookie headers say it. Nothing when the session it was asked with is gone: an answer
     * that arrives after "Hapus semua data" or for the account before brings nothing back.
     */
    @Synchronized
    internal fun keep(host: String, lent: LentCookies, headers: List<String>) {
        if (lent.session != sessionOf(host)) return
        val before = of(host)
        val after = headers.fold(before) { all, header ->
            val pair = header.substringBefore(';')
            val name = pair.substringBefore('=').trim()
            val value = pair.substringAfter('=', "").trim()
            when {
                name.isEmpty() -> all
                value.isEmpty() || value == "deleted" || GONE.containsMatchIn(header) -> all - name
                else -> all + (name to value)
            }
        }
        if (after != before) write(host, after)
    }

    /** After signing in on the site's own page: the cookies the web view holds, as its "a=b; c=d". */
    @Synchronized
    public fun replace(host: String, cookies: String) {
        begin(host)
        write(host, parse(cookies))
    }

    /** For the site's own page in the app's web view. */
    @Synchronized
    public fun forWebView(host: String): Map<String, String> = of(host)

    /**
     * After the site's own page in the app's web view: a session SIKOLA replaced meanwhile is the one to go on with. Nothing
     * when the cookies here are no longer those that were [lent]: they were deleted, or are of someone else.
     */
    @Synchronized
    public fun takeBack(host: String, lent: Map<String, String>, now: String) {
        val after = parse(now).filterKeys { it in lent }
        if (lent.isEmpty() || of(host) != lent || after.keys != lent.keys || after == lent) return
        write(host, after)
    }

    @Synchronized
    public fun forget(host: String) {
        begin(host)
        vault.write(host, null)
    }

    private fun sessionOf(host: String) = sessions[host] ?: 0

    private fun begin(host: String) {
        sessions = sessions + (host to sessionOf(host) + 1)
    }

    private fun of(host: String) = parse(vault.read(host).orEmpty())

    private fun write(host: String, cookies: Map<String, String>) =
        vault.write(host, cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }.ifEmpty { null })

    private fun parse(text: String): Map<String, String> =
        text.split(';').map { it.trim() }.filter { it.indexOf('=') > 0 }.associate { it.substringBefore('=') to it.substringAfter('=') }

    private companion object {
        val GONE = Regex(";\\s*max-age=(0|-\\d+)\\s*(;|$)", RegexOption.IGNORE_CASE)
    }
}
