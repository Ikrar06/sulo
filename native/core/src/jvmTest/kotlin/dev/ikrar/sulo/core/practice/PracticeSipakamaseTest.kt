package dev.ikrar.sulo.core.practice

import dev.ikrar.sulo.core.check.CheckCause
import dev.ikrar.sulo.core.mkpk.MkpkNotice
import dev.ikrar.sulo.core.mkpk.MkpkNoticeKind
import dev.ikrar.sulo.core.mkpk.runMkpkNotices
import dev.ikrar.sulo.core.mkpk.sipakamaseSummary
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.platform.HttpClient
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.sipakamase.ConnectionState
import dev.ikrar.sulo.core.sipakamase.Fragment
import dev.ikrar.sulo.core.sipakamase.ReadKind
import dev.ikrar.sulo.core.sipakamase.RefreshKind
import dev.ikrar.sulo.core.sipakamase.RefreshResult
import dev.ikrar.sulo.core.sipakamase.SIPAKAMASE_ORIGIN
import dev.ikrar.sulo.core.sipakamase.SIPAKAMASE_READ_PATHS
import dev.ikrar.sulo.core.sipakamase.SipakamaseCheck
import dev.ikrar.sulo.core.sipakamase.SipakamaseCheckKind
import dev.ikrar.sulo.core.sipakamase.SipakamaseModule
import dev.ikrar.sulo.core.sipakamase.SipakamaseReads
import dev.ikrar.sulo.core.sipakamase.cookieLife
import dev.ikrar.sulo.core.sipakamase.readConnection
import dev.ikrar.sulo.core.sipakamase.readSipakamaseData
import dev.ikrar.sulo.core.sipakamase.readSipakamaseSessionLog
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.NAMES
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.text
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient as JavaClient
import java.net.http.HttpRequest as JavaRequest
import java.net.http.HttpResponse as JavaResponse
import java.net.http.HttpTimeoutException
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** SIPAKAMASE's practice twin with a session of its own. The core still asks the campus address. */
private class CampusSite(private val account: String) : HttpClient {
    private val base = practiceAddress("SULO_UJI_SIPAKAMASE")
    private val client = JavaClient.newBuilder().followRedirects(JavaClient.Redirect.NEVER).version(JavaClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(10)).build()
    private var cookie = ""
    var asked = emptyList<String>()
        private set
    var setCookies = emptyList<String>()
        private set

    fun signIn(): CampusSite {
        val body = "username=$account&password=${URLEncoder.encode(setting("SULO_UJI_SANDI_KAMPUS_${account.uppercase()}"), Charsets.UTF_8)}"
        val answer = exchange("POST", "/login", body, Duration.ofSeconds(30))
        check(answer.statusCode() == 302) { "$account could not sign in (${answer.statusCode()})" }
        return this
    }

    private fun exchange(method: String, path: String, body: String?, timeout: Duration): JavaResponse<String> {
        val publisher = body?.let(JavaRequest.BodyPublishers::ofString) ?: JavaRequest.BodyPublishers.noBody()
        val request = JavaRequest.newBuilder(URI(base + path)).method(method, publisher).timeout(timeout).header("User-Agent", "Sulo/2.0.0 (uji inti)")
        if (body != null) request.header("Content-Type", "application/x-www-form-urlencoded")
        if (cookie.isNotEmpty()) request.header("Cookie", cookie)
        val answer = client.send(request.build(), JavaResponse.BodyHandlers.ofString())
        setCookies = answer.headers().allValues("set-cookie")
        setCookies.firstOrNull { it.startsWith("session=") }?.let { cookie = it.substringBefore(';') }
        return answer
    }

    override suspend fun send(request: HttpRequest): HttpReply = withContext(Dispatchers.IO) {
        require(request.url.startsWith("$SIPAKAMASE_ORIGIN/") && request.sendsCookies && !request.followsRedirects)
        val path = request.url.removePrefix(SIPAKAMASE_ORIGIN)
        asked = asked + path
        try {
            val got = exchange(request.method, path, null, Duration.ofMillis(request.timeoutMs.toLong()))
            HttpReply(HttpReplyKind.ANSWER, got.statusCode(), got.headers().map().mapValues { it.value.first() }, got.body())
        } catch (_: HttpTimeoutException) {
            HttpReply(HttpReplyKind.TIMEOUT)
        } catch (_: java.io.IOException) {
            HttpReply(HttpReplyKind.NETWORK_ERROR)
        }
    }
}

/** The site sees what the panel changed only after up to two seconds. */
private const val PANEL_MS = 2100L

