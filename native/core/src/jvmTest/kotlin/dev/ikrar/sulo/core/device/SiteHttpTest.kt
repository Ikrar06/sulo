package dev.ikrar.sulo.core.device

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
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
import java.io.File
import java.net.CookieHandler
import java.net.CookieManager
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.concurrent.Executors
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

private const val SIKOLA = "https://sikola-v2.unhas.ac.id"
private const val HOST = "sikola-v2.unhas.ac.id"

private class Asked(val method: String, val path: String, val headers: Map<String, String>, val body: String)

class SiteHttpTest {
    private val root = Files.createTempDirectory("sulo").toFile()
    private val asked = mutableListOf<Asked>()
    private var answer: (HttpExchange) -> Unit = { it.say("ok") }
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        executor = Executors.newCachedThreadPool { task -> Thread(task).also { it.isDaemon = true } }
        createContext("/") { exchange ->
            val body = exchange.requestBody.readBytes().toString(Charsets.ISO_8859_1)
            asked += Asked(exchange.requestMethod, exchange.requestURI.toString(), exchange.requestHeaders.mapKeys { it.key.lowercase() }.mapValues { it.value.joinToString("|") }, body)
            answer(exchange)
        }
        start()
    }
    private val base = "http://127.0.0.1:${server.address.port}"
    private val vault = MemoryCookies()
    private val cookies = SiteCookies(vault)
    private val shelf = FolderShelf(root)
    private var picked: ByteArray? = "isi".toByteArray()
    private val addresses = object : PracticeAddresses {
        override fun outgoing(url: String) = url.replace(SIKOLA, base)
        override fun incoming(text: String) = text.replace(base, SIKOLA)
    }
    private val http = SiteHttp(cookies, shelf, "2.0.0", "Android", { picked?.inputStream() }, addresses)

    @AfterTest
    fun stop() {
        server.stop(0)
        CookieHandler.setDefault(null)
        root.deleteRecursively()
    }

    private fun HttpExchange.say(text: String, status: Int = 200, vararg headers: Pair<String, String>) {
        headers.forEach { responseHeaders.add(it.first, it.second) }
        val bytes = text.toByteArray()
        sendResponseHeaders(status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
        responseBody.use { it.write(bytes) }
    }

    private fun request(
        path: String = "/my/", body: String? = null, sendsCookies: Boolean = true, follows: Boolean = false, timeoutMs: Int = 5_000,
        upload: FileUpload? = null, agent: UserAgent = UserAgent.SULO, bearer: Secret? = null, save: FileSave? = null,
    ) = HttpRequest(
        SIKOLA + path, if (body == null && upload == null) "GET" else "POST", body?.let { "application/json" }, body, sendsCookies, follows, CachePolicy.NO_STORE,
        timeoutMs, false, upload, agent, null, bearer, save,
    )

    private fun send(request: HttpRequest): HttpReply = runBlocking { http.send(request) }

    @Test
    fun whatTheCoreMadeIsWhatIsSent() {
        cookies.replace(HOST, "Sesi=JEBAKANsatu; lain=2")
        CookieHandler.setDefault(CookieManager())
        send(request("/lib/ajax/service.php?x=1", """{"a":"é"}""", bearer = Secret("JEBAKANtiket")))
        val sent = asked.single()
        assertEquals(listOf("POST", "/lib/ajax/service.php?x=1"), listOf(sent.method, sent.path))
        assertEquals("""{"a":"é"}""", sent.body.toByteArray(Charsets.ISO_8859_1).decodeToString())
        assertEquals(listOf("Sulo/2.0.0 (Android)", "Sesi=JEBAKANsatu; lain=2", "Bearer JEBAKANtiket", "application/json"), listOf("user-agent", "cookie", "authorization", "content-type").map { sent.headers[it] })
        send(request(sendsCookies = false, agent = UserAgent.MOODLE_COMPATIBLE))
        assertEquals(listOf(null, "Sulo/2.0.0 (kompatibel MoodleMobile)"), listOf("cookie", "user-agent").map { asked.last().headers[it] })
    }

    @Test
    fun aRedirectIsTheAnswer() {
        answer = { it.say("", 303, "Location" to "$base/login/index.php") }
        val reply = send(request())
        assertTrue(reply.isRedirect)
        assertEquals("$SIKOLA/login/index.php", reply.header("location"))
        assertEquals(1, asked.size)
    }

    @Test
    fun aGuestsCookieNeverReplacesTheStudents() {
        cookies.replace(HOST, "Sesi=JEBAKANsatu")
        val guest = "Set-Cookie" to "Sesi=JEBAKANtamu; path=/; secure"
        answer = { it.say("""[{"error":true,"exception":{"errorcode":"servicerequireslogin"}}]""", 200, guest) }
        send(request())
        answer = { it.say("", 303, guest, "Location" to "/login/index.php") }
        val reply = send(request())
        assertEquals("Sesi=JEBAKANsatu", vault.read(HOST))
        assertNull(reply.header("set-cookie"), "it does not even reach the core")
        answer = { it.say("halaman", 200, "Set-Cookie" to "Sesi=JEBAKANdua; path=/", "Set-Cookie" to "lain=1", "Set-Cookie" to "lama=deleted; Max-Age=0") }
        send(request(sendsCookies = false))
        assertEquals("Sesi=JEBAKANsatu", vault.read(HOST))
        send(request())
        assertEquals("Sesi=JEBAKANdua; lain=1", vault.read(HOST))
    }

    /** Moodle first gives the guest one, then the student. */
    @Test
    fun theLastOfTwoCookiesCounts() {
        answer = { it.say("", 303, "Set-Cookie" to "Sesi=JEBAKANtamu; path=/", "Set-Cookie" to "Sesi=JEBAKANmasuk; path=/", "Location" to "/my/") }
        send(request())
        assertEquals("Sesi=JEBAKANmasuk", vault.read(HOST))
    }

    @Test
    fun aPickedFileGoesBetweenItsFields() {
        val file = PickedFile("tugas \"1\"\r\n.pdf", "application/pdf", 3, "berkas")
        send(request("/repository/repository_ajax.php", upload = FileUpload("repo_upload_file", file, listOf(FormField("sesskey", "AbC123xyZ0"), FormField("itemid", "9")))))
        val sent = asked.single()
        val boundary = sent.headers.getValue("content-type").substringAfter("boundary=")
        val lines = sent.body.split("\r\n")
        assertEquals(
            listOf("--$boundary", "Content-Disposition: form-data; name=\"repo_upload_file\"; filename=\"tugas %221%22%0D%0A.pdf\"", "Content-Type: application/pdf", "", "isi", "--$boundary",
                "Content-Disposition: form-data; name=\"sesskey\"", "", "AbC123xyZ0", "--$boundary", "Content-Disposition: form-data; name=\"itemid\"", "", "9", "--$boundary--", ""),
            lines,
        )
        assertEquals("${sent.body.length}", sent.headers["content-length"])
    }

    @Test
    fun aFileThatIsGoneSendsNothingWhole() {
        val upload = FileUpload("f", PickedFile("a.pdf", "application/pdf", 3, "berkas"), emptyList())
        picked = null
        assertEquals(HttpReplyKind.FILE_UNREADABLE, send(request(upload = upload)).kind)
        picked = "is".toByteArray()
        assertEquals(HttpReplyKind.FILE_UNREADABLE, send(request(upload = upload)).kind, "shorter than it was when picked")
        assertEquals(0, asked.count { "--" in it.body && it.body.trimEnd().endsWith("--") })
    }

    @Test
    fun aDownloadIsWholeOrNotThere() {
        val progress = DownloadProgress()
        val save = FileSave(FileFolder.MATERIALS, "7-abc.pdf", progress)
        answer = { it.say("x".repeat(70_000), 200, "Content-Disposition" to "inline", "Content-Type" to "application/pdf") }
        val reply = send(request(body = "token=JEBAKAN", sendsCookies = false, save = save))
        assertEquals(listOf<Any?>(70_000L, "", 70_000L, "70000"), listOf(reply.savedBytes, reply.body, progress.received.value, reply.header("content-length")))
        assertEquals(listOf("7-abc.pdf"), runBlocking { shelf.names(FileFolder.MATERIALS) })

        answer = { it.say("""{"errorcode":"invalidtoken"}""", 200, "Content-Type" to "application/json; charset=utf-8") }
        val refused = send(request(body = "x", save = FileSave(FileFolder.MATERIALS, "b.pdf")))
        assertEquals(listOf<Any?>(null, """{"errorcode":"invalidtoken"}"""), listOf(refused.savedBytes, refused.body))

        answer = { it.say("isi", 200, "Content-Type" to "application/pdf") }
        val stopped = DownloadProgress().apply { stop() }
        assertEquals(HttpReplyKind.STOPPED, send(request(body = "x", save = FileSave(FileFolder.MATERIALS, "c.pdf", stopped))).kind)

        answer = {
            it.responseHeaders.add("Content-Type", "application/pdf")
            it.sendResponseHeaders(200, 50_000)
            it.responseBody.write(ByteArray(20_000))
            it.responseBody.flush()
            it.close()
        }
        val broken = send(request(body = "x", sendsCookies = false, save = FileSave(FileFolder.MATERIALS, "d.pdf")))
        assertTrue(broken.kind == HttpReplyKind.NETWORK_ERROR, "$broken")
        assertEquals(HttpReplyKind.NETWORK_ERROR, send(request()).kind, "half a page is no answer")
        assertEquals(listOf("7-abc.pdf"), File(root, "materials").list()!!.toList(), "no half file either")
    }

    @Test
    fun aFullPhoneIsNotTheLine() {
        File(root, "materials").writeText("a file where the folder should be")
        answer = { it.say("isi", 200, "Content-Type" to "application/pdf") }
        assertEquals(HttpReplyKind.FILE_NOT_KEPT, send(request(body = "x", save = FileSave(FileFolder.MATERIALS, "a.pdf"))).kind)
    }

    @Test
    fun lateIsNotTheSameAsUnreachable() {
        answer = { Thread.sleep(1_500); it.say("ok") }
        assertEquals(HttpReplyKind.TIMEOUT, send(request(timeoutMs = 300)).kind)
        answer = { it.close() }
        assertEquals(HttpReplyKind.NETWORK_ERROR, send(request()).kind)
        assertEquals(HttpReplyKind.TIMEOUT, send(request(body = "{}")).kind, "SIKOLA may have done it")
        server.stop(0)
        assertEquals(HttpReplyKind.NETWORK_ERROR, send(request(body = "{}")).kind)
    }

    /** "Hapus semua data", or another account, while the site is still answering. */
    @Test
    fun aLateAnswerBringsNoSessionBack() {
        cookies.replace(HOST, "Sesi=JEBAKANlama")
        answer = { cookies.forget(HOST); it.say("ok", 200, "Set-Cookie" to "Sesi=JEBAKANlambat") }
        send(request())
        assertNull(vault.read(HOST))
        answer = { cookies.replace(HOST, "Sesi=JEBAKANorangLain"); it.say("ok", 200, "Set-Cookie" to "Sesi=JEBAKANlambat") }
        send(request())
        assertEquals("Sesi=JEBAKANorangLain", vault.read(HOST))
        answer = { it.say("ok", 200, "Set-Cookie" to "Sesi=JEBAKANbaru") }
        send(request())
        assertEquals("Sesi=JEBAKANbaru", vault.read(HOST))
    }

    @Test
    fun whatHasStartedRunsToItsEnd() = runBlocking {
        answer = { Thread.sleep(300); it.say("ok", 200, "Set-Cookie" to "Sesi=JEBAKANbaru") }
        val leaving = launch(Dispatchers.Default, CoroutineStart.UNDISPATCHED) { http.send(request()) }
        while (asked.isEmpty()) Thread.sleep(5)
        leaving.cancel()
        leaving.join()
        assertEquals("Sesi=JEBAKANbaru", vault.read(HOST))
    }

    @Test
    fun withoutPracticeOnlyHttps() {
        val real = SiteHttp(cookies, shelf, "2.0.0", "Android", { null })
        assertFailsWith<IllegalArgumentException> { runBlocking { real.send(request().copy(url = "$base/my/")) } }
        assertEquals(0, asked.size)
    }
}

class MemoryCookies : CookieVault {
    private var all: Map<String, String> = emptyMap()
    override fun read(host: String): String? = all[host]
    override fun write(host: String, cookies: String?) { all = if (cookies == null) all - host else all + (host to cookies) }
}
