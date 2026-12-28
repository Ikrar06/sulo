package dev.ikrar.sulo.core.check

import dev.ikrar.sulo.core.model.SyncResult
import dev.ikrar.sulo.core.neosia.NeosiaCheckKind
import dev.ikrar.sulo.core.signin.LOST
import dev.ikrar.sulo.core.signin.NEOSIA_DOOR
import dev.ikrar.sulo.core.signin.SIKOLA_DOOR
import dev.ikrar.sulo.core.signin.SIPAKAMASE_DOOR
import dev.ikrar.sulo.core.signin.SignInSite
import dev.ikrar.sulo.core.signin.SignInState
import dev.ikrar.sulo.core.signin.html
import dev.ikrar.sulo.core.signin.redirect
import dev.ikrar.sulo.core.sipakamase.ConnectionState
import dev.ikrar.sulo.core.sipakamase.SipakamaseCheckKind
import dev.ikrar.sulo.core.sipakamase.readConnection
import dev.ikrar.sulo.core.sipakamase.readSipakamaseSessionLog
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.watch.HoldReason
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

private val ALL_SITES = SignInSite.entries.toTypedArray()

class PhoneChecksTest {
    private val world = PhoneWorld()
    private val checks = world.checks
    private val sent get() = world.sikola.sent

    @Test
    fun onlyWhatIsAllowedRunsInTheBackground() = runBlocking<Unit> {
        world.start(*ALL_SITES)
        world.clock.now += PHONE_HOUR
        world.isWatching = false
        assertEquals(RoundKind.NOT_WATCHING, checks.check(CheckCause.BACKGROUND).kind)
        assertEquals(0, sent.size)
        assertEquals(RoundKind.CHECKED, checks.check(CheckCause.ONLINE_AGAIN).kind, "Sulo is on the screen")
        world.isWatching = true
        for ((config, reason) in listOf(
            """{"minIntervalMinutes":180,"enabled":false}""" to HoldReason.GLOBAL_OFF,
            """{"minIntervalMinutes":180,"enabled":true,"mobile":{"backgroundKeepAlive":{"enabled":false}}}""" to HoldReason.KEEPALIVE_OFF,
        )) {
            world.config = config
            world.clock.now += 6 * PHONE_HOUR
            sent.clear()
            val round = checks.check(CheckCause.BACKGROUND)
            assertEquals(RoundKind.HELD to reason, round.kind to round.hold)
            assertEquals(listOf("config.json"), sent.map { it.url.substringAfterLast('/') }, "only the config, to notice that it is allowed again")
        }
        world.config = """{"minIntervalMinutes":180,"enabled":true}"""
        world.clock.now += 6 * PHONE_HOUR
        assertEquals(RoundKind.CHECKED, checks.check(CheckCause.BACKGROUND).kind)
    }

    @Test
    fun aConfigThatCannotBeReadForThreeDaysIsNoPermission() = runBlocking<Unit> {
        world.start()
        world.trouble = { if ("github.io" in it.url) LOST else null }
        assertTrue(world.background(3 * PHONE_DAY - PHONE_HOUR).all { it.kind == RoundKind.CHECKED })
        world.clock.now += PHONE_HOUR
        assertEquals(HoldReason.STALE_CONFIG, checks.check(CheckCause.BACKGROUND).hold)
    }

    @Test
    fun twoWeeksWithoutSuloStopEverythingWithOneNotification() = runBlocking<Unit> {
        world.start(*ALL_SITES)
        val before = world.background(14 * PHONE_DAY - 60)
        assertTrue(before.all { it.kind == RoundKind.CHECKED })
        sent.clear()
        val after = world.background(6 * PHONE_DAY)
        assertTrue(after.isNotEmpty() && after.all { it.kind == RoundKind.PAUSED })
        assertEquals(listOf(true), after.map { it.isPauseNews }.filter { it }, "one notification")
        assertEquals(0, sent.size, "nothing is asked, not even the config, and nobody is signed in")

        val lastOpened = world.clock.now - 20 * PHONE_DAY
        assertEquals(lastOpened + 60, checks.opened())
        val back = checks.check(CheckCause.OPENED)
        assertEquals(SyncResult.OK, back.sikola?.status)
        assertEquals(SipakamaseCheckKind.READ, back.sipakamase?.kind, "signed in again without a tap")
        assertEquals(RoundKind.CHECKED, checks.check(CheckCause.BACKGROUND).kind)
    }

