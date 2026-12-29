package dev.ikrar.sulo.core.token

import dev.ikrar.sulo.core.net.RequestLogEntry
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.net.parseForm
import dev.ikrar.sulo.core.net.valueOf
import dev.ikrar.sulo.core.platform.HttpClient
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.platform.UserAgent
import dev.ikrar.sulo.core.request.GateHost
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.request.NativeLimits
import dev.ikrar.sulo.core.request.SikolaGate
import dev.ikrar.sulo.core.request.TestClock
import dev.ikrar.sulo.core.request.onSesskeyReceived
import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.secret.SecretKeeper
import dev.ikrar.sulo.core.secret.md5Hex
import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.MemoryVault
import java.util.Base64
import kotlin.test.assertFalse
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

const val TOKEN = "JEBAKANtoken00000000000000000001"
const val NEXT_TOKEN = "JEBAKANtoken00000000000000000002"
const val PRIVATE = "JEBAKANprivat0000000000000000000000000000000000000000000000000001"
const val WEB_KEY = "JEBAKANkunci00000000000000000001"
const val OLD_SESSKEY = "JEBAKANs01"
const val NEW_SESSKEY = "JEBAKANs02"

/** A small SIKOLA with one student, which behaves as the practice server was seen to. */
class TokenWorld(site: String = Limits.SIKOLA_ORIGIN) : HttpClient, GateHost {
    val store = MemoryStore(mapOf("global:currentUser" to "7"))
    val vault = MemoryVault()
    val secrets = SecretKeeper(vault)
    var discarded = 0
    val clock = TestClock()
    val sent = mutableListOf<HttpRequest>()
    val log = mutableListOf<RequestLogEntry>()

    /** The only names SIKOLA takes, and what it does. */
    var token: String? = TOKEN
    var nextToken = TOKEN
    var privateAlong = true
    var user = 7L
    var webAlive = true
    var serviceOff = false
    var expiresNow = false
    var keyAnswer: String? = null
    var entry = HttpReply(HttpReplyKind.ANSWER, 303, mapOf("Location" to "${Limits.SIKOLA_ORIGIN}/"))
    var signedSite = site
    var asPage = false
    var broken: (HttpRequest) -> HttpReply? = { null }

    /** What each function answers, as JSON, or "!code"; null for a stand-in that only counts. */
    var answers: ((String, JsonObject) -> String)? = null
    val asked = mutableListOf<Pair<String, JsonObject>>()
    var servedAt: (() -> String)? = null

    /** Something that happens while SIKOLA is answering. */
    var during: suspend (HttpRequest) -> Unit = {}

    private var currentSesskey: String? = OLD_SESSKEY
    val scheduler = Scheduler(this, store, clock, { 1.0 }, { log += it }, Dispatchers.Unconfined)
    val gate = SikolaGate(scheduler, store, clock, this, NativeLimits.gateSettings(), dispatcher = Dispatchers.Unconfined)
    val tokens = SikolaToken(gate, secrets) { count -> ByteArray(count) { (it * 17).toByte() } }
    val web = WebSession(tokens, object : WebSessionHost {
        override suspend fun onSessionOpened(sesskey: Secret) { currentSesskey = sesskey.reveal() }
        override suspend fun onSessionDiscarded() { discarded += 1 }
    })

    fun requestsTo(path: String): List<HttpRequest> = sent.filter { path in it.url }
    fun functions(): List<String> = requestsTo("rest/server.php").map { parseForm(it.body!!).valueOf("wsfunction")!! }

    override suspend fun send(request: HttpRequest): HttpReply {
        sent += request
        during(request)
        broken(request)?.let { return it }
        return when (request.url.removePrefix(Limits.SIKOLA_ORIGIN).substringBefore('?')) {
            "/admin/tool/mobile/launch.php" -> launch(request)
            "/webservice/rest/server.php" -> rest(request)
            "/admin/tool/mobile/autologin.php" -> entry.also { if (it.isRedirect && "/login/" !in it.header("location")!!) webAlive = true }
            "/my/" -> page()
            else -> if (webAlive) json("""[{"error":false,"data":{"userid":$user,"timeremaining":900}}]""") else json("""{"error":"x","errorcode":"servicerequireslogin"}""")
        }
    }

    private fun page(): HttpReply = if (!webAlive) toLogin() else html("""<script>M.cfg = {"sesskey":"$NEW_SESSKEY","userId":$user};</script>""")

    private fun launch(request: HttpRequest): HttpReply {
        check(request.sendsCookies)
        if (!webAlive) return toLogin()
        if (token == null) token = nextToken
        val passport = parseForm(request.url.substringAfter('?')).valueOf("passport")!!
        val parts = listOfNotNull(md5Hex(signedSite + passport), token, PRIVATE.takeIf { privateAlong })
        val address = "moodlemobile://token=" + Base64.getEncoder().encodeToString(parts.joinToString(":::").toByteArray())
        return if (asPage) html("""<a id="launchapp" href="$address">Buka</a>""") else HttpReply(HttpReplyKind.ANSWER, 302, mapOf("Location" to address))
    }

