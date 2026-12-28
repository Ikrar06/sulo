package dev.ikrar.sulo.core.practice

import dev.ikrar.sulo.core.calendar.BUNDLED_CALENDAR
import dev.ikrar.sulo.core.check.CheckCause
import dev.ikrar.sulo.core.check.CheckRound
import dev.ikrar.sulo.core.check.PhoneChecks
import dev.ikrar.sulo.core.check.PhoneSites
import dev.ikrar.sulo.core.check.RoundKind
import dev.ikrar.sulo.core.device.MemoryCookies
import dev.ikrar.sulo.core.device.PracticeAddresses
import dev.ikrar.sulo.core.device.SiteCookies
import dev.ikrar.sulo.core.device.SiteHttp
import dev.ikrar.sulo.core.grades.transcriptOf
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.model.SyncResult
import dev.ikrar.sulo.core.neosia.NEOSIA_READ_PATHS
import dev.ikrar.sulo.core.neosia.NeosiaCheck
import dev.ikrar.sulo.core.neosia.NeosiaCheckKind
import dev.ikrar.sulo.core.neosia.NeosiaEndpoint
import dev.ikrar.sulo.core.neosia.NeosiaModule
import dev.ikrar.sulo.core.neosia.NeosiaReads
import dev.ikrar.sulo.core.neosia.classMeetings
import dev.ikrar.sulo.core.neosia.readNeosiaWithGrades
import dev.ikrar.sulo.core.net.Domain
import dev.ikrar.sulo.core.net.Outgoing
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.platform.HttpClient
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.remote.PublicData
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.request.NativeLimits
import dev.ikrar.sulo.core.request.SikolaGate
import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.secret.SecretKeeper
import dev.ikrar.sulo.core.secret.SecretSlot
import dev.ikrar.sulo.core.signin.AutoSignIn
import dev.ikrar.sulo.core.signin.NeosiaClient
import dev.ikrar.sulo.core.signin.NeosiaReadKind
import dev.ikrar.sulo.core.signin.SignInKind
import dev.ikrar.sulo.core.signin.SignInSite
import dev.ikrar.sulo.core.signin.SignInState
import dev.ikrar.sulo.core.sipakamase.SIPAKAMASE_ORIGIN
import dev.ikrar.sulo.core.sipakamase.SipakamaseCheckKind
import dev.ikrar.sulo.core.sipakamase.SipakamaseModule
import dev.ikrar.sulo.core.sipakamase.SipakamaseReads
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.support.MemoryVault
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.sync.SikolaReads
import dev.ikrar.sulo.core.token.SikolaToken
import dev.ikrar.sulo.core.token.WebSession
import dev.ikrar.sulo.core.token.WebSessionHost
import dev.ikrar.sulo.core.token.WebSessionKind
import dev.ikrar.sulo.core.token.WebSessionNeed
import java.security.SecureRandom
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val API = "https://api.neosia.unhas.ac.id"

/** The panel's changes reach the campus sites after up to two seconds. */
private const val PANEL_MS = 2100L

/** All three practice sites behind one network, as on a phone. Cookies only for SIPAKAMASE; SIKOLA keeps its own. */
private class CampusNetwork(private val sikola: PracticeSession) : HttpClient {
    private val sites = mapOf(API to "SULO_UJI_NEOSIA_API", SIPAKAMASE_ORIGIN to "SULO_UJI_SIPAKAMASE").mapValues { practiceAddress(it.value) }
    private val addresses = object : PracticeAddresses {
        override fun outgoing(url: String): String = sites.entries.single { url.startsWith("${it.key}/") }.let { it.value + url.removePrefix(it.key) }
        override fun incoming(text: String): String = sites.entries.fold(text) { all, (campus, practice) -> all.replace(practice, campus) }
    }

    /** The network of the Android app itself. */
    private val phone = SiteHttp(SiteCookies(MemoryCookies()), sikola.shelf, "2.0.0", "uji inti", { null }, addresses)
    var asked = emptyList<String>()

