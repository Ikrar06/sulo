@file:OptIn(ExperimentalForeignApi::class, ObsoleteWorkersApi::class)

package dev.ikrar.sulo.core.device

import dev.ikrar.sulo.core.platform.CachePolicy
import dev.ikrar.sulo.core.platform.DownloadProgress
import dev.ikrar.sulo.core.platform.FileFolder
import dev.ikrar.sulo.core.platform.FileSave
import dev.ikrar.sulo.core.platform.FileUpload
import dev.ikrar.sulo.core.platform.FormField
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.platform.PickedFile
import dev.ikrar.sulo.core.platform.UserAgent
import dev.ikrar.sulo.core.secret.Secret
import kotlin.concurrent.Volatile
import kotlin.native.concurrent.ObsoleteWorkersApi
import kotlin.native.concurrent.Worker
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import platform.Foundation.NSTemporaryDirectory
import platform.posix.AF_INET
import platform.posix.SOCK_STREAM
import platform.posix.SOL_SOCKET
import platform.posix.SO_NOSIGPIPE
import platform.posix.accept
import platform.posix.bind
import platform.posix.close
import platform.posix.getsockname
import platform.posix.listen
import platform.posix.recv
import platform.posix.send
import platform.posix.setsockopt
import platform.posix.sockaddr_in
import platform.posix.socket
import platform.posix.socklen_tVar
import platform.posix.usleep

private const val SIKOLA = "https://sikola-v2.unhas.ac.id"
private const val HOST = "sikola-v2.unhas.ac.id"

private class Asked(val method: String, val path: String, val headers: Map<String, String>, val body: String)

/** Answers with exactly the text it is told to, on this computer only. Null closes the line without a word. */
private class TinyServer(val answer: (Asked) -> String?) {
    private val door = socket(AF_INET, SOCK_STREAM, 0)
    private val worker = Worker.start()
    val port: Int

    init {
        port = memScoped {
            val address = alloc<sockaddr_in>()
            address.sin_family = AF_INET.convert()
            address.sin_port = 0u
            address.sin_addr.s_addr = 0x0100007Fu
            check(bind(door, address.ptr.reinterpret(), sizeOf<sockaddr_in>().convert()) == 0)
            val size = alloc<socklen_tVar>().apply { value = sizeOf<sockaddr_in>().convert() }
            getsockname(door, address.ptr.reinterpret(), size.ptr)
            address.sin_port.toInt().let { (it and 0xFF shl 8) or (it shr 8) }
        }
        listen(door, 8)
        worker.executeAfter(0L) {
            while (true) {
                val line = accept(door, null, null)
                if (line < 0) break
                serve(line)
                close(line)
            }
        }
    }

    fun stop() { close(door) }

    private fun serve(line: Int) {
        memScoped {
            val on = alloc<kotlinx.cinterop.IntVar>().apply { value = 1 }
            setsockopt(line, SOL_SOCKET, SO_NOSIGPIPE, on.ptr, sizeOf<kotlinx.cinterop.IntVar>().convert())
        }
        var text = ""
        val piece = ByteArray(16_384)
        // One sign for each byte, so that lengths are lengths.
        fun more(): Boolean {
            val count = piece.usePinned { recv(line, it.addressOf(0), piece.size.convert(), 0) }.toInt()
            if (count > 0) text += piece.copyOf(count).joinToString("") { (it.toInt() and 0xFF).toChar().toString() }
            return count > 0
        }
        while ("\r\n\r\n" !in text) if (!more()) return
        val lines = text.substringBefore("\r\n\r\n").split("\r\n")
        val headers = lines.drop(1).associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }
        val length = headers["content-length"]?.toInt() ?: 0
        while (text.substringAfter("\r\n\r\n").length < length) if (!more()) return
        val (method, path) = lines[0].split(' ')
        val reply = answer(Asked(method, path, headers, text.substringAfter("\r\n\r\n")))?.encodeToByteArray() ?: return
        var at = 0
        while (at < reply.size) {
            val count = reply.usePinned { send(line, it.addressOf(at), (reply.size - at).convert(), 0) }.toInt()
            if (count <= 0) return
            at += count
        }
    }
}

