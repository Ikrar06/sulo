package dev.ikrar.sulo.core.signin

import dev.ikrar.sulo.core.neosia.NeosiaModule
import dev.ikrar.sulo.core.net.RequestLogEntry
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.net.parseForm
import dev.ikrar.sulo.core.net.valueOf
import dev.ikrar.sulo.core.platform.CachePolicy
import dev.ikrar.sulo.core.platform.HttpClient
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.platform.UserAgent
import dev.ikrar.sulo.core.request.GateHost
import dev.ikrar.sulo.core.request.NativeLimits
import dev.ikrar.sulo.core.request.SikolaGate
import dev.ikrar.sulo.core.request.TestClock
import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.secret.SecretKeeper
import dev.ikrar.sulo.core.secret.SecretSlot
import dev.ikrar.sulo.core.sipakamase.SipakamaseModule
import dev.ikrar.sulo.core.sipakamase.SipakamaseReads
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.MemoryVault
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.token.SikolaToken
import dev.ikrar.sulo.core.token.WebSession
import dev.ikrar.sulo.core.token.WebSessionHost
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json

const val NAME = "JEBAKANnama"
const val RIGHT = "JEBAKAN sandi & =%+\"é"
const val WRONG = "JEBAKAN keliru"
private const val CLIENT_SECRET = "JEBAKANklien"
private const val DAY = 86_400L

const val NEOSIA_DOOR = "https://api.neosia.unhas.ac.id/oauth/token"
const val SIPAKAMASE_DOOR = "https://sipakamase.unhas.ac.id/login"
const val SIKOLA_DOOR = "https://sikola-v2.unhas.ac.id/login/token.php"

fun json(body: String, status: Int = 200) = HttpReply(HttpReplyKind.ANSWER, status, mapOf("Content-Type" to "application/json; charset=utf-8"), body)
fun html(body: String, status: Int = 200) = HttpReply(HttpReplyKind.ANSWER, status, mapOf("Content-Type" to "text/html"), body)
fun redirect(to: String) = HttpReply(HttpReplyKind.ANSWER, 302, mapOf("Location" to to))
val LOST = HttpReply(HttpReplyKind.NETWORK_ERROR)
private const val FORM = "<form><input name=username><input type=password name=password></form>"

/** The three sites with one student, answering as their practice twins were seen to. */
class SignInWorld : HttpClient, GateHost {
    val store = MemoryStore(mapOf("global:currentUser" to "7"))
    val vault = MemoryVault()
    val secrets = SecretKeeper(vault)
    val clock = TestClock()
    val turn = StoreTurn()
    val sent = mutableListOf<HttpRequest>()
    val log = mutableListOf<RequestLogEntry>()

    /** The password each site takes. */
    var passwords = SignInSite.entries.associateWith { RIGHT }
    var sikolaUser = 7L
    var webKeys = 0

    /** Instead of the site's own answer. */
    var instead: (HttpRequest) -> HttpReply? = { null }
    var during: suspend (HttpRequest) -> Unit = {}

    /** What NEOSIA takes now, and whether its data stays closed even so. */
    private var given = 0
    var liveToken: String? = null
    var dataClosed = false
    var signedInToSipakamase = false
    private var sikolaToken: String? = null
    private var webAlive = false
    private var key: String? = null
    private var most = 0
    private var active = 0

    private val scheduler = Scheduler(this, store, clock, { 1.0 }, { log += it }, Dispatchers.Unconfined)
    val gate = SikolaGate(scheduler, store, clock, this, NativeLimits.gateSettings(), dispatcher = Dispatchers.Unconfined)
    val tokens = SikolaToken(gate, secrets) { ByteArray(it) }
    val reads = SipakamaseReads(scheduler, store, clock, turn)
    val neosia = NeosiaModule(store, clock, turn)
    val sipakamase = SipakamaseModule(store, clock, turn)
    val auto = AutoSignIn(scheduler, tokens, reads, NeosiaClient("2", Secret(CLIENT_SECRET)), store, clock, secrets, Dispatchers.Unconfined)
    val web = WebSession(tokens, object : WebSessionHost {
        override suspend fun onSessionOpened(sesskey: Secret) { key = sesskey.reveal() }
        override suspend fun onSessionDiscarded() = Unit
    })