    override suspend fun send(request: HttpRequest): HttpReply {
        asked = asked + "${request.method} ${request.url.substringBefore('?')}"
        // Sulo's public files are not on the practice server, and nothing real is asked.
        if (request.url == Limits.REMOTE_CONFIG_URL) return HttpReply(HttpReplyKind.ANSWER, 200, mapOf("content-type" to "application/json"), """{"enabled":true,"minIntervalMinutes":180}""")
        if (request.url == Limits.CALENDAR_URL) return HttpReply(HttpReplyKind.ANSWER, 404)
        require(!request.followsRedirects)
        if (request.url.startsWith("${Limits.SIKOLA_ORIGIN}/")) return sikola.send(request)
        if (request.url == "$API/oauth/token") return door(request)
        return phone.send(request)
    }

    /** Java on a computer gives no words with a 401 to what was sent this way. Android does. */
    private fun door(request: HttpRequest): HttpReply {
        val plain = java.net.http.HttpRequest.newBuilder(java.net.URI(addresses.outgoing(request.url)))
            .header("User-Agent", "Sulo/2.0.0 (uji inti)").header("Content-Type", request.contentType.orEmpty())
            .POST(java.net.http.HttpRequest.BodyPublishers.ofString(request.body.orEmpty())).build()
        val answer = java.net.http.HttpClient.newHttpClient().send(plain, java.net.http.HttpResponse.BodyHandlers.ofString())
        return HttpReply(HttpReplyKind.ANSWER, answer.statusCode(), body = answer.body())
    }
}

/** "Masuk otomatis" on the practice twins, with the trouble the panel can make. */
class PracticeSignInTest {
    private class Student(private val account: String) {
        private val session = PracticeSession(account)
        private val phone = Phone(session)
        val net = CampusNetwork(session)
        val store = phone.store
        val clock = phone.clock
        val vault = MemoryVault()
        val secrets = SecretKeeper(vault)
        val scheduler = Scheduler(net, store, clock, { 1.0 })
        private val gate = SikolaGate(scheduler, store, clock, phone, NativeLimits.gateSettings())
        val tokens = SikolaToken(gate, secrets, { ByteArray(it).also(SecureRandom()::nextBytes) }, session.site)
        val reads = SipakamaseReads(scheduler, store, clock, phone.turn)
        val auto = AutoSignIn(scheduler, tokens, reads, NeosiaClient("0", Secret("JEBAKANklien")), store, clock, secrets)
        val neosia = NeosiaReads(scheduler, auto, store, clock, phone.turn) { emptyList() }
        private val sikolaReads = SikolaReads(gate, store, clock, phone.turn, { 1.0 }, { "uji" }, settings = NativeLimits.gateSettings(), tokens = tokens)
        private val public = PublicData(scheduler, store, clock, { 0.0 }, BUNDLED_CALENDAR.toString(), phone.turn)
        val checks = PhoneChecks(PhoneSites(sikolaReads, neosia, reads, auto, public), store, clock, phone.turn, { true })
        val web = WebSession(tokens, object : WebSessionHost {
            override suspend fun onSessionOpened(sesskey: Secret) = session.use(sesskey.reveal())
            override suspend fun onSessionDiscarded() = session.dropCookies()
        })
        val campus = setting("SULO_UJI_SANDI_KAMPUS_${account.uppercase()}")
        val sikola = setting("SULO_UJI_SANDI_${account.uppercase()}")

        suspend fun connect() = apply {
            NeosiaModule(store, clock, phone.turn).connect()
            SipakamaseModule(store, clock, phone.turn).connect()
            store.set("global:session", """{"state":"EXPIRED","userId":null,"checkedAt":1,"expiredAt":1}""")
        }

        suspend fun turnOn(site: SignInSite, password: String) = auto.turnOn(site, account, Secret(password)).also { println("$site ${it.kind} ${it.why.orEmpty()}") }.kind
        suspend fun renew(site: SignInSite) = auto.renewEnded()[site]?.also { println("again $site ${it.kind} ${it.why.orEmpty()}") }?.kind
        suspend fun read() = auto.readNeosia { token ->
            scheduler.request(Domain.NEOSIA, Outgoing(NeosiaEndpoint.SEMESTERS.url, "GET", trigger = "uji", accept = "application/json", bearer = token)).reply
        }.also { println("read ${it.kind} ${it.reply?.status}") }
        fun knocks(path: String) = net.asked.count { it == "POST $path" }