private class MemoryCookies : CookieVault {
    @Volatile
    private var all: Map<String, String> = emptyMap()
    override fun read(host: String): String? = all[host]
    override fun write(host: String, cookies: String?) { all = if (cookies == null) all - host else all + (host to cookies) }
}

private fun say(text: String, status: Int = 200, vararg headers: String): String =
    (listOf("HTTP/1.1 $status x", "Content-Length: ${text.encodeToByteArray().size}", "Connection: close") + headers).joinToString("\r\n") + "\r\n\r\n" + text

class SiteHttpTest {
    private val root = NSTemporaryDirectory().trimEnd('/') + "/sulo-" + Random.nextLong().toULong()

    @Volatile
    private var asked: List<Asked> = emptyList()

    @Volatile
    private var answer: (Asked) -> String? = { say("ok") }
    private val server = TinyServer { asked = asked + it; answer(it) }
    private val base = "http://127.0.0.1:${server.port}"
    private val vault = MemoryCookies()
    private val cookies = SiteCookies(vault)
    private val shelf = FolderShelf(root)
    private val picked = "$root/berkas"
    private val addresses = object : PracticeAddresses {
        override fun outgoing(url: String) = url.replace(SIKOLA, base)
        override fun incoming(text: String) = text.replace(base, SIKOLA)
    }
    private var awake = 0
    private val http = SiteHttp(cookies, shelf, "2.0.0", "iPhone", { picked }, addresses, { awake += 1; { awake -= 1 } })

    init {
        openFolder(root)
        writeFile(picked, "isi".encodeToByteArray())
    }

    @AfterTest
    fun stop() {
        server.stop()
        assertEquals(0, awake)
        assertTrue(namesIn(NSTemporaryDirectory()).none { it.startsWith("kirim-") }, "no packed file stays")
        deleteFile(root)
    }

    private fun request(
        path: String = "/my/", body: String? = null, sendsCookies: Boolean = true, follows: Boolean = false, timeoutMs: Int = 5_000,
        upload: FileUpload? = null, agent: UserAgent = UserAgent.SULO, bearer: Secret? = null, save: FileSave? = null,
    ) = HttpRequest(
        SIKOLA + path, if (body == null && upload == null) "GET" else "POST", body?.let { "application/json" }, body, sendsCookies, follows, CachePolicy.NO_STORE,
        timeoutMs, false, upload, agent, null, bearer, save,
    )

    private fun ask(request: HttpRequest): HttpReply = runBlocking { http.send(request) }

    @Test
    fun whatTheCoreMadeIsWhatIsSent() {
        cookies.replace(HOST, "Sesi=JEBAKANsatu; lain=2")
        ask(request("/lib/ajax/service.php?x=1", """{"a":"é"}""", bearer = Secret("JEBAKANtiket")))
        val sent = asked.single()
        assertEquals(listOf("POST", "/lib/ajax/service.php?x=1"), listOf(sent.method, sent.path))
        assertEquals("""{"a":"é"}""", ByteArray(sent.body.length) { sent.body[it].code.toByte() }.decodeToString())
        assertEquals(listOf<String?>("Sulo/2.0.0 (iPhone)", "Sesi=JEBAKANsatu; lain=2", "Bearer JEBAKANtiket", "application/json"), listOf("user-agent", "cookie", "authorization", "content-type").map { sent.headers[it] })
        ask(request(sendsCookies = false, agent = UserAgent.MOODLE_COMPATIBLE))
        assertEquals(listOf(null, "Sulo/2.0.0 (kompatibel MoodleMobile)"), listOf("cookie", "user-agent").map { asked.last().headers[it] })
    }

    @Test
    fun aRedirectIsTheAnswer() {
        answer = { say("", 303, "Location: $base/login/index.php") }
        val reply = ask(request())
        assertTrue(reply.isRedirect)
        assertEquals("$SIKOLA/login/index.php", reply.header("location"))
        assertEquals(1, asked.size)
    }