    fun knocks(site: SignInSite): Int = sent.count { it.url == doorOf(site) }
    private fun doorOf(site: SignInSite) = when (site) {
        SignInSite.NEOSIA -> NEOSIA_DOOR
        SignInSite.SIPAKAMASE -> SIPAKAMASE_DOOR
        SignInSite.SIKOLA -> SIKOLA_DOOR
    }

    override suspend fun send(request: HttpRequest): HttpReply {
        sent += request
        active += 1
        most = maxOf(most, active)
        try {
            during(request)
            return instead(request) ?: answer(request)
        } finally {
            active -= 1
        }
    }

    private fun answer(request: HttpRequest): HttpReply = if (request.url.startsWith("https://api.neosia.unhas.ac.id/api/")) neosiaPage(request) else when (request.url) {
        NEOSIA_DOOR -> neosiaDoor(request)
        SIPAKAMASE_DOOR -> {
            val fields = parseForm(request.body!!)
            assertEquals(listOf("username", "password"), fields.map { it.name })
            if (takes(SignInSite.SIPAKAMASE, fields.valueOf("username"), fields.valueOf("password"))) redirect("/home/").also { signedInToSipakamase = true } else html(FORM)
        }
        SIKOLA_DOOR -> sikolaDoor(request)
        "https://sipakamase.unhas.ac.id/caktifitasmahasiswa/content" ->
            if (signedInToSipakamase) html(RUNNING_PAGE) else redirect("/login?next=%2Fcaktifitasmahasiswa%2Fcontent")
        "https://sikola-v2.unhas.ac.id/webservice/rest/server.php" -> rest(request)
        "https://sikola-v2.unhas.ac.id/admin/tool/mobile/autologin.php" -> redirect("https://sikola-v2.unhas.ac.id/").also { webAlive = true }
        "https://sikola-v2.unhas.ac.id/my/" -> html("""<script>M.cfg = {"sesskey":"AbC123xyZ0","userId":$sikolaUser};</script>""")
        else -> error("asked ${request.url.substringBefore('?')}")
    }

    private fun takes(site: SignInSite, name: String?, password: String?) = name == NAME && password == passwords.getValue(site)

    private fun neosiaDoor(request: HttpRequest): HttpReply {
        val body = Json.parseToJsonElement(request.body!!)
        assertEquals("application/json" to "application/json", request.contentType to request.accept)
        assertEquals(listOf("password", "2", CLIENT_SECRET, ""), listOf("grant_type", "client_id", "client_secret", "scope").map { body[it].text })
        if (!takes(SignInSite.NEOSIA, body["username"].text, body["password"].text)) return json("""{"message":"These credentials do not match our records."}""", 401)
        given += 1
        liveToken = "JEBAKANneosia.token-$given"
        return json("""{"token_type":"Bearer","expires_in":432000,"access_token":"$liveToken","refresh_token":"JEBAKANsegar"}""")
    }

    /** What NEOSIA has of the student, by the end of the address. */
    var neosiaHas = mapOf("getTranskripMahasiswa" to "{}", "belanja_krs" to "{}", "checkJadwalBelanjaKRS" to "{}", "semester" to "{}")
    val neosiaAsked: List<String> get() = sent.filter { "/api/mahasiswa/" in it.url }.map { it.url.substringAfterLast('/') }

    private fun neosiaPage(request: HttpRequest): HttpReply {
        assertEquals(listOf<Any?>("GET", null, false, false, CachePolicy.NO_STORE, UserAgent.SULO, "application/json"),
            listOf(request.method, request.body, request.sendsCookies, request.followsRedirects, request.cache, request.agent, request.accept))
        val opened = neosiaData(assertNotNull(request.bearer))
        return if (opened.status == 200) json(neosiaHas.getValue(request.url.substringAfterLast('/'))) else opened
    }

