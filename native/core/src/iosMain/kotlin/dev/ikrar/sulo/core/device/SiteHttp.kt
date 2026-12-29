@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package dev.ikrar.sulo.core.device

import dev.ikrar.sulo.core.platform.FileUpload
import dev.ikrar.sulo.core.platform.HttpClient
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.platform.userAgentHeader
import kotlin.concurrent.Volatile
import kotlin.random.Random
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCSignatureOverride
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import platform.Foundation.HTTPBody
import platform.Foundation.HTTPMethod
import platform.Foundation.HTTPShouldHandleCookies
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSFileHandle
import platform.Foundation.NSHTTPCookieAcceptPolicy
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSURLErrorTimedOut
import platform.Foundation.NSURLRequest
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
import platform.Foundation.NSURLResponse
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.NSURLSessionDataDelegateProtocol
import platform.Foundation.NSURLSessionDataTask
import platform.Foundation.NSURLSessionResponseAllow
import platform.Foundation.NSURLSessionResponseDisposition
import platform.Foundation.NSURLSessionTask
import platform.Foundation.NSURLSessionTaskMetrics
import platform.Foundation.NSURLSessionTaskTransactionMetrics
import platform.Foundation.closeFile
import platform.Foundation.fileHandleForReadingAtPath
import platform.Foundation.fileHandleForWritingAtPath
import platform.Foundation.setHTTPBody
import platform.Foundation.setHTTPMethod
import platform.Foundation.setHTTPShouldHandleCookies
import platform.Foundation.setValue
import platform.Foundation.writeData
import platform.darwin.NSObject

private const val PIECE = 256 * 1024

private class PickedFileGone : Exception()

