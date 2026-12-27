package dev.ikrar.sulo.core.practice

import dev.ikrar.sulo.core.platform.FileUpload
import dev.ikrar.sulo.core.platform.HttpClient
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.platform.UserAgent
import dev.ikrar.sulo.core.platform.userAgentHeader
import dev.ikrar.sulo.core.presensi.ScanLink
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.request.sesskeyInHtml
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient as JavaClient
import java.net.http.HttpRequest as JavaRequest
import java.net.http.HttpResponse as JavaResponse
import java.net.http.HttpTimeoutException
import java.time.Duration
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal fun setting(name: String): String =
    requireNotNull(System.getenv(name)?.ifEmpty { null }) { "Set $name to run the practice tests" }

/** The practice server's address. Only a private one: these tests must never reach the campus. */
internal fun practiceAddress(name: String): String = setting(name).trimEnd('/').also { address ->
    val host = URI(address).host
    require(host.all { it.isDigit() || it == '.' } && InetAddress.getByName(host).isSiteLocalAddress) { "$name is not on the home network" }
}

/**
 * A browser session on the practice server, standing in for the phone's network. The core asks the campus address and
 * passes all its own checks; only here, after them, the address becomes the practice one, and back in the answers.
 */
class PracticeSession(private var account: String, private val agent: String = "Sulo/2.0.0 (uji inti)") : HttpClient {
    private val base = practiceAddress("SULO_UJI_SIKOLA")
    private var cookies: Map<String, String> = emptyMap()
    private val shared = newClient()
    private val active = AtomicInteger()
    val most = AtomicInteger()
    var files: Map<String, ByteArray> = emptyMap()
    var requests: List<String> = emptyList()
        private set
    var sesskey: String = ""
        private set

    val site: String get() = base

    /** As if the web session had ended on this phone only: nothing on the server is touched. */
    fun dropCookies() {
        cookies = emptyMap()
        sesskey = ""
    }

    fun use(newSesskey: String) {
        sesskey = newSesskey
    }

    private fun nameFor(kind: UserAgent): String = if (kind == UserAgent.SULO) agent else userAgentHeader(kind, "2.0.0", "uji inti")

    private fun newClient(): JavaClient =
        JavaClient.newBuilder().followRedirects(JavaClient.Redirect.NEVER).connectTimeout(Duration.ofSeconds(10)).version(JavaClient.Version.HTTP_1_1).build()

    /** [opensDashboard]: false leaves the token's page to be the first one after signing in, as the app does. */
    fun signIn(student: String = account, opensDashboard: Boolean = true): PracticeSession {
        account = student
        cookies = emptyMap()
        val form = plain("GET", "$base/login/index.php").body()
        val token = Regex("name=\"logintoken\" value=\"([^\"]+)\"").find(form)!!.groupValues[1]
        val password = setting("SULO_UJI_SANDI_${account.uppercase()}")
        val fields = listOf("username" to account, "password" to password, "logintoken" to token)
        val body = fields.joinToString("&") { "${it.first}=${URLEncoder.encode(it.second, Charsets.UTF_8)}" }
        val answer = plain("POST", "$base/login/index.php", "application/x-www-form-urlencoded", body.toByteArray())
        check(answer.statusCode() == 303) { "$account could not sign in (${answer.statusCode()})" }
        if (opensDashboard) sesskey = checkNotNull(sesskeyInHtml(plain("GET", "$base/my/").body())) { "$account is not signed in" }
        return this
    }

    /** The panel that plays the lecturer and makes trouble. Only for the admin's session. */
    fun press(action: String, vararg options: Pair<String, String>): JsonElement {
        val body = JsonObject(
            mapOf(
                "sesskey" to JsonPrimitive(sesskey), "aksi" to JsonPrimitive(action),
                "opsi" to JsonObject(options.associate { it.first to JsonPrimitive(it.second) }),
            ),
        )
        val answer = plain("POST", "$base/local/ujisulo/ajax.php", "application/json", body.toString().toByteArray())
        check(answer.statusCode() == 200) { "$action: ${answer.statusCode()} ${answer.body().take(300)}" }
        return Json.parseToJsonElement(answer.body())
    }

    fun look(what: String, vararg parameters: Pair<String, String>): JsonElement {
        val query = (listOf("data" to what) + parameters).joinToString("&") { "${it.first}=${URLEncoder.encode(it.second, Charsets.UTF_8)}" }
        val answer = plain("GET", "$base/local/ujisulo/ajax.php?$query")
        check(answer.statusCode() == 200) { "$what: ${answer.statusCode()} ${answer.body().take(300)}" }
        return Json.parseToJsonElement(answer.body())
    }

    /** The address in a code on the lecturer's screen, as the campus would write it. */
    fun screen(address: String): String = campus(address)