        fun assertNothingSecret(vararg more: String) {
            val words = listOf("JEBAKAN", campus, sikola) + more + vault.data.values.mapNotNull { Regex("\"token\":\"([^\"]+)").find(it.reveal())?.groupValues?.get(1) }
            for (word in words) assertFalse(word in "${store.data} ${net.asked} ${vault.data}", "a secret outside the vault")
        }
    }

    /** The one entrance on all three sites: sessions end, Sulo signs in again, two weeks pass, and Sulo is back. */
    @Test
    fun theWholePhone() = practice(account = "mahasiswa6") { admin, _ ->
        val student = Student("mahasiswa6").connect()
        assertEquals(SignInKind.SIGNED_IN, student.turnOn(SignInSite.SIKOLA, student.sikola))
        student.store.set("global:currentUser", "${assertNotNull(student.tokens.keys()).user}")
        assertEquals(SignInKind.SIGNED_IN, student.turnOn(SignInSite.NEOSIA, student.campus))
        assertEquals(SignInKind.SIGNED_IN, student.turnOn(SignInSite.SIPAKAMASE, student.campus))
        val doors = listOf("$API/oauth/token", "$SIPAKAMASE_ORIGIN/login", "${Limits.SIKOLA_ORIGIN}/login/token.php")
        suspend fun check(cause: CheckCause): CheckRound = student.checks.check(cause).also {
            println("$cause ${it.kind} ${it.hold} ${it.sikola?.status} ${it.neosia?.kind} ${it.sipakamase?.kind} doors ${doors.map(student::knocks)}")
        }
        student.checks.opened()
        val first = check(CheckCause.OPENED)
        assertEquals(listOf<Any?>(SyncResult.OK, NeosiaCheckKind.READ, SipakamaseCheckKind.READ), listOf(first.sikola?.status, first.neosia?.kind, first.sipakamase?.kind))
        assertEquals(listOf(1, 1, 1), doors.map(student::knocks))

        admin.press("neosia.akhiri_sesi", "akun" to "mahasiswa6")
        admin.press("sipakamase.akhiri_sesi", "akun" to "mahasiswa6")
        Thread.sleep(PANEL_MS)
        student.clock.ahead += 25 * 3600
        val again = check(CheckCause.BACKGROUND)
        assertEquals(listOf<Any?>(SyncResult.OK, NeosiaCheckKind.READ, SipakamaseCheckKind.READ), listOf(again.sikola?.status, again.neosia?.kind, again.sipakamase?.kind))
        assertEquals(listOf(2, 2, 1), doors.map(student::knocks), "once each, and only where the session was over")

        student.clock.ahead += 14 * 86_400
        val before = student.net.asked.size
        assertEquals(RoundKind.PAUSED to true, check(CheckCause.BACKGROUND).run { kind to isPauseNews })
        assertEquals(RoundKind.PAUSED to false, check(CheckCause.BACKGROUND).run { kind to isPauseNews })
        assertEquals(before, student.net.asked.size, "nothing was asked")
        student.checks.opened()
        val back = check(CheckCause.OPENED)
        assertEquals(listOf<Any?>(SyncResult.OK, NeosiaCheckKind.READ, SipakamaseCheckKind.READ), listOf(back.sikola?.status, back.neosia?.kind, back.sipakamase?.kind))
        student.assertNothingSecret()
    }