/** The network of iPhone. It sends what the core made, adds the cookies and Sulo's name, and logs nothing. */
public class SiteHttp(
    private val cookies: SiteCookies,
    private val shelf: FolderShelf,
    private val version: String,
    private val device: String,
    /** Where a file the student picked lies, by its reference. */
    private val pathOf: (String) -> String?,
    private val practice: PracticeAddresses? = null,
    /** Asks iOS not to stop the app before the returned function is called. */
    private val stayAwake: () -> (() -> Unit) = { {} },
) : HttpClient {
    /** Runs to its end whatever happens to the screen: SIKOLA ends the session when a request is cut off. */
    override suspend fun send(request: HttpRequest): HttpReply = withContext(NonCancellable + Dispatchers.IO) {
        val rest = stayAwake()
        try {
            exchange(request)
        } catch (_: PickedFileGone) {
            HttpReply(HttpReplyKind.FILE_UNREADABLE)
        } finally {
            rest()
        }
    }

    private suspend fun exchange(request: HttpRequest): HttpReply {
        val address = practice?.outgoing(request.url) ?: request.url
        require(practice != null || address.startsWith("https://")) { "https only" }
        val url = requireNotNull(NSURL.URLWithString(address)) { "not an address" }
        val lent = if (request.sendsCookies) cookies.lend(hostOf(request)) else null
        val form = request.upload?.let(::MultipartForm)
        val outgoing = prepare(url, request, lent, form)
        val packed = form?.let { pack(it, checkNotNull(request.upload)) }
        val visit = Visit(request, shelf, mayFollow = { next -> mayFollow(request, url, next) })
        // Its own connections, cookies and memory, for this one request.
        val session = NSURLSession.sessionWithConfiguration(quiet(), visit, null)
        try {
            val task = if (packed == null) session.dataTaskWithRequest(outgoing) else session.uploadTaskWithRequest(outgoing, NSURL.fileURLWithPath(packed))
            task.resume()
            return replyOf(request, lent, visit.done.await())
        } finally {
            session.finishTasksAndInvalidate()
            packed?.let(::deleteFile)
        }
    }

    private fun quiet() = NSURLSessionConfiguration.ephemeralSessionConfiguration().apply {
        HTTPCookieStorage = null
        HTTPShouldSetCookies = false
        HTTPCookieAcceptPolicy = NSHTTPCookieAcceptPolicy.NSHTTPCookieAcceptPolicyNever
        URLCache = null
        URLCredentialStorage = null
        requestCachePolicy = NSURLRequestReloadIgnoringLocalCacheData
        waitsForConnectivity = false
    }

    private fun prepare(url: NSURL, request: HttpRequest, lent: LentCookies?, form: MultipartForm?): NSURLRequest {
        // Counts how long nothing at all happens, also while a file goes up.
        val outgoing = NSMutableURLRequest(url, NSURLRequestReloadIgnoringLocalCacheData, request.timeoutMs / 1_000.0)
        fun header(name: String, value: String) = outgoing.setValue(value, forHTTPHeaderField = name)
        outgoing.setHTTPMethod(request.method)
        outgoing.setHTTPShouldHandleCookies(false)
        header("User-Agent", userAgentHeader(request.agent, version, device))
        request.accept?.let { header("Accept", it) }
        request.bearer?.let { header("Authorization", "Bearer ${it.reveal()}") }
        lent?.header?.let { header("Cookie", it) }
        // Packed on the way, its size would not be the file's.
        if (request.save != null) header("Accept-Encoding", "identity")
        val body = request.body
        if (form != null) {
            header("Content-Type", form.contentType)
        } else if (body != null) {
            request.contentType?.let { header("Content-Type", it) }
            outgoing.setHTTPBody(body.encodeToByteArray().toData())
        }
        return outgoing
    }

    /** Never with the session or the token to another host, and never away from https. */
    private fun mayFollow(request: HttpRequest, from: NSURL, to: NSURL?): Boolean =
        request.followsRedirects && to != null && (to.scheme == "https" || practice != null) &&
            (to.host == from.host || !request.sendsCookies && request.bearer == null)

    /** iOS sends a file and knows its size; a stream it might ask for a second time. In pieces, so it is never in memory whole. */
    private fun pack(form: MultipartForm, upload: FileUpload): String {
        val source = pathOf(upload.file.reference)?.let(NSFileHandle::fileHandleForReadingAtPath) ?: throw PickedFileGone()
        val path = NSTemporaryDirectory().trimEnd('/') + "/kirim-" + Random.nextLong().toULong()
        try {
            writeFile(path, form.head)
            val out = NSFileHandle.fileHandleForWritingAtPath(path) ?: throw PickedFileGone()
            try {
                out.seekToEndReturningOffset(null, null)
                var left = upload.file.size
                while (left > 0) {
                    val piece = source.readDataUpToLength(minOf(left, PIECE.toLong()).toULong(), null)
                    if (piece == null || piece.length == 0uL || !out.writeData(piece, null)) throw PickedFileGone()
                    left -= piece.length.toLong()
                }
                if (!out.writeData(form.tail.toData(), null)) throw PickedFileGone()
            } finally {
                out.closeFile()
            }
            return path
        } catch (failure: Throwable) {
            deleteFile(path)
            throw failure
        } finally {
            source.closeFile()
        }
    }

    private fun replyOf(request: HttpRequest, lent: LentCookies?, end: VisitEnd): HttpReply {
        if (end.kind != HttpReplyKind.ANSWER) return HttpReply(end.kind)
        val kept = end.headers - "set-cookie"
        if (end.savedBytes != null) return HttpReply(HttpReplyKind.ANSWER, end.status, kept, savedBytes = end.savedBytes)
        if (lent != null && !endsSession(end.headers["location"], end.body)) {
            cookies.keep(hostOf(request), lent, end.headers["set-cookie"]?.let(::setCookieLines).orEmpty())
        }
        return HttpReply(HttpReplyKind.ANSWER, end.status, kept.mapValues { back(it.value) }, back(end.body))
    }

    private fun back(text: String): String = practice?.incoming(text) ?: text

    /** The campus host, also in a test build. */
    private fun hostOf(request: HttpRequest): String = checkNotNull(NSURL.URLWithString(request.url)?.host)
}

private class VisitEnd(
    val kind: HttpReplyKind,
    val status: Int = 0,
    val headers: Map<String, String> = emptyMap(),
    val body: String = "",
    val savedBytes: Long? = null,
)

