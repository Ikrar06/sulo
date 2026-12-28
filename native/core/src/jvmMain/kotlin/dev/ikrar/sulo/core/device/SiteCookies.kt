package dev.ikrar.sulo.core.device

/** Where the cookies of the three sites rest: encrypted, for this device only. They never reach a log or the store. */
public interface CookieVault {
    /** By host. */
    public fun read(host: String): String?

    /** Null deletes them. */
    public fun write(host: String, cookies: String?)
}

/** One session for each host, by the cookies' names. One per app. */
public class SiteCookies(private val vault: CookieVault) {
    @Synchronized
    internal fun header(host: String): String? = of(host).takeIf { it.isNotEmpty() }?.entries?.joinToString("; ") { "${it.key}=${it.value}" }

    /** What an answer set, as its Set-Cookie headers say it. */
    @Synchronized
    internal fun keep(host: String, headers: List<String>) {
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
    public fun replace(host: String, cookies: String): Unit = write(host, parse(cookies))

    /** For the site's own page in the app's web view. */
    @Synchronized
    public fun forWebView(host: String): Map<String, String> = of(host)

    @Synchronized
    public fun forget(host: String): Unit = vault.write(host, null)

    private fun of(host: String) = parse(vault.read(host).orEmpty())

    private fun write(host: String, cookies: Map<String, String>) =
        vault.write(host, cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }.ifEmpty { null })

    private fun parse(text: String): Map<String, String> =
        text.split(';').map { it.trim() }.filter { it.indexOf('=') > 0 }.associate { it.substringBefore('=') to it.substringAfter('=') }

    private companion object {
        val GONE = Regex(";\\s*max-age=(0|-\\d+)\\s*(;|$)", RegexOption.IGNORE_CASE)
    }
}