/** The core on SIPAKAMASE's practice twin. Read by at most ten times a day per page there, so there are few tests. */
class PracticeSipakamaseTest {
    private class Student(account: String) {
        val site = CampusSite(account).signIn()
        val store = MemoryStore(mapOf("global:currentUser" to "5"))
        val clock = PracticeClock()
        private val turn = StoreTurn()
        private val reads = SipakamaseReads(Scheduler(site, store, clock, { 1.0 }), store, clock, turn)

        suspend fun connect() = SipakamaseModule(store, clock, turn).connect()

        /** Backoff after trouble is waited out. */
        suspend fun refresh(): RefreshResult {
            clock.ahead += 30 * 3600
            return reads.refresh().also { assertEquals(RefreshKind.DONE, it.kind) }
        }

        /** As the phone does it, [later] on. */
        suspend fun check(cause: CheckCause, later: Long): SipakamaseCheck {
            clock.ahead += later
            return reads.check(cause).also { println("${cause.name} ${it.kind} ${it.read}") }
        }

        suspend fun news() = readUser(store, 5, UserKeys.changes).map { it.change.kind to it.change.name }
        suspend fun noteCookie() = reads.noteCookie(assertNotNull(cookieLife(site.setCookies, clock.nowSeconds())))
        suspend fun data() = readSipakamaseData(store)
        suspend fun state() = readConnection(store).state
        suspend fun notices(): List<MkpkNotice> = mutableListOf<MkpkNotice>().also { told -> runMkpkNotices(store, turn, clock, emptyList(), NAMES) { told += it } }

        fun assertNothingSecret() {
            val stored = store.data.values.joinToString()
            for (secret in listOf("JEBAKAN", "77.77", "7777777", "session=", "88.5", "hx-get")) assertFalse(secret in stored, secret)
        }
    }

    private suspend fun connected(account: String) = Student(account).apply {
        connect()
        assertEquals(null, refresh().stoppedBy, account)
        assertNothingSecret()
        println("$account: ${data().parts.running?.size} ${data().parts.history?.size} ${data().parts.courses?.passed?.size} ${data().parts.claim?.passed?.size} ${data().parts.conversions?.size} ${state()}")
    }

    @Test
    fun aWholeActivity() = practice { admin, _ ->
        val student = connected("mahasiswa1")
        assertEquals(SIPAKAMASE_READ_PATHS, student.site.asked, "five pages, in order, nothing else")
        val summary = sipakamaseSummary(student.data(), readConnection(student.store))
        println("not in NEOSIA ${summary.notInNeosiaCredits}, open ${summary.openCredits}")
        assertTrue(assertNotNull(summary.notInNeosiaCredits) > 0 && assertNotNull(summary.openCredits) > 0)
        student.noteCookie()
        println("cookie ${readSipakamaseSessionLog(student.store).cookie}")

        val quiet = """{"reminders":{"quiet":{"enabled":false,"startMin":0,"endMin":1}}}"""
        student.store.set("global:prefs", quiet)
        assertEquals(emptyList(), student.notices())
        admin.press("sipakamase.tambah_kegiatan", "akun" to "mahasiswa1", "nama" to "Uji inti kampus", "basis" to "Kompetisi", "status" to "Terencana", "pendamping" to "0")
        Thread.sleep(PANEL_MS)
        val second = student.refresh()
        assertEquals(null, second.stoppedBy, "$second")
        val added = assertNotNull(student.data().parts.running).single { it.name == "Uji inti kampus" }
        assertEquals(false, added.hasCompanion)
        assertEquals(emptyList(), student.notices(), "a new one is the student's own doing")

        val all = admin.look("mkpk", "akun" to "mahasiswa1")
        val found = Regex("\"id\":\"?([0-9]+)\"?[^{}]*\"nama\":\"Uji inti kampus\"").find("$all")
        val id = assertNotNull(found, "the panel lists it").groupValues[1]
        admin.press("sipakamase.status", "akun" to "mahasiswa1", "id" to id, "status" to "Terlaksana")
        admin.press("sipakamase.nilai", "akun" to "mahasiswa1", "id" to id, "nilai" to "88.5", "sks" to "2")
        Thread.sleep(PANEL_MS)
        student.refresh()
        student.assertNothingSecret()
        val told = student.notices()
        println("told $told")
        assertEquals(listOf(MkpkNoticeKind.STATUS_CHANGED to "Uji inti kampus"), told.map { it.kind to it.name })
        assertEquals(emptyList(), student.notices())
    }