    /** Followed only when the core says so, and never with the session to another host. */
    @Test
    fun aSessionNeverFollowsToAnotherHost() {
        cookies.replace(HOST, "Sesi=JEBAKANsatu")
        val other = TinyServer { asked = asked + it; say("lain") }
        val elsewhere = "http://localhost:${other.port}/x"
        answer = { say("", 302, "Location: $elsewhere") }
        assertEquals(302, ask(request(follows = true)).status)
        assertEquals(1, asked.size)
        assertEquals("lain", ask(request(follows = true, sendsCookies = false)).body)
        assertEquals("/x", asked.last().path)
        other.stop()
    }

    @Test
    fun aGuestsCookieNeverReplacesTheStudents() {
        cookies.replace(HOST, "Sesi=JEBAKANsatu")
        val guest = "Set-Cookie: Sesi=JEBAKANtamu; path=/; secure"
        answer = { say("""[{"error":true,"exception":{"errorcode":"servicerequireslogin"}}]""", 200, guest) }
        ask(request())
        answer = { say("", 303, guest, "Location: /login/index.php") }
        val reply = ask(request())
        assertEquals("Sesi=JEBAKANsatu", vault.read(HOST))
        assertNull(reply.header("set-cookie"), "it does not even reach the core")
        answer = { say("halaman", 200, "Set-Cookie: Sesi=JEBAKANdua; expires=Wed, 21-Jan-2032 07:28:00 GMT; path=/", "Set-Cookie: lain=1", "Set-Cookie: lama=deleted; Max-Age=0") }
        ask(request(sendsCookies = false))
        assertEquals("Sesi=JEBAKANsatu", vault.read(HOST))
        ask(request())
        assertEquals("Sesi=JEBAKANdua; lain=1", vault.read(HOST))
    }

    /** Moodle first gives the guest one, then the student. */
    @Test
    fun theLastOfTwoCookiesCounts() {
        answer = { say("", 303, "Set-Cookie: Sesi=JEBAKANtamu; path=/", "Set-Cookie: Sesi=JEBAKANmasuk; path=/", "Location: /my/") }
        ask(request())
        assertEquals("Sesi=JEBAKANmasuk", vault.read(HOST))
    }

    @Test
    fun aPickedFileGoesBetweenItsFields() {
        val file = PickedFile("tugas \"1\"\r\n.pdf", "application/pdf", 3, "berkas")
        ask(request("/repository/repository_ajax.php", upload = FileUpload("repo_upload_file", file, listOf(FormField("sesskey", "AbC123xyZ0"), FormField("itemid", "9")))))
        val sent = asked.single()
        val boundary = sent.headers.getValue("content-type").substringAfter("boundary=")
        assertEquals(
            listOf("--$boundary", "Content-Disposition: form-data; name=\"repo_upload_file\"; filename=\"tugas %221%22%0D%0A.pdf\"", "Content-Type: application/pdf", "", "isi", "--$boundary",
                "Content-Disposition: form-data; name=\"sesskey\"", "", "AbC123xyZ0", "--$boundary", "Content-Disposition: form-data; name=\"itemid\"", "", "9", "--$boundary--", ""),
            sent.body.split("\r\n"),
        )
        assertEquals("${sent.body.length}", sent.headers["content-length"])
    }

    @Test
    fun aFileThatIsGoneSendsNothing() {
        val upload = FileUpload("f", PickedFile("a.pdf", "application/pdf", 4, "berkas"), emptyList())
        assertEquals(HttpReplyKind.FILE_UNREADABLE, ask(request(upload = upload)).kind, "shorter than it was when picked")
        deleteFile(picked)
        assertEquals(HttpReplyKind.FILE_UNREADABLE, ask(request(upload = upload)).kind)
        assertEquals(0, asked.size)
    }