    @Test
    fun neosia() = practice { admin, _ ->
        val student = Student("mahasiswa1").connect()
        assertEquals(SignInKind.REFUSED, student.turnOn(SignInSite.NEOSIA, "bukan ini"))
        assertTrue(student.vault.data.isEmpty())
        assertEquals(SignInKind.SIGNED_IN, student.turnOn(SignInSite.NEOSIA, student.campus))
        assertEquals(200, student.read().reply?.status)

        admin.press("neosia.akhiri_sesi", "akun" to "mahasiswa1")
        Thread.sleep(PANEL_MS)
        val door = "$API/oauth/token"
        assertEquals(200, student.read().reply?.status)
        assertEquals(3, student.knocks(door), "once more, by itself")

        val kept = student.vault.data.mapValues { it.value.reveal() }
        admin.press("neosia.akhiri_sesi", "akun" to "mahasiswa1")
        admin.press("neosia.galat_500", "bagian" to "masuk")
        Thread.sleep(PANEL_MS)
        assertEquals(NeosiaReadKind.NOT_REACHED, student.read().kind)
        assertEquals(kept, student.vault.data.mapValues { it.value.reveal() }, "a broken door deletes nothing")
        admin.press("gangguan.matikan")
        Thread.sleep(PANEL_MS)
        student.clock.ahead += 86_400
        assertEquals(200, student.read().reply?.status)

        admin.press("neosia.tetap_401", "keadaan" to "nyala")
        Thread.sleep(PANEL_MS)
        val before = student.knocks(door)
        repeat(3) { assertEquals(NeosiaReadKind.CLOSED, student.read().kind) }
        assertEquals(before + 1, student.knocks(door), "it does not go round in circles")
        admin.press("neosia.tetap_401", "keadaan" to "mati")
        Thread.sleep(PANEL_MS)
        student.clock.ahead += 6 * 3600
        assertEquals(200, student.read().reply?.status)
        student.assertNothingSecret()
    }

    @Test
    fun whatNeosiaChangesBecomesNews() = practice { admin, _ ->
        // The one whose class still runs when the server was left at the end of a semester.
        val student = Student("mahasiswa6").connect()
        assertEquals(NeosiaCheckKind.OFF, student.neosia.check(CheckCause.PULLED).kind)
        assertEquals(SignInKind.SIGNED_IN, student.turnOn(SignInSite.NEOSIA, student.campus))
        student.store.set("global:currentUser", "5")
        val me = "akun" to "mahasiswa6"
        suspend fun pull(): NeosiaCheck {
            Thread.sleep(PANEL_MS)
            student.clock.ahead += 120
            return student.neosia.check(CheckCause.PULLED).also { println("pull ${it.kind} ${it.read.map { end -> end.id }} news ${it.news}") }
        }
        suspend fun kinds() = readUser(student.store, 5, UserKeys.changes).map { it.change.kind }

        admin.press("neosia.krs_status", me, "keadaan" to "belum")
        val first = pull()
        assertEquals(listOf(NeosiaCheckKind.READ, 4, 0), listOf(first.kind, first.read.size, first.news))
        val data = readNeosiaWithGrades(student.store)
        assertTrue(data.changedShape.isEmpty(), "${data.changedShape}")
        assertTrue(classMeetings(data).isNotEmpty())
        assertTrue(transcriptOf(data).isNotEmpty())

        admin.press("neosia.nilai_akhir", me, "huruf" to "B+")
        assertEquals(1, pull().news)
        admin.press("neosia.pindah_kelas", me, "apa" to "ruang", "ruang" to "UJI 9")
        assertEquals(1, pull().news)
        admin.press("neosia.krs_status", me, "keadaan" to "disetujui")
        assertEquals(1, pull().news)
        assertEquals(0, pull().news, "nothing new, nothing told")
        assertEquals(listOf(ChangeKind.KRS_APPROVED, ChangeKind.SCHEDULE_CHANGED, ChangeKind.NEOSIA_GRADE), kinds())

        val kept = readNeosiaWithGrades(student.store).snapshots.mapValues { it.value.data }
        for (trouble in listOf(arrayOf("jenis" to "bentuk", "bentuk" to "1"), arrayOf("jenis" to "potong"), arrayOf("jenis" to "putus"), arrayOf("jenis" to "error", "kode" to "503"))) {
            admin.press("neosia.ganggu", *trouble)
            pull()
            admin.press("gangguan.matikan")
            student.clock.ahead += 86_400
            assertEquals(kept, readNeosiaWithGrades(student.store).snapshots.mapValues { it.value.data }, trouble.first().second)
        }
        assertEquals(NeosiaCheckKind.READ, pull().kind)
        assertEquals(3, kinds().size)
        val never = student.net.asked.filter { it.startsWith("GET $API") }.toSet() - NEOSIA_READ_PATHS.map { "GET $API$it" }.toSet()
        assertEquals(emptySet(), never)
        student.assertNothingSecret()
    }