    /** The code the lecturer's screen shows now, one of a list that each live some seconds. */
    fun changingCode(session: Long): String {
        val screen = "$base/mod/attendance/password.php?session=$session"
        plain("GET", screen)
        val codes = Json.parseToJsonElement(plain("GET", "$screen&returnpasswords=1").body()) as JsonObject
        val now = System.currentTimeMillis() / 1000
        return (codes.values.first { (it as JsonObject).getValue("expirytime").toString().trim('"').toLong() > now + 1 } as JsonObject)
            .getValue("password").toString().trim('"')
    }

    /** SIKOLA's own page in the app's web view, opened by the user's scan. Gives the status of each answer on the way. */
    fun visit(link: ScanLink): List<Int> {
        var url = base + link.url.removePrefix(Limits.SIKOLA_ORIGIN)
        val seen = mutableListOf<Int>()
        while (seen.size < 5) {
            val answer = plain("GET", url)
            seen += answer.statusCode()
            url = answer.headers().firstValue("location").orElse(null)?.takeIf { it.startsWith(base) } ?: break
        }
        return seen
    }

    private fun plain(method: String, url: String, type: String? = null, body: ByteArray? = null): JavaResponse<String> =
        exchange(shared, method, url, type, body, Duration.ofSeconds(150))

    private fun exchange(client: JavaClient, method: String, url: String, type: String?, body: ByteArray?, timeout: Duration, withCookies: Boolean = true, name: String = agent): JavaResponse<String> {
        val publisher = body?.let(JavaRequest.BodyPublishers::ofByteArray) ?: JavaRequest.BodyPublishers.noBody()
        val request = JavaRequest.newBuilder(URI(url)).method(method, publisher).timeout(timeout).header("User-Agent", name)
        type?.let { request.header("Content-Type", it) }
        if (withCookies && cookies.isNotEmpty()) request.header("Cookie", cookies.entries.joinToString("; ") { "${it.key}=${it.value}" })
        val answer = client.send(request.build(), JavaResponse.BodyHandlers.ofString())
        if (withCookies) answer.headers().allValues("set-cookie").map { it.substringBefore(';') }.forEach { pair ->
            cookies = cookies + (pair.substringBefore('=') to pair.substringAfter('='))
        }
        return answer
    }

    override suspend fun send(request: HttpRequest): HttpReply = withContext(Dispatchers.IO) {
        require(request.url.startsWith("${Limits.SIKOLA_ORIGIN}/")) { "not SIKOLA" }
        require(!request.followsRedirects)
        most.accumulateAndGet(active.incrementAndGet(), ::maxOf)
        requests = requests + "${request.method} ${request.url.removePrefix(Limits.SIKOLA_ORIGIN).substringBefore("sesskey=")}"
        try {
            answer(request)
        } catch (_: HttpTimeoutException) {
            HttpReply(HttpReplyKind.TIMEOUT)
        } catch (_: java.io.IOException) {
            HttpReply(HttpReplyKind.NETWORK_ERROR)
        } finally {
            active.decrementAndGet()
        }
    }

    private fun answer(request: HttpRequest): HttpReply {
        val boundary = "sulo${Random.nextLong().toULong()}"
        val upload = request.upload
        val body = upload?.let { multipart(it, boundary) } ?: request.body?.toByteArray()
        val type = if (upload != null) "multipart/form-data; boundary=$boundary" else request.contentType
        val client = if (request.freshConnection) newClient() else shared
        val url = base + request.url.removePrefix(Limits.SIKOLA_ORIGIN)
        val got = exchange(client, request.method, url, type, body, Duration.ofMillis(request.timeoutMs.toLong()), request.sendsCookies, nameFor(request.agent))
        val headers = got.headers().map().mapValues { campus(it.value.first()) }
        return HttpReply(HttpReplyKind.ANSWER, got.statusCode(), headers, campus(got.body()))
    }

    /** The practice address in an answer read as the campus one: plain, as JSON, and as JSON inside JSON, which is how a batch with the token answers. */
    private fun campus(text: String): String = listOf("/", "\\/", "\\\\\\/").fold(text) { all, slash ->
        all.replace(base.replace("/", slash), Limits.SIKOLA_ORIGIN.replace("/", slash))
    }

    private fun multipart(upload: FileUpload, boundary: String): ByteArray = ByteArrayOutputStream().apply {
        fun line(text: String) = write("$text\r\n".toByteArray())
        line("--$boundary")
        line("Content-Disposition: form-data; name=\"${upload.fileField}\"; filename=\"${upload.file.name}\"")
        line("Content-Type: ${upload.file.type}")
        line("")
        write(files.getValue(upload.file.reference))
        line("")
        for (field in upload.fields) {
            line("--$boundary")
            line("Content-Disposition: form-data; name=\"${field.name}\"")
            line("")
            line(field.value)
        }
        line("--$boundary--")
    }.toByteArray()
}