    @Test
    fun aDownloadIsWholeOrNotThere() {
        val progress = DownloadProgress()
        answer = { say("x".repeat(70_000), 200, "Content-Disposition: inline", "Content-Type: application/pdf") }
        val reply = ask(request(body = "token=JEBAKAN", sendsCookies = false, save = FileSave(FileFolder.MATERIALS, "7-abc.pdf", progress)))
        assertEquals(listOf<Any?>(70_000L, "", 70_000L, "70000"), listOf(reply.savedBytes, reply.body, progress.received.value, reply.header("content-length")))

        answer = { say("""{"errorcode":"invalidtoken"}""", 200, "Content-Type: application/json; charset=utf-8") }
        val refused = ask(request(body = "x", save = FileSave(FileFolder.MATERIALS, "b.pdf")))
        assertEquals(listOf<Any?>(null, """{"errorcode":"invalidtoken"}"""), listOf(refused.savedBytes, refused.body))

        answer = { say("isi", 200, "Content-Type: application/pdf") }
        val stopped = DownloadProgress().apply { stop() }
        assertEquals(HttpReplyKind.STOPPED, ask(request(body = "x", save = FileSave(FileFolder.MATERIALS, "c.pdf", stopped))).kind)

        answer = { "HTTP/1.1 200 x\r\nContent-Type: application/pdf\r\nContent-Length: 50000\r\n\r\n" + "x".repeat(20_000) }
        assertEquals(HttpReplyKind.NETWORK_ERROR, ask(request(body = "x", sendsCookies = false, save = FileSave(FileFolder.MATERIALS, "d.pdf"))).kind)
        assertEquals(HttpReplyKind.NETWORK_ERROR, ask(request()).kind, "half a page is no answer")
        assertEquals(listOf("7-abc.pdf"), namesIn("$root/materials"), "no half file either")
    }

    @Test
    fun aFullPhoneIsNotTheLine() {
        writeFile("$root/materials", "a file where the folder should be".encodeToByteArray())
        answer = { say("isi", 200, "Content-Type: application/pdf") }
        assertEquals(HttpReplyKind.FILE_NOT_KEPT, ask(request(body = "x", save = FileSave(FileFolder.MATERIALS, "a.pdf"))).kind)
    }

    @Test
    fun lateIsNotTheSameAsUnreachable() {
        answer = { usleep(2_500_000u); say("ok") }
        assertEquals(HttpReplyKind.TIMEOUT, ask(request(timeoutMs = 1_000)).kind)
        answer = { null }
        assertEquals(HttpReplyKind.NETWORK_ERROR, ask(request()).kind)
        val before = asked.size
        assertEquals(HttpReplyKind.TIMEOUT, ask(request(body = "{}")).kind, "SIKOLA may have done it")
        assertEquals(before + 1, asked.size, "iOS does not send it a second time by itself")
        server.stop()
        assertEquals(HttpReplyKind.NETWORK_ERROR, ask(request(body = "{}")).kind)
    }

    /** "Hapus semua data", or another account, while the site is still answering. */
    @Test
    fun aLateAnswerBringsNoSessionBack() {
        cookies.replace(HOST, "Sesi=JEBAKANlama")
        answer = { cookies.forget(HOST); say("ok", 200, "Set-Cookie: Sesi=JEBAKANlambat") }
        ask(request())
        assertNull(vault.read(HOST))
        answer = { cookies.replace(HOST, "Sesi=JEBAKANorangLain"); say("ok", 200, "Set-Cookie: Sesi=JEBAKANlambat") }
        ask(request())
        assertEquals("Sesi=JEBAKANorangLain", vault.read(HOST))
    }

    @Test
    fun whatHasStartedRunsToItsEnd() = runBlocking {
        answer = { usleep(300_000u); say("ok", 200, "Set-Cookie: Sesi=JEBAKANbaru") }
        val leaving = launch(Dispatchers.Default, CoroutineStart.UNDISPATCHED) { http.send(request()) }
        while (asked.isEmpty()) usleep(5_000u)
        leaving.cancel()
        leaving.join()
        assertEquals("Sesi=JEBAKANbaru", vault.read(HOST))
    }

    @Test
    fun withoutPracticeOnlyHttps() {
        val real = SiteHttp(cookies, shelf, "2.0.0", "iPhone", { null })
        assertFailsWith<IllegalArgumentException> { runBlocking { real.send(request().copy(url = "$base/my/")) } }
        assertEquals(0, asked.size)
    }
}