    @Test
    fun theScheduleOfThePhoneTellsWhatChanged() = practice { admin, _ ->
        val me = "akun" to "mahasiswa6"
        val name = "Uji jadwal kampus"
        val student = connected("mahasiswa6")
        assertEquals(SipakamaseCheckKind.FRESH, student.check(CheckCause.OPENED, 60).kind)
        admin.press("sipakamase.tambah_kegiatan", me, "nama" to name, "basis" to "Kompetisi", "status" to "Terencana", "pendamping" to "0")
        Thread.sleep(PANEL_MS)
        assertEquals(Fragment.entries.toList(), student.check(CheckCause.OPENED, 900).read, "a change brings the other four along")
        assertEquals(listOf(ChangeKind.ACTIVITY_NEW to name), student.news())
        assertEquals(listOf(Fragment.RUNNING), student.check(CheckCause.PULLED, 0).read)

        val id = assertNotNull(Regex("\"id\":\"?([0-9]+)\"?[^{}]*\"nama\":\"$name\"").find("${admin.look("mkpk", me)}"), "the panel lists it").groupValues[1]
        admin.press("sipakamase.pendamping", me, "id" to id, "keadaan" to "beri")
        admin.press("sipakamase.nilai", me, "id" to id, "nilai" to "88.5", "sks" to "2")
        Thread.sleep(PANEL_MS)
        student.check(CheckCause.OPENED, 900)
        assertEquals(setOf(ChangeKind.ACTIVITY_NEW, ChangeKind.ACTIVITY_COMPANION, ChangeKind.ACTIVITY_SCORED).map { it to name }.toSet(), student.news().toSet())
        assertEquals(3, student.news().size)
        student.check(CheckCause.OPENED, 900)
        assertEquals(3, student.news().size)
        student.assertNothingSecret()
    }

    @Test
    fun anEndedSessionAndTroubleLeaveTheDataAlone() = practice { admin, _ ->
        val student = connected("mahasiswa5")
        val before = student.data().parts
        for ((trouble, options) in listOf("error" to listOf("kode" to "500"), "bentuk" to listOf("bentuk" to "1"), "putus" to emptyList())) {
            admin.press("sipakamase.ganggu", "akun" to "mahasiswa5", "jenis" to trouble, *options.toTypedArray())
            Thread.sleep(PANEL_MS)
            val result = student.refresh()
            println("$trouble: ${result.pages} ${result.stoppedBy} ${student.state()}")
            assertTrue(result.stoppedBy == ReadKind.FAILED || result.stoppedBy == ReadKind.CHANGED, trouble)
            assertEquals(before, student.data().parts, trouble)
            admin.press("gangguan.matikan")
            Thread.sleep(PANEL_MS)
        }
        for (answer in listOf("302", "200")) {
            admin.press("sipakamase.setelan", "tanpa_sesi" to answer)
            admin.press("sipakamase.akhiri_sesi", "akun" to "mahasiswa5")
            Thread.sleep(PANEL_MS)
            assertEquals(ReadKind.LOGIN, student.refresh().stoppedBy, answer)
            assertEquals(ConnectionState.NEEDS_LOGIN, student.state())
            assertEquals(before, student.data().parts)
            student.site.signIn()
        }
        assertEquals(null, student.refresh().stoppedBy)
        assertEquals(2, readSipakamaseSessionLog(student.store).ends.size + 1, "the second end followed no good read")
    }

    @Test
    fun nothingAndALot() = practice { _, _ ->
        assertEquals(ConnectionState.RESTING, connected("mahasiswa3").state())
        val many = connected("mahasiswa4").data().parts
        assertTrue(assertNotNull(many.running).size + assertNotNull(many.history).size >= 40)
    }

    /**
     * The server marks a page that is not one of the five, parameters, two reads at once, and more than ten a day.
     * Only the last may show here: every run of these tests is another student who starts afresh. And "bentuk berubah",
     * the trouble another test here switches on.
     */
    @Test
    fun theServerSawNothingWrong() = practice { admin, _ ->
        connected("mahasiswa1")
        Thread.sleep(PANEL_MS)
        val rows = admin.look("jejak", "aplikasi" to "Sulo", "batas" to "2000")["baris"].jsonArray.filter { it["jalur"].text == "sipakamase" }
        assertTrue(rows.any { it["path"].text == SIPAKAMASE_READ_PATHS.last() }, "the reads are in the log")
        val marked = rows.filter { "tanda" in it.jsonObject && it["tanda"].text.isNotEmpty() }.flatMap { it["catatan"].text.split(", ") }
        println("${marked.size} marked of ${rows.size}")
        assertEquals(emptyList(), marked.filterNot { it.startsWith("bacaan ke-") || it == "bentuk berubah" })
    }
}