    private fun rest(request: HttpRequest): HttpReply {
        val fields = parseForm(request.body!!)
        if (serviceOff) return refusal("accessexception")
        if (expiresNow) {
            expiresNow = false
            token = null
            return refusal("accessexception")
        }
        if (token == null || fields.valueOf("wstoken") != token) return refusal("invalidtoken")
        return when (fields.valueOf("wsfunction")) {
            "core_webservice_get_site_info" -> json("""{"userid":$user,"fullname":"JEBAKAN NAMA"}""")
            "tool_mobile_get_autologin_key" -> keyAnswer?.let(::refusal) ?: when {
                request.agent != UserAgent.MOODLE_COMPATIBLE -> refusal("apprequired")
                fields.valueOf("privatetoken") != PRIVATE -> refusal("invalidprivatetoken")
                else -> json("""{"key":"$WEB_KEY","autologinurl":"${Limits.SIKOLA_ORIGIN}/admin/tool/mobile/autologin.php","warnings":[]}""")
            }
            else -> {
                answers?.let { return batch(fields.filter { it.name.endsWith("[function]") }.map { it.value }, fields.filter { it.name.endsWith("[arguments]") }.map { it.value }, it) }
                val asked = fields.count { it.name.endsWith("[function]") }
                json(List(asked) { """{"error":false,"data":${JsonPrimitive("""{"n":$it}""")}}""" }.joinToString(",", """{"responses":[""", "]}"))
            }
        }
    }

    /** As Moodle does it: one after the other, and nothing after the first that fails. */
    private fun batch(functions: List<String>, arguments: List<String>, answer: (String, JsonObject) -> String): HttpReply {
        val parts = mutableListOf<String>()
        for ((function, given) in functions.zip(arguments)) {
            val args = Json.parseToJsonElement(given).jsonObject
            asked += function to args
            val data = answer(function, args)
            val isError = data.startsWith("!")
            val body = if (isError) """{"exception":"x","errorcode":"${data.drop(1)}","message":"JEBAKAN pesan"}""" else data
            parts += if (isError) """{"error":true,"exception":${JsonPrimitive(body)}}""" else """{"error":false,"data":${JsonPrimitive(body)}}"""
            if (isError) break
        }
        val reply = json(parts.joinToString(",", """{"responses":[""", "]}"))
        return servedAt?.let { reply.copy(headers = reply.headers + ("Date" to it())) } ?: reply
    }

    private fun toLogin() = HttpReply(HttpReplyKind.ANSWER, 303, mapOf("Location" to "${Limits.SIKOLA_ORIGIN}/login/index.php"))
    private fun refusal(code: String) = json("""{"exception":"x","errorcode":"$code","message":"JEBAKAN pesan"}""")
    private fun json(body: String) = HttpReply(HttpReplyKind.ANSWER, 200, mapOf("Content-Type" to "application/json"), body)
    private fun html(body: String) = HttpReply(HttpReplyKind.ANSWER, 200, mapOf("Content-Type" to "text/html; charset=utf-8"), body)

    override suspend fun sesskey(): String? = currentSesskey
    override suspend fun updateRequired(): Boolean = false
    override suspend fun waitBeforeConfirming() = Unit
    override suspend fun onSessionEnded(why: String) { currentSesskey = null }

    /** The student signed in on SIKOLA's own page. */
    suspend fun startWeb() {
        webAlive = true
        currentSesskey = OLD_SESSKEY
        onSesskeyReceived(store, clock)
    }

    /** The web session is over and Sulo knows it. */
    suspend fun endWeb() {
        webAlive = false
        currentSesskey = null
        store.set("global:session", """{"state":"EXPIRED","userId":7,"checkedAt":1,"expiredAt":1}""")
    }

    /** Every secret here holds the word JEBAKAN: it may be sent and kept in the vault, and be nowhere else. */
    fun assertNothingLeaked(vararg results: Any?) {
        val everywhere = listOf(store.data, log, sent, vault.data, results.toList(), sent.map { it.url }).joinToString("\n")
        // The web session's own key stands in the address of Moodle's service, as Moodle wants it.
        assertFalse("JEBAKAN" in everywhere.replace("sesskey=$OLD_SESSKEY", "").replace("sesskey=$NEW_SESSKEY", ""), everywhere)
    }
}

fun packed(token: String = TOKEN, private: String? = PRIVATE, user: Long = 7): Secret = TokenKeys(user, Secret(token), private?.let(::Secret)).packed()