    @Test
    fun aChangedPasswordStopsBothSites() = practice { admin, _ ->
        val student = Student("mahasiswa5").connect()
        assertEquals(SignInKind.SIGNED_IN, student.turnOn(SignInSite.NEOSIA, student.campus))
        assertEquals(SignInKind.SIGNED_IN, student.auto.turnOnWithNeosia().kind)
        val changed = admin.press("neosia.ganti_password", "akun" to "mahasiswa5")["data"]["sandi"].text
        try {
            admin.press("neosia.akhiri_sesi", "akun" to "mahasiswa5")
            admin.press("sipakamase.akhiri_sesi", "akun" to "mahasiswa5")
            Thread.sleep(PANEL_MS)
            assertEquals(NeosiaReadKind.CLOSED, student.read().kind)
            assertEquals(SignInState.REFUSED, student.auto.state(SignInSite.NEOSIA))
            assertEquals(SignInState.WAITS_FOR_NEOSIA, student.auto.state(SignInSite.SIPAKAMASE))
            assertTrue(student.vault.data.values.none { student.campus in it.reveal() })
            student.clock.ahead += 600
            student.reads.refresh()
            val asked = student.net.asked.size
            assertEquals(null, student.renew(SignInSite.SIPAKAMASE))
            assertEquals(NeosiaReadKind.CLOSED, student.read().kind)
            assertEquals(asked, student.net.asked.size, "nothing is tried again")

            assertEquals(SignInKind.SIGNED_IN, student.turnOn(SignInSite.NEOSIA, changed))
            assertEquals(SignInKind.SIGNED_IN, student.renew(SignInSite.SIPAKAMASE), "filled in once for both")
            student.assertNothingSecret(changed)
        } finally {
            admin.press("neosia.ganti_password", "akun" to "mahasiswa5", "jadi" to "semula")
        }
    }

    @Test
    fun sipakamase() = practice { admin, _ ->
        val student = Student("mahasiswa6").connect()
        assertEquals(SignInKind.REFUSED, student.turnOn(SignInSite.SIPAKAMASE, "bukan ini"))
        assertEquals(SignInKind.SIGNED_IN, student.turnOn(SignInSite.SIPAKAMASE, student.campus))
        assertEquals(null, student.renew(SignInSite.SIPAKAMASE), "a live session is left alone")
        for (answer in listOf("302", "200")) {
            admin.press("sipakamase.setelan", "tanpa_sesi" to answer)
            admin.press("sipakamase.akhiri_sesi", "akun" to "mahasiswa6")
            Thread.sleep(PANEL_MS)
            student.clock.ahead += 86_400
            student.reads.refresh()
            assertEquals(SignInKind.SIGNED_IN, student.renew(SignInSite.SIPAKAMASE), answer)
        }
        assertFalse(student.net.asked.any { "/home" in it }, "the redirect is not followed")
        student.assertNothingSecret()
    }

    @Test
    fun sikola() = practice { admin, _ ->
        val student = Student("mahasiswa6").connect()
        assertEquals(SignInKind.REFUSED, student.turnOn(SignInSite.SIKOLA, "bukan ini"))
        assertEquals(SignInKind.SIGNED_IN, student.turnOn(SignInSite.SIKOLA, student.sikola))
        val user = student.vault.data.getValue(SecretSlot.SIKOLA_TOKEN).reveal().substringBefore(':')
        student.store.set("global:currentUser", user)
        assertEquals(null, student.renew(SignInSite.SIKOLA), "the token still reads")

        admin.press("sesi.jeda_kunci", "detik" to "10")
        admin.press("sesi.habiskan_keduanya", "akun" to "mahasiswa6")
        val opened = student.auto.openWebSession(student.web, WebSessionNeed.ATTENDANCE)
        println("web session ${opened.kind} ${opened.why.orEmpty()}")
        assertEquals(WebSessionKind.OPENED, opened.kind, opened.why)
        assertEquals(3, student.knocks("${Limits.SIKOLA_ORIGIN}/login/token.php"))
        student.assertNothingSecret()
    }
}