    @Test
    fun anotherSkyIsFetchedOnlyWhenSuloIsOpened() = runBlocking<Unit> {
        fun file(letter: String) = """{"size":20,"sha256":"${letter.repeat(64)}"}"""
        world.config = """{"minIntervalMinutes":180,"enabled":true,"themes":[{"id":"baru","start":"2020-01-01","pictures":{"hari-terang":${file("a")},"hari-gelap":${file("b")}}}]}"""
        world.start()
        world.background(PHONE_DAY)
        assertEquals(0, sent.count { it.url.endsWith(".webp") })
        world.open()
        assertEquals(2, sent.count { it.url.endsWith(".webp") })
    }

    /** Neither the token nor the web session is left, and Sulo only learns it from the answer. */
    @Test
    fun whatTurnsOutToBeOverIsReadInTheSameRound() = runBlocking<Unit> {
        world.start(*ALL_SITES)
        world.clock.now += PHONE_HOUR
        world.sikola.token = null
        world.sikola.webAlive = false
        assertEquals(SyncResult.OK, checks.check(CheckCause.BACKGROUND).sikola?.status)
    }

    /** Also when the app goes straight to the check. */
    @Test
    fun aCheckOnTheScreenCountsAsOpening() = runBlocking<Unit> {
        world.start()
        world.background(15 * PHONE_DAY)
        assertEquals(RoundKind.PAUSED, checks.check(CheckCause.BACKGROUND).kind)
        assertEquals(RoundKind.CHECKED, checks.check(CheckCause.OPENED).kind)
        world.clock.now += PHONE_HOUR
        assertEquals(RoundKind.CHECKED, checks.check(CheckCause.BACKGROUND).kind)
    }

    @Test
    fun aPauseOf120EndsOnOpening() = runBlocking<Unit> {
        world.start()
        world.sipakamase.pauseAfterIdle()
        assertEquals(ConnectionState.PAUSED_IDLE, readConnection(world.store).state)
        world.clock.now += PHONE_HOUR
        assertEquals(SipakamaseCheckKind.READ, world.open().sipakamase?.kind)
        assertEquals(ConnectionState.LIVE, readConnection(world.store).state)
    }

    /** The sites stand alone: one in trouble does not cost the others their check. */
    @Test
    fun troubleAtOneLeavesTheOthers() = runBlocking<Unit> {
        world.start(*ALL_SITES)
        // The last time SIPAKAMASE's session has ended meanwhile; signing in reads its page already.
        for ((host, isOk) in listOf<Pair<String, (CheckRound) -> Boolean>>(
            "sikola-v2" to { it.sipakamase?.kind == SipakamaseCheckKind.READ && it.neosia?.kind != NeosiaCheckKind.NOT_REACHED },
            "sipakamase" to { it.sikola?.status == SyncResult.OK },
            "neosia" to { it.sikola?.status == SyncResult.OK && it.sipakamase?.kind == SipakamaseCheckKind.FRESH },
        )) {
            world.trouble = { if (host in it.url) html("rusak", 500) else null }
            world.clock.now += 5 * PHONE_HOUR - 60
            assertTrue(isOk(checks.check(CheckCause.BACKGROUND)), host)
        }
    }
}

/** Ninety days by a made-up clock. What a session's end costs the student is counted, whatever its cause. */
class NinetyDaysTest {
    private val world = PhoneWorld()
    private val sent get() = world.sikola.sent

    /** How often the student is asked to sign in, per site; they do so at once. */
    private suspend fun live(days: Int, openEvery: Int, hasBackground: Boolean = true, onDay: (Int) -> Unit = {}): Map<SignInSite, Int> {
        val asks = mutableMapOf<SignInSite, Int>()
        for (day in 1..days) {
            onDay(day)
            if (hasBackground) world.background(PHONE_DAY) else world.clock.now += PHONE_DAY
            if (day % openEvery != 0) continue
            world.open()
            for (site in world.asksFor()) {
                asks[site] = (asks[site] ?: 0) + 1
                if (site == SignInSite.SIPAKAMASE) world.signInToSipakamase() else world.start()
            }
        }
        world.sikola.assertNothingLeaked()
        return asks
    }

    @Test
    fun openedEveryDayWithAutomaticSignIn() = runBlocking<Unit> {
        world.start(*ALL_SITES)
        assertEquals(emptyMap(), live(90, openEvery = 1))
        assertEquals(listOf(22, 0, 1), listOf(NEOSIA_DOOR, SIPAKAMASE_DOOR, SIKOLA_DOOR).map(world::knocks), "NEOSIA every four days, SIKOLA once its token ended")
    }

