package dev.ikrar.sulo.core.check

import dev.ikrar.sulo.core.model.SessionState
import dev.ikrar.sulo.core.neosia.NeosiaModule
import dev.ikrar.sulo.core.neosia.NeosiaReads
import dev.ikrar.sulo.core.net.parseForm
import dev.ikrar.sulo.core.net.valueOf
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.calendar.BUNDLED_CALENDAR
import dev.ikrar.sulo.core.remote.PublicData
import dev.ikrar.sulo.core.remote.SkyPictures
import dev.ikrar.sulo.core.remote.SkySurface
import dev.ikrar.sulo.core.request.readSession
import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.signin.AutoSignIn
import dev.ikrar.sulo.core.signin.NAME
import dev.ikrar.sulo.core.signin.NEOSIA_DOOR
import dev.ikrar.sulo.core.signin.NeosiaClient
import dev.ikrar.sulo.core.signin.RIGHT
import dev.ikrar.sulo.core.signin.SIKOLA_DOOR
import dev.ikrar.sulo.core.signin.SIPAKAMASE_DOOR
import dev.ikrar.sulo.core.signin.SignInSite
import dev.ikrar.sulo.core.signin.html
import dev.ikrar.sulo.core.signin.json
import dev.ikrar.sulo.core.signin.redirect
import dev.ikrar.sulo.core.sipakamase.ConnectionState
import dev.ikrar.sulo.core.sipakamase.Fragment
import dev.ikrar.sulo.core.sipakamase.SipakamaseModule
import dev.ikrar.sulo.core.sipakamase.SipakamaseReads
import dev.ikrar.sulo.core.sipakamase.readConnection
import dev.ikrar.sulo.core.support.MemoryShelf
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.time.localParts
import dev.ikrar.sulo.core.token.PRIVATE
import kotlinx.coroutines.Dispatchers

const val PHONE_HOUR = 3_600L
const val PHONE_DAY = 24 * PHONE_HOUR
private val FORM = html("<form><input name=username><input type=password name=password></form>")

/** A phone with all three sites, whose sessions end by the clock as the real ones do. */
class PhoneWorld {
    val campus = CheckWorld()
    val sikola = campus.sikola
    val store = sikola.store
    val clock = sikola.clock
    private val turn = campus.turn
    private val pages = coreVectors("sipakamase").getValue("bases")

    /** How long each lasts. A web session counts from the last request that touched it, a token from its birth. */
    var tokenLife = 84 * PHONE_DAY
    var webLife = 8 * PHONE_HOUR
    var sipakamaseLife = 5 * PHONE_HOUR
    private var tokenAt = clock.now
    private var webAt = clock.now
    private var sipakamaseAt: Long? = clock.now
    private var tokens = 0
    private var neosiaToken: String? = null
    private var neosiaAt = 0L

    var config = """{"enabled":true,"minIntervalMinutes":180}"""
    var isWatching = true

    /** Something between the phone and every site. */
    var trouble: (HttpRequest) -> HttpReply? = { null }

    val sipakamase = SipakamaseReads(sikola.scheduler, store, clock, turn)
    val signIn = AutoSignIn(sikola.scheduler, sikola.tokens, sipakamase, NeosiaClient("2", Secret("JEBAKANklien")), store, clock, sikola.secrets, Dispatchers.Unconfined)
    val neosia = NeosiaReads(sikola.scheduler, signIn, store, clock, turn) { emptyList() }
    private val public = PublicData(sikola.scheduler, store, clock, { 0.0 }, BUNDLED_CALENDAR.toString(), turn)
    val shelf = MemoryShelf()
    private val skies = SkyPictures(sikola.scheduler, store, clock, shelf, setOf(SkySurface.PAGE))
    val checks = PhoneChecks(PhoneSites(campus.reads, neosia, sipakamase, signIn, public, skies), store, clock, turn, { isWatching }, installedCode = 200)

    init {
        sikola.broken = ::between
    }