    var dataReads = 0
    fun neosiaData(token: Secret): HttpReply {
        dataReads += 1
        return if (!dataClosed && token.reveal() == liveToken) json("{}") else json("""{"message":"Unauthenticated."}""", 401)
    }

    private fun sikolaDoor(request: HttpRequest): HttpReply {
        val fields = parseForm(request.body!!)
        assertEquals("moodle_mobile_app", fields.valueOf("service"))
        if (!takes(SignInSite.SIKOLA, fields.valueOf("username"), fields.valueOf("password"))) return json("""{"error":"JEBAKAN salah","errorcode":"invalidlogin","stacktrace":null}""")
        sikolaToken = "JEBAKANtoken0000000000000000000$sikolaUser"
        return json("""{"token":"$sikolaToken","privatetoken":"JEBAKANprivat000000000000000000000000000000000000000000000000000"}""")
    }

    private fun rest(request: HttpRequest): HttpReply {
        val fields = parseForm(request.body!!)
        if (fields.valueOf("wstoken") != sikolaToken) return json("""{"exception":"x","errorcode":"invalidtoken","message":"x"}""")
        if (fields.valueOf("wsfunction") != "tool_mobile_get_autologin_key") return json("""{"userid":$sikolaUser}""")
        webKeys += 1
        return json("""{"key":"JEBAKANkunci00000000000000000001","warnings":[]}""")
    }

    suspend fun connectAll() {
        neosia.connect()
        sipakamase.connect()
        store.set("global:session", """{"state":"EXPIRED","userId":7,"checkedAt":1,"expiredAt":1}""")
    }

    suspend fun turnOn(site: SignInSite, password: String = RIGHT) = auto.turnOn(site, " $NAME ", Secret(password))

    /** The state in which [renewEnded] has something to do there. */
    suspend fun end(site: SignInSite) {
        when (site) {
            SignInSite.NEOSIA -> clock.now += 4 * DAY
            SignInSite.SIPAKAMASE -> {
                signedInToSipakamase = false
                clock.now += 600
                reads.refresh()
            }
            SignInSite.SIKOLA -> {
                sikolaToken = null
                vault.remove(listOf(SecretSlot.SIKOLA_TOKEN))
            }
        }
    }

    /** Every secret holds the word JEBAKAN: it may be sent and kept in the vault, and be nowhere else. */
    fun assertNothingLeaked(vararg results: Any?) {
        val everywhere = listOf(store.data, log, sent, vault.data, results.toList(), sent.map { it.url }).joinToString("\n")
        assertFalse("JEBAKAN" in everywhere, everywhere)
        assertFalse("sandi" in everywhere)
        assertEquals(true, most <= 1, "two requests at once")
        // A password only ever goes to the site it was typed for, over HTTPS, and never through the phone's cache.
        for (request in sent.filter { "sandi" in it.body.orEmpty() || "keliru" in it.body.orEmpty() }) {
            assertEquals(true, request.url in listOf(NEOSIA_DOOR, SIPAKAMASE_DOOR, SIKOLA_DOOR), request.url)
            assertEquals(listOf<Any>("POST", CachePolicy.NO_STORE, false, UserAgent.SULO), listOf(request.method, request.cache, request.followsRedirects, request.agent))
            assertEquals(request.url == SIPAKAMASE_DOOR, request.sendsCookies)
        }
    }

    override suspend fun sesskey(): String? = key
    override suspend fun updateRequired(): Boolean = false
    override suspend fun waitBeforeConfirming() = Unit
    override suspend fun onSessionEnded(why: String) { key = null }

    private companion object {
        val RUNNING_PAGE = coreVectors("sipakamase").getValue("bases")["running"].text
    }
}
