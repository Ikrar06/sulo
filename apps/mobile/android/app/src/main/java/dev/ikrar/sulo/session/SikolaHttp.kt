package dev.ikrar.sulo.session

import java.net.HttpURLConnection
import java.net.URL

/**
 * Native requests to SIKOLA with the stored session cookie and the Sulo
 * User-Agent. The cookie and the sesskey never leave this process. Nothing
 * is logged.
 */
class SikolaHttp(
    private val userAgent: String,
    /** Debug builds: a CookieHandler in place fails the request instead of being cleared (it would add a second Cookie header). */
    private val strict: Boolean = false,
    /** Where requests may go; SIKOLA only (tests point it at a local server). */
    private val origin: String = Sikola.ORIGIN,
    /** Told when a CookieHandler had to be cleared (release builds). */
    private val onHandlerCleared: () -> Unit = {},
) {
    data class Reply(val status: Int, val location: String?, val body: String, val retryAfter: String? = null)

    /**
     * Called as soon as the headers arrive, before the body is read, with
     * what Set-Cookie said about MoodleSession: a replaced cookie is saved
     * right then (owner's rule, 20 Nov 2026), so a process ended mid-body
     * cannot leave the vault on an old one.
     */
    fun interface CookieWatch {
        fun seen(cookie: SikolaText.SessionCookie)
    }

    /** Debug builds: told the NAMES of the response's headers and of the cookies it sets (never a value). */
    var namesSeen: ((headers: List<String>, setCookies: List<String>) -> Unit)? = null

    fun get(url: String, moodleSession: String, watch: CookieWatch? = null, fresh: Boolean = false): Reply = exchange(url, moodleSession, null, watch, fresh)

    fun postJson(url: String, moodleSession: String, body: String, watch: CookieWatch? = null, fresh: Boolean = false): Reply =
        exchange(url, moodleSession, Body(body.toByteArray(Charsets.UTF_8), "application/json"), watch, fresh)

    /** A form post ("Kumpulkan": the assignment's save, SikolaSubmit.saveAllowed). Redirects come back as they are. */
    fun postForm(url: String, moodleSession: String, body: String, watch: CookieWatch? = null): Reply =
        exchange(url, moodleSession, Body(body.toByteArray(Charsets.UTF_8), "application/x-www-form-urlencoded"), watch, false)

    /** The file picker's upload ("Kumpulkan", SikolaSubmit.uploadAllowed): the fields, then the file as repo_upload_file. */
    fun postMultipart(url: String, moodleSession: String, fields: List<Pair<String, String>>, fileName: String, fileType: String, bytes: ByteArray, watch: CookieWatch? = null): Reply {
        val boundary = "----SuloBoundary" + java.util.UUID.randomUUID().toString().replace("-", "")
        val out = java.io.ByteArrayOutputStream(bytes.size + 4096)
        fun line(s: String) = out.write("$s\r\n".toByteArray(Charsets.UTF_8))
        line("--$boundary")
        line("Content-Disposition: form-data; name=\"repo_upload_file\"; filename=\"$fileName\"")
        line("Content-Type: ${fileType.takeIf { MIME.matches(it) } ?: "application/octet-stream"}")
        line("")
        out.write(bytes)
        line("")
        for ((k, v) in fields) {
            line("--$boundary")
            line("Content-Disposition: form-data; name=\"$k\"")
            line("")
            line(v)
        }
        line("--$boundary--")
        return exchange(url, moodleSession, Body(out.toByteArray(), "multipart/form-data; boundary=$boundary"), watch, false)
    }

    private class Body(val bytes: ByteArray, val contentType: String)

    private companion object {
        /** A plain media type only (no header injection through the picked file's type). */
        val MIME = Regex("^[A-Za-z0-9.+-]{1,60}/[A-Za-z0-9.+-]{1,100}$")
    }

    /** `fresh`: a new connection, closed after (the second ask before a session ends; owner's rule, 20 Nov 2026). */
    private fun exchange(url: String, moodleSession: String, body: Body?, watch: CookieWatch?, fresh: Boolean): Reply {
        require(url.startsWith("$origin/")) { "SIKOLA only" }
        // Exactly one Cookie header, the vault's: no CookieHandler may add the WebView's (Capacitor's
        // CapacitorCookies installs one on every start; MainActivity clears it, and so does this, 20 Nov 2026).
        if (java.net.CookieHandler.getDefault() != null) {
            check(!strict) { "a CookieHandler is set: it would add a second Cookie header" }
            java.net.CookieHandler.setDefault(null)
            onHandlerCleared()
        }
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = false
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.useCaches = false
        conn.setRequestProperty("User-Agent", userAgent)
        conn.setRequestProperty("Cookie", "${Sikola.SESSION_COOKIE}=$moodleSession")
        if (fresh) conn.setRequestProperty("Connection", "close")
        return try {
            if (body != null) {
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", body.contentType)
                conn.setFixedLengthStreamingMode(body.bytes.size)
                conn.outputStream.use { it.write(body.bytes) }
            }
            val status = conn.responseCode
            val setCookies = conn.headerFields["Set-Cookie"] ?: conn.headerFields["set-cookie"]
            runCatching { watch?.seen(SikolaText.sessionCookie(setCookies, moodleSession)) }
            runCatching { namesSeen?.invoke(conn.headerFields.keys.filterNotNull(), setCookies.orEmpty().map { it.substringBefore('=').trim() }) }
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            Reply(status, conn.getHeaderField("Location"), stream?.bufferedReader()?.use { it.readText() } ?: "", conn.getHeaderField("Retry-After"))
        } finally {
            conn.disconnect()
        }
    }
}