    @Test
    fun openedEveryDayWithoutIt() = runBlocking<Unit> {
        world.start()
        assertEquals(mapOf(SignInSite.SIKOLA to 1), live(90, openEvery = 1), "the token lives twelve weeks; SIPAKAMASE is kept alive by the checks")
        assertEquals(0, world.knocks(NEOSIA_DOOR) + world.knocks(SIPAKAMASE_DOOR) + world.knocks(SIKOLA_DOOR))
        assertTrue(sent.none { "neosia" in it.url })
    }

    @Test
    fun openedEveryFourDays() = runBlocking<Unit> {
        world.start(*ALL_SITES)
        assertEquals(emptyMap(), live(90, openEvery = 4))
    }

    @Test
    fun openedEveryTwentyDays() = runBlocking<Unit> {
        world.start(*ALL_SITES)
        assertEquals(emptyMap(), live(80, openEvery = 20))
        assertEquals(4, world.knocks(SIPAKAMASE_DOOR), "once for each pause")
    }

    /** iOS gave Sulo no turn at all: every opening does the work. */
    @Test
    fun anIphoneThatIsNeverWokenUp() = runBlocking<Unit> {
        world.start(*ALL_SITES)
        assertEquals(emptyMap(), live(90, openEvery = 1, hasBackground = false))
        assertEquals(90, world.knocks(SIPAKAMASE_DOOR), "five hours do not last a night")
    }

    @Test
    fun aLongSessionNeedsNoSigningInOnAnIphone() = runBlocking<Unit> {
        world.sipakamaseLife = 31 * PHONE_DAY
        world.start()
        assertEquals(mapOf(SignInSite.SIKOLA to 1), live(90, openEvery = 1, hasBackground = false))
    }

    /** The token ends while the web session still lives: a new one comes without anybody noticing. */
    @Test
    fun aLivingWebSessionBringsTheNextToken() = runBlocking<Unit> {
        world.webLife = 365 * PHONE_DAY
        world.start()
        assertEquals(emptyMap(), live(90, openEvery = 1))
        assertEquals(0, world.knocks(SIKOLA_DOOR))
        assertEquals(1, sent.count { "/launch.php" in it.url })
    }

    @Test
    fun aSessionThatGetsShorterIsLearnedFromOneFailure() = runBlocking<Unit> {
        world.sipakamaseLife = 24 * PHONE_HOUR
        world.start()
        val asks = live(29, openEvery = 1) { day -> if (day == 10) world.sipakamaseLife = 2 * PHONE_HOUR }
        assertEquals(mapOf(SignInSite.SIPAKAMASE to 1), asks)
        assertEquals(1, readSipakamaseSessionLog(world.store).ends.size)
    }

    /** No connection, servers in trouble, and the campus Wi-Fi's own sign-in page in place of every site. */
    @Test
    fun troubleNeverEndsASession() = runBlocking<Unit> {
        world.sipakamaseLife = 10 * PHONE_DAY
        world.webLife = 10 * PHONE_DAY
        world.start(*ALL_SITES)
        val tasks = readUser(world.store, 7, UserKeys.courses)
        for (answer in listOf(LOST, html("rusak", 500), html("rusak", 503), html("<form>Wi-Fi kampus <input type=password></form>"), redirect("http://10.10.10.1/login"))) {
            world.trouble = { if ("github.io" in it.url) null else answer }
            world.background(PHONE_DAY)
            world.trouble = { null }
            world.background(6 * PHONE_HOUR)
            world.clock.now += 5 * 60
            val round = world.open()
            assertEquals(SyncResult.OK, round.sikola?.status, "$answer")
            assertEquals(emptySet(), world.asksFor(), "$answer")
            for (site in SignInSite.entries) assertEquals(SignInState.ON, world.signIn.state(site), "$site $answer")
            assertTrue(world.sikola.tokens.hasToken(), "$answer")
        }
        assertEquals(tasks, readUser(world.store, 7, UserKeys.courses))
    }

    @Test
    fun nothingIsAskedOnceTheStudentIsGone() = runBlocking<Unit> {
        world.start(*ALL_SITES)
        for (site in SignInSite.entries) world.signIn.turnOff(site)
        world.sikola.secrets.forgetAll { }
        for (key in world.store.data.keys.toList()) if (key != "global:lastOpenedAt") world.store.remove(listOf(key))
        sent.clear()
        assertTrue(world.background(2 * PHONE_DAY).all { it.kind == RoundKind.NO_ACCOUNT })
        assertEquals(0, sent.size)
    }
}
