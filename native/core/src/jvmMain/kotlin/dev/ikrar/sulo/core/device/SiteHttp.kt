package dev.ikrar.sulo.core.device

import dev.ikrar.sulo.core.platform.FileSave
import dev.ikrar.sulo.core.platform.HttpClient
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.platform.userAgentHeader
import java.io.IOException
import java.io.InputStream
import java.net.CookieHandler
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** Another place for the campus addresses. Only a test build has one, for the practice servers on the home network. */
public interface PracticeAddresses {
    public fun outgoing(url: String): String

    /** What an answer says, with the campus addresses again. */
    public fun incoming(text: String): String
}

private const val CONNECT_TIMEOUT_MS = 15_000
private const val PIECE = 16 * 1024

/** An answer this large is no answer of these sites; files go to the shelf and are not counted. */
private const val MAX_TEXT = 16 * 1024 * 1024

private class PickedFileGone : IOException()
private class NotKept : IOException()
private class Stopped : IOException()

/** The network of Android. It sends what the core made, adds the cookies and Sulo's name, and logs nothing. */
public class SiteHttp(
    private val cookies: SiteCookies,
    private val shelf: FolderShelf,
    private val version: String,
    private val device: String,
    /** Opens a file the student picked, by its reference. */
    private val open: (String) -> InputStream?,
    private val practice: PracticeAddresses? = null,
) : HttpClient {
    /** Runs to its end whatever happens to the screen: SIKOLA ends the session when a request is cut off. */
    override suspend fun send(request: HttpRequest): HttpReply = withContext(NonCancellable + Dispatchers.IO) { exchange(request) }

    private fun exchange(request: HttpRequest): HttpReply {
        val address = practice?.outgoing(request.url) ?: request.url
        require(practice != null || address.startsWith("https://")) { "https only" }
        // Another part of the app may have set one, and then the web view's cookies would go along.
        if (CookieHandler.getDefault() != null) CookieHandler.setDefault(null)
        val connection = URL(address).openConnection() as HttpURLConnection
        var isConnected = false
        return try {
            val lent = prepare(connection, request)
            connection.connect()
            isConnected = true
            write(connection, request)
            read(connection, request, lent)
        } catch (_: PickedFileGone) {
            HttpReply(HttpReplyKind.FILE_UNREADABLE)
        } catch (_: NotKept) {
            HttpReply(HttpReplyKind.FILE_NOT_KEPT)
        } catch (_: Stopped) {
            HttpReply(HttpReplyKind.STOPPED)
        } catch (_: SocketTimeoutException) {
            HttpReply(if (isConnected) HttpReplyKind.TIMEOUT else HttpReplyKind.NETWORK_ERROR)
        } catch (_: IOException) {
            // What changes something may have arrived before the line broke.
            HttpReply(if (isConnected && request.method == "POST" && request.sendsCookies) HttpReplyKind.TIMEOUT else HttpReplyKind.NETWORK_ERROR)
        } finally {
            if (request.freshConnection) connection.disconnect()
        }
    }

    /** Gives the cookies that go along; null without any session. */
    private fun prepare(connection: HttpURLConnection, request: HttpRequest): LentCookies? {
        connection.requestMethod = request.method
        connection.instanceFollowRedirects = request.followsRedirects
        connection.connectTimeout = minOf(CONNECT_TIMEOUT_MS, request.timeoutMs)
        connection.readTimeout = request.timeoutMs
        connection.useCaches = false
        connection.setRequestProperty("User-Agent", userAgentHeader(request.agent, version, device))
        request.accept?.let { connection.setRequestProperty("Accept", it) }
        request.bearer?.let { connection.setRequestProperty("Authorization", "Bearer ${it.reveal()}") }
        val lent = if (request.sendsCookies) cookies.lend(hostOf(request)) else null
        lent?.header?.let { connection.setRequestProperty("Cookie", it) }
        if (request.freshConnection) connection.setRequestProperty("Connection", "close")
        // Packed on the way, its size would not be the file's.
        if (request.save != null) connection.setRequestProperty("Accept-Encoding", "identity")
        val upload = request.upload
        val body = request.body
        if (upload != null) {
            val form = MultipartForm(upload)
            connection.setRequestProperty("Content-Type", form.contentType)
            connection.doOutput = true
            // Of a known length, a request is never sent a second time by the system itself.
            connection.setFixedLengthStreamingMode(form.length)
        } else if (body != null) {
            request.contentType?.let { connection.setRequestProperty("Content-Type", it) }
            connection.doOutput = true
            connection.setFixedLengthStreamingMode(body.toByteArray().size)
        }
        return lent
    }

    private fun write(connection: HttpURLConnection, request: HttpRequest) {
        val upload = request.upload
        if (upload == null) {
            request.body?.let { body -> connection.outputStream.use { it.write(body.toByteArray()) } }
            return
        }
        val form = MultipartForm(upload, boundary = connection.getRequestProperty("Content-Type").substringAfter("boundary="))
        val file = runCatching { open(upload.file.reference) }.getOrNull() ?: throw PickedFileGone()
        file.use { source ->
            connection.outputStream.use { out ->
                out.write(form.head)
                var left = upload.file.size
                val piece = ByteArray(PIECE)
                while (left > 0) {
                    val count = try {
                        source.read(piece, 0, minOf(left, PIECE.toLong()).toInt())
                    } catch (_: IOException) {
                        throw PickedFileGone()
                    }
                    if (count < 0) throw PickedFileGone()
                    out.write(piece, 0, count)
                    left -= count
                }
                out.write(form.tail)
            }
        }
    }

    private fun read(connection: HttpURLConnection, request: HttpRequest, lent: LentCookies?): HttpReply {
        val status = connection.responseCode
        if (status < 0) throw IOException("no answer")
        val lines = headerLines(connection)
        val headers = lines.toMap()
        val setCookies = lines.filter { it.first == "set-cookie" }.map { it.second }
        val kept = headers - "set-cookie"
        val save = request.save
        if (save != null && status in 200..299 && isFile(headers)) {
            return HttpReply(HttpReplyKind.ANSWER, status, kept, savedBytes = shelf.keepFrom(connection.inputStream, save, connection.contentLengthLong))
        }
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        val body = stream?.use { text(it, connection.contentLengthLong) }.orEmpty()
        if (lent != null && !endsSession(headers["location"], body)) cookies.keep(hostOf(request), lent, setCookies)
        return HttpReply(HttpReplyKind.ANSWER, status, kept.mapValues { back(it.value) }, back(body))
    }

    /**
     * In the order they came. A sign-in sets the same cookie twice, for the guest and then for the student, and the map
     * Java offers turns the order round on some systems.
     */
    private fun headerLines(connection: HttpURLConnection): List<Pair<String, String>> =
        generateSequence(1) { it + 1 }.map { connection.getHeaderFieldKey(it) to connection.getHeaderField(it) }
            .takeWhile { (name, value) -> name != null && value != null }.map { (name, value) -> name.lowercase() to value }.toList()

    /** Java itself takes a line that broke for the end of the answer. [expected] is below zero when the site did not say. */
    private fun requireWhole(count: Long, expected: Long) {
        if (expected >= 0 && count != expected) throw IOException("cut short")
    }

    private fun text(stream: InputStream, expected: Long): String {
        val all = java.io.ByteArrayOutputStream()
        val piece = ByteArray(PIECE)
        while (true) {
            val count = stream.read(piece)
            if (count < 0) {
                requireWhole(all.size().toLong(), expected)
                return all.toString("UTF-8")
            }
            all.write(piece, 0, count)
            if (all.size() > MAX_TEXT) throw IOException("too large")
        }
    }

    private fun FolderShelf.keepFrom(stream: InputStream, save: FileSave, expected: Long): Long {
        var failure: IOException? = null
        return try {
            keep(save.folder, save.name) { out ->
                stream.use { source ->
                    val piece = ByteArray(PIECE)
                    var all = 0L
                    while (true) {
                        if (save.progress.isStopped) throw Stopped()
                        val count = try {
                            source.read(piece).also { if (it < 0) requireWhole(all, expected) }
                        } catch (error: IOException) {
                            throw error.also { failure = it }
                        }
                        if (count < 0) break
                        out.write(piece, 0, count)
                        all += count
                        save.progress.report(all)
                    }
                    all
                }
            }
        } catch (stopped: Stopped) {
            throw stopped
        } catch (error: IOException) {
            // The line broke, or else the file could not be written.
            throw if (error === failure) error else NotKept()
        }
    }

    private fun isFile(headers: Map<String, String>): Boolean =
        "content-disposition" in headers || headers["content-type"]?.startsWith("application/json") != true

    private fun back(text: String): String = practice?.incoming(text) ?: text

    /** The campus host, also in a test build. */
    private fun hostOf(request: HttpRequest): String = URI(request.url).host
}

/**
 * A site that no longer knows the session sets a cookie for a guest. Keeping that one would throw the student's own
 * away for good, while SIKOLA is still asked a second time whether the session is really over.
 */
internal fun endsSession(location: String?, body: String): Boolean =
    location != null && LOGIN_PAGE.containsMatchIn(location) || body.length < SHORT && NOT_SIGNED_IN.any { it in body }

private const val SHORT = 4_096
private val LOGIN_PAGE = Regex("/login(/|$|\\?)")
private val NOT_SIGNED_IN = listOf("\"servicerequireslogin\"", "\"requireloginerror\"", "\"invalidsesskey\"")