/** One request on its way. iOS calls it on one queue, one call after the other. */
private class Visit(private val request: HttpRequest, private val shelf: FolderShelf, private val mayFollow: (NSURL?) -> Boolean) :
    NSObject(), NSURLSessionDataDelegateProtocol {
    val done = CompletableDeferred<VisitEnd>()
    private var response: NSHTTPURLResponse? = null
    private var headers: Map<String, String> = emptyMap()
    private val pieces = ArrayList<ByteArray>()
    private var received = 0L
    private var file: NSFileHandle? = null
    private var wasSent = false

    /** Why Sulo itself ended it. */
    @Volatile
    private var ended: HttpReplyKind? = null

    @ObjCSignatureOverride
    override fun URLSession(
        session: NSURLSession, task: NSURLSessionTask, willPerformHTTPRedirection: NSHTTPURLResponse, newRequest: NSURLRequest,
        completionHandler: (NSURLRequest?) -> Unit,
    ): Unit = completionHandler(newRequest.takeIf { mayFollow(it.URL) })

    @ObjCSignatureOverride
    override fun URLSession(
        session: NSURLSession, dataTask: NSURLSessionDataTask, didReceiveResponse: NSURLResponse,
        completionHandler: (NSURLSessionResponseDisposition) -> Unit,
    ) {
        val answer = didReceiveResponse as? NSHTTPURLResponse
        response = answer
        headers = answer?.allHeaderFields.orEmpty().entries.associate { (it.key as String).lowercase() to it.value.toString() }
        val save = request.save
        if (save != null && answer != null && answer.statusCode in 200L..299L && isFile(headers)) {
            file = try {
                val half = shelf.halfOf(save.folder, save.name)
                writeFile(half, byteArrayOf())
                NSFileHandle.fileHandleForWritingAtPath(half)
            } catch (_: PhoneTrouble) {
                null
            }
            if (file == null) end(dataTask, HttpReplyKind.FILE_NOT_KEPT)
        }
        completionHandler(NSURLSessionResponseAllow)
    }

    @ObjCSignatureOverride
    override fun URLSession(session: NSURLSession, dataTask: NSURLSessionDataTask, didReceiveData: NSData) {
        if (ended != null) return
        received += didReceiveData.length.toLong()
        val out = file
        if (out == null) {
            if (received > MAX_TEXT) end(dataTask, HttpReplyKind.NETWORK_ERROR) else pieces += didReceiveData.toBytes()
            return
        }
        when {
            request.save?.progress?.isStopped == true -> end(dataTask, HttpReplyKind.STOPPED)
            !out.writeData(didReceiveData, null) -> end(dataTask, HttpReplyKind.FILE_NOT_KEPT)
            else -> request.save?.progress?.report(received)
        }
    }

    @ObjCSignatureOverride
    override fun URLSession(session: NSURLSession, task: NSURLSessionTask, didFinishCollectingMetrics: NSURLSessionTaskMetrics) {
        wasSent = didFinishCollectingMetrics.transactionMetrics.any { (it as NSURLSessionTaskTransactionMetrics).requestStartDate != null }
    }

    @ObjCSignatureOverride
    override fun URLSession(session: NSURLSession, task: NSURLSessionTask, didCompleteWithError: NSError?) {
        val out = file
        out?.closeFile()
        val end = when {
            ended != null -> VisitEnd(checkNotNull(ended))
            didCompleteWithError != null -> VisitEnd(kindOf(didCompleteWithError))
            else -> answer(out != null)
        }
        val save = request.save
        if (out != null && save != null && end.savedBytes == null) runCatching { deleteFile(shelf.halfOf(save.folder, save.name)) }
        done.complete(end)
    }

    private fun answer(isSaved: Boolean): VisitEnd {
        val status = response?.statusCode?.toInt() ?: return VisitEnd(HttpReplyKind.NETWORK_ERROR)
        val save = request.save
        if (!isSaved || save == null) {
            val all = ByteArray(received.toInt())
            pieces.fold(0) { at, piece -> piece.copyInto(all, at); at + piece.size }
            return VisitEnd(HttpReplyKind.ANSWER, status, headers, all.decodeToString())
        }
        return try {
            shelf.keep(save.folder, save.name)
            VisitEnd(HttpReplyKind.ANSWER, status, headers, savedBytes = received)
        } catch (_: PhoneTrouble) {
            VisitEnd(HttpReplyKind.FILE_NOT_KEPT)
        }
    }

    /** What changes something may have arrived before the line broke. */
    private fun kindOf(error: NSError): HttpReplyKind = when {
        !wasSent -> HttpReplyKind.NETWORK_ERROR
        error.code == NSURLErrorTimedOut -> HttpReplyKind.TIMEOUT
        request.method == "POST" && request.sendsCookies -> HttpReplyKind.TIMEOUT
        else -> HttpReplyKind.NETWORK_ERROR
    }

    private fun end(task: NSURLSessionTask, why: HttpReplyKind) {
        ended = why
        task.cancel()
    }
}