    private fun between(request: HttpRequest): HttpReply? {
        if (sikola.token != null && clock.now - tokenAt >= tokenLife) sikola.token = null
        if (clock.now - webAt >= webLife) sikola.webAlive = false
        trouble(request)?.let { return it }
        val url = request.url
        return when {
            url.startsWith("https://ikrar06.github.io/") -> if (url.endsWith("config.json")) json(config) else json("{}", 404)
            url == NEOSIA_DOOR -> json("""{"token_type":"Bearer","expires_in":432000,"access_token":"JEBAKANneosia.token-${++tokens}"}""").also {
                neosiaToken = "JEBAKANneosia.token-$tokens"
                neosiaAt = clock.now
            }
            url.startsWith("https://api.neosia.unhas.ac.id/") ->
                if (request.bearer?.reveal() == neosiaToken && clock.now - neosiaAt < 5 * PHONE_DAY) json("{}") else json("{}", 401)
            url == SIPAKAMASE_DOOR -> redirect("/home/").also { sipakamaseAt = clock.now }
            url.startsWith("https://sipakamase.unhas.ac.id/") -> sipakamasePage(url)
            url == SIKOLA_DOOR -> json("""{"token":"${newToken()}","privatetoken":"$PRIVATE"}""")
            else -> {
                if ("/launch.php" in url && sikola.webAlive && sikola.token == null) newToken()
                if (request.sendsCookies && sikola.webAlive && "nosessionupdate" !in url) webAt = clock.now
                null
            }
        }
    }

    private fun newToken(): String = "JEBAKANtoken%020d".format(++tokens).also {
        sikola.token = it
        tokenAt = clock.now
    }

    private fun sipakamasePage(url: String): HttpReply {
        val last = sipakamaseAt
        if (last == null || clock.now - last >= sipakamaseLife) return redirect("/login?next=x").also { sipakamaseAt = null }
        sipakamaseAt = clock.now
        return html(pages[Fragment.entries.single { it.url == url }.name.lowercase()].text)
    }

    /** The student signs in on SIPAKAMASE's own page. */
    suspend fun signInToSipakamase() {
        sipakamaseAt = clock.now
        sipakamase.refresh()
    }

    suspend fun start(vararg automatic: SignInSite) {
        sikola.startWeb()
        webAt = clock.now
        sikola.tokens.obtain()
        NeosiaModule(store, clock, turn).connect()
        SipakamaseModule(store, clock, turn).connect()
        signInToSipakamase()
        for (site in automatic) signIn.turnOn(site, NAME, Secret(RIGHT))
        checks.opened()
        checks.check(CheckCause.OPENED)
        sikola.sent.clear()
    }

    /** What the student would be asked to do now. */
    suspend fun asksFor(): Set<SignInSite> = buildSet {
        if (readSession(store).state == SessionState.EXPIRED && !sikola.tokens.hasToken()) add(SignInSite.SIKOLA)
        if (readConnection(store).state == ConnectionState.NEEDS_LOGIN) add(SignInSite.SIPAKAMASE)
    }

    /** [seconds] with the phone in a pocket on mobile data; the rounds that ran. */
    suspend fun background(seconds: Long): List<CheckRound> {
        val until = clock.now + seconds
        val rounds = mutableListOf<CheckRound>()
        while (true) {
            val phone = PhoneState(isOpen = false, isOnline = true, isUnmetered = false, isCharging = false, isSavingPower = false, batteryPercent = 60, minuteOfDay = localParts(clock.now, clock.timeZone()).minuteOfDay)
            val next = clock.now + checkNotNull(nextCheckSeconds(phone))
            if (next > until) break
            clock.now = next
            rounds += checks.check(CheckCause.BACKGROUND)
        }
        clock.now = until
        return rounds
    }

    suspend fun open(): CheckRound {
        checks.opened()
        return checks.check(CheckCause.OPENED)
    }

    fun knocks(door: String): Int = sikola.sent.count { it.url == door }
}

fun HttpRequest.formValue(name: String): String? = parseForm(body.orEmpty()).valueOf(name)
