package dev.ikrar.sulo.core.signin

import dev.ikrar.sulo.core.account.useNewAccount
import dev.ikrar.sulo.core.model.RequestSource
import dev.ikrar.sulo.core.net.Domain
import dev.ikrar.sulo.core.net.Outgoing
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.HttpRequest
import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.secret.SecretSlot
import dev.ikrar.sulo.core.sipakamase.ConnectionState
import dev.ikrar.sulo.core.sipakamase.readConnection
import dev.ikrar.sulo.core.sipakamase.readSipakamaseData
import dev.ikrar.sulo.core.token.WebSessionKind
import dev.ikrar.sulo.core.token.WebSessionNeed
import dev.ikrar.sulo.core.support.MemoryShelf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking

private const val HOUR = 3_600L
private const val DAY = 24 * HOUR
private val SITES = SignInSite.entries

private fun inWorld(test: suspend SignInWorld.() -> Unit) = runBlocking<Unit> {
    val world = SignInWorld()
    world.connectAll()
    world.test()
    world.assertNothingLeaked()
}

class AutoSignInTest {
    @Test
    fun withoutItNothingIsEverAsked() = inWorld {
        assertEquals(emptyMap(), auto.renewEnded())
        assertEquals(NeosiaReadKind.CLOSED, auto.readNeosia { error("no read") }.kind)
        for (site in SITES) assertEquals(SignInKind.CLOSED, auto.tryAgain(site).kind)
        assertEquals(SignInKind.CLOSED, auto.turnOnWithNeosia().kind)
        assertEquals(WebSessionKind.SIGN_IN, auto.openWebSession(web, WebSessionNeed.ATTENDANCE).kind)
        assertEquals(0, sent.size)
        assertEquals(List(3) { SignInState.OFF }, SITES.map { auto.state(it) })
    }

    @Test
    fun aPasswordIsStoredOnlyWhenTheSiteTookIt() = SITES.forEach { site ->
        inWorld {
            val before = vault.data
            assertEquals(SignInKind.REFUSED, turnOn(site, WRONG).kind)
            instead = { LOST }
            assertEquals(SignInKind.NOT_REACHED, turnOn(site).kind)
            instead = { json("{}", 503) }
            assertEquals(SignInKind.NOT_REACHED, turnOn(site).kind)
            assertEquals(before, vault.data, "nothing of a failed try is kept")
            assertEquals(SignInState.OFF, auto.state(site))

            instead = { null }
            clock.now += DAY
            assertEquals(SignInKind.SIGNED_IN, turnOn(site).kind)
            assertEquals(SignInState.ON, auto.state(site))
            assertEquals(NAME, auto.username(site), "without the spaces around it")
            assertEquals(clock.now, auto.signedInAt(site))
            assertEquals(1, SITES.count { auto.state(it) != SignInState.OFF }, "each site by itself")
        }
    }

    /** "Coba lagi" after a lost line is a tap, so it does not wait; a site in trouble is left alone. */
    @Test
    fun tryingAgainAfterALostLineDoesNotWait() = SITES.forEach { site ->
        inWorld {
            instead = { LOST }
            repeat(3) { assertEquals(SignInKind.NOT_REACHED, turnOn(site).kind) }
            instead = { null }
            assertEquals(SignInKind.SIGNED_IN, turnOn(site).kind)
            assertEquals(4, knocks(site))
            instead = { json("{}", 500) }
            assertEquals(SignInKind.NOT_REACHED, auto.tryAgain(site).kind)
            instead = { null }
            assertEquals(SignInKind.NOT_REACHED, auto.tryAgain(site).kind)
            assertEquals(5, knocks(site), "the site struggled: nothing more is sent now")
            assertEquals(SignInState.ON, auto.state(site), "the password stays")
        }
    }

    @Test
    fun aNewPasswordThatIsWrongLeavesTheOldOne() = SITES.forEach { site ->
        inWorld {
            turnOn(site)
            val before = vault.data[site.slot]?.reveal()
            assertEquals(SignInKind.REFUSED, turnOn(site, WRONG).kind)
            assertEquals(before, vault.data[site.slot]?.reveal())
            assertEquals(SignInState.ON, auto.state(site))
        }
    }

    @Test
    fun oneRefusalInTheBackgroundDeletesThePasswordAndEndsIt() = SITES.forEach { site ->
        inWorld {
            turnOn(site)
            end(site)
            passwords = passwords + (site to "yang baru")
            val before = knocks(site)
            assertEquals(mapOf(site to SignInKind.REFUSED), auto.renewEnded().mapValues { it.value.kind })
            assertEquals(SignInState.REFUSED, auto.state(site))
            assertTrue(vault.data.values.none { "sandi" in it.reveal() })
            assertEquals(NAME, auto.username(site), "the name is filled in again")
            clock.now += 10 * DAY
            assertEquals(emptyMap(), auto.renewEnded())
            assertEquals(SignInKind.CLOSED, auto.tryAgain(site).kind)
            assertEquals(before + 1, knocks(site), "never a second try")
            assertEquals(SignInKind.SIGNED_IN, auto.turnOn(site, NAME, Secret("yang baru")).kind)
            assertEquals(SignInState.ON, auto.state(site))
        }
    }

    @Test
    fun troubleIsNoRefusal() = SITES.forEach { site ->
        for (trouble in listOf(LOST, HttpReply(HttpReplyKind.TIMEOUT), json("{}", 500), html("x", 503), json("{}", 429))) inWorld {
            turnOn(site)
            end(site)
            val before = vault.data
            instead = { if (it.method == "POST") trouble else null }
            assertEquals(SignInKind.NOT_REACHED, auto.renewEnded().getValue(site).kind, "$site $trouble")
            assertEquals(before, vault.data, "password and token stay")
            assertEquals(SignInState.ON, auto.state(site))
            instead = { null }
            clock.now += 25 * HOUR
            assertEquals(SignInKind.SIGNED_IN, auto.renewEnded().getValue(site).kind, "$site $trouble")
        }
    }

    /** A page of the Wi-Fi in between says nothing about the password, but asking at once again would meet it again. */
    @Test
    fun aPageThatIsNotTheSitesWaitsSixHours() = listOf(SignInSite.NEOSIA, SignInSite.SIKOLA).forEach { site ->
        inWorld {
            turnOn(site)
            end(site)
            instead = { html("<h1>Masuk Wi-Fi</h1>") }
            assertEquals(SignInKind.NOT_REACHED, auto.renewEnded().getValue(site).kind)
            instead = { null }
            clock.now += 6 * HOUR - 1
            assertEquals(SignInKind.CLOSED, auto.renewEnded().getValue(site).kind)
            clock.now += 1
            assertEquals(SignInKind.SIGNED_IN, auto.renewEnded().getValue(site).kind)
        }
    }

    @Test
    fun anUnknownAnswerStopsUntilATap() {
        val unknown = mapOf(
            SignInSite.NEOSIA to listOf(json("""{"error":"invalid_client"}""", 401), json("""{"message":"x"}""", 403), json("{}"), json("""{"access_token":"a b","expires_in":5}""")),
            SignInSite.SIPAKAMASE to listOf(redirect("/login?next=%2F"), redirect("/login/"), redirect("https://lain.example/home"), redirect("//lain.example/"), html("x", 403), redirect("")),
            SignInSite.SIKOLA to listOf(json("""{"error":"x","errorcode":"forcepasswordchangenotice"}"""), json("""{"error":"x"}""", 200).copy(body = """{"errorcode":"enablewsdescription"}""")),
        )
        for ((site, answers) in unknown) for (answer in answers) inWorld {
            turnOn(site)
            end(site)
            val stored = vault.data[site.slot]?.reveal()
            instead = { if (it.method == "POST") answer else null }
            assertEquals(SignInKind.UNCLEAR, auto.renewEnded().getValue(site).kind, "$site ${answer.body} ${answer.headers}")
            assertEquals(SignInState.UNCLEAR, auto.state(site))
            assertEquals(stored, vault.data[site.slot]?.reveal(), "the password stays")
            instead = { null }
            clock.now += 10 * DAY
            assertEquals(emptyMap(), auto.renewEnded(), "never by itself")
            assertEquals(SignInKind.SIGNED_IN, auto.tryAgain(site).kind)
            assertEquals(SignInState.ON, auto.state(site))
        }
    }

    @Test
    fun whatDeletesItAlsoWinsFromAnAttemptThatRuns() {
        val deletions = mapOf<String, suspend SignInWorld.(SignInSite) -> Unit>(
            "off" to { auto.turnOff(it) },
            "all" to { secrets.forgetAll { } },
            "account" to {
                store.set("global:accountPending", """{"userId":8,"detectedAt":1,"lastCheckAt":1,"deferredAt":null}""")
                assertTrue(useNewAccount(store, turn, secrets, MemoryShelf()))
            },
        )
        for (site in SITES) for ((what, delete) in deletions) for (isTyped in listOf(true, false)) inWorld {
            if (!isTyped) {
                turnOn(site)
                end(site)
            }
            during = { if ("/login" in it.url || "/oauth" in it.url) { during = {}; delete(site) } }
            val kind = if (isTyped) turnOn(site).kind else auto.renewEnded().getValue(site).kind
            if (isTyped) assertEquals(true, kind == SignInKind.CLOSED || kind == SignInKind.OTHER_ACCOUNT, "$site $what $kind")
            assertEquals(SignInState.OFF, auto.state(site), "$site $what")
            assertTrue(vault.data.keys.none { it == site.slot || it == SecretSlot.NEOSIA_TOKEN }, "$site $what ${vault.data.keys}")
            assertNull(auto.username(site))
        }
    }

    @Test
    fun disconnectingTakesThePasswordAlong() = inWorld {
        SITES.forEach { turnOn(it) }
        neosia.disconnect(secrets)
        assertEquals(listOf(SignInState.OFF, SignInState.ON, SignInState.ON), SITES.map { auto.state(it) })
        assertNull(vault.data[SecretSlot.NEOSIA_TOKEN])
        sipakamase.disconnect(secrets)
        assertEquals(listOf(SignInState.OFF, SignInState.OFF, SignInState.ON), SITES.map { auto.state(it) })
        for (site in listOf(SignInSite.NEOSIA, SignInSite.SIPAKAMASE)) assertEquals("not connected", turnOn(site).why)
    }

    @Test
    fun switchingSikolaOffKeepsItsToken() = inWorld {
        turnOn(SignInSite.SIKOLA)
        auto.turnOff(SignInSite.SIKOLA)
        assertEquals(setOf(SecretSlot.SIKOLA_TOKEN), vault.data.keys)
    }

    @Test
    fun theRemoteSwitchesAndAnotherAccountStopIt() {
        fun config(sources: String, enabled: Boolean = true) = """{"enabled":$enabled,"minIntervalMinutes":180,"message":"","fetchedAt":0,"sources":{$sources}}"""
        for (site in SITES) for ((key, value) in listOf(
            "global:remoteConfig" to config("\"${site.id}\":{\"autoSignIn\":false}"), "global:remoteConfig" to config("", enabled = false),
            "global:accountPending" to """{"userId":8,"detectedAt":1,"lastCheckAt":1,"deferredAt":null}""",
        )) inWorld {
            turnOn(site)
            end(site)
            val before = sent.size
            store.set(key, value)
            assertEquals(SignInKind.CLOSED, auto.renewEnded().getValue(site).kind)
            assertEquals(SignInKind.CLOSED, turnOn(site).kind)
            assertEquals(NeosiaReadKind.CLOSED, auto.readNeosia { error("no read") }.kind)
            assertEquals(before, sent.size)
            assertEquals(SignInState.ON, auto.state(site))
        }
    }

    @Test
    fun afterSigningOutNoPasswordIsSent() = SITES.forEach { site ->
        inWorld {
            store.remove(listOf("global:currentUser"))
            assertEquals(SignInKind.CLOSED, turnOn(site).kind)
            assertEquals(0, sent.size)
            assertEquals(SignInState.OFF, auto.state(site))
        }
    }

    @Test
    fun aSessionThatEndsAgainAndAgainIsNotChased() = inWorld {
        turnOn(SignInSite.SIPAKAMASE)
        repeat(10) {
            end(SignInSite.SIPAKAMASE)
            auto.renewEnded()
        }
        assertEquals(1 + 6, knocks(SignInSite.SIPAKAMASE))
        clock.now += DAY
        assertEquals(SignInKind.SIGNED_IN, auto.renewEnded().getValue(SignInSite.SIPAKAMASE).kind)
    }

    @Test
    fun severalAtOnceWaitForEachOther() = inWorld {
        coroutineScopeOf { SITES.map { site -> async { turnOn(site) } } + SITES.map { async { auto.renewEnded() } } }
        assertEquals(List(3) { SignInState.ON }, SITES.map { auto.state(it) })
    }
}

private suspend fun coroutineScopeOf(tasks: suspend kotlinx.coroutines.CoroutineScope.() -> List<kotlinx.coroutines.Deferred<Any>>) =
    kotlinx.coroutines.coroutineScope { tasks().awaitAll() }

class NeosiaSignInTest {
    @Test
    fun theTokenIsRenewedAfterFourDays() = inWorld {
        turnOn(SignInSite.NEOSIA)
        clock.now += 4 * DAY - 1
        assertEquals(NeosiaReadKind.ANSWERED, auto.readNeosia { neosiaData(it) }.kind)
        assertEquals(emptyMap(), auto.renewEnded())
        assertEquals(1, knocks(SignInSite.NEOSIA))
        clock.now += 1
        assertEquals(200, auto.readNeosia { neosiaData(it) }.reply?.status)
        assertEquals(2 to 2, knocks(SignInSite.NEOSIA) to dataReads)
    }

    /** The reserve of a day: while NEOSIA cannot be reached, the old token still reads. */
    @Test
    fun aRenewalThatFailsStillReadsUntilTheTokenEnds() = inWorld {
        turnOn(SignInSite.NEOSIA)
        clock.now += 4 * DAY
        instead = { json("{}", 500) }
        assertEquals(NeosiaReadKind.ANSWERED, auto.readNeosia { neosiaData(it) }.kind)
        clock.now += DAY
        assertEquals(NeosiaReadKind.NOT_REACHED, auto.readNeosia { error("the token is over") }.kind)
        assertEquals(SignInState.ON, auto.state(SignInSite.NEOSIA))
    }

    @Test
    fun anEndedSessionIsSignedInToOnceAndReadOnceMore() = inWorld {
        turnOn(SignInSite.NEOSIA)
        liveToken = null
        assertEquals(200, auto.readNeosia { neosiaData(it) }.reply?.status)
        assertEquals(2 to 2, knocks(SignInSite.NEOSIA) to dataReads)
    }

    /** The practice pair "Matikan token" and "galat 500, bagian masuk". */
    @Test
    fun anEndedSessionWhileTheDoorIsBrokenKeepsEverything() = inWorld {
        turnOn(SignInSite.NEOSIA)
        val before = vault.data
        liveToken = null
        instead = { json("{}", 500) }
        assertEquals(NeosiaReadKind.NOT_REACHED, auto.readNeosia { neosiaData(it) }.kind)
        assertEquals(before, vault.data)
        instead = { null }
        clock.now += DAY
        assertEquals(NeosiaReadKind.ANSWERED, auto.readNeosia { neosiaData(it) }.kind)
    }

    @Test
    fun dataThatStaysClosedIsLeftAloneForSixHours() = inWorld {
        turnOn(SignInSite.NEOSIA)
        dataClosed = true
        assertEquals(NeosiaReadKind.CLOSED, auto.readNeosia { neosiaData(it) }.kind)
        assertEquals(2 to 2, knocks(SignInSite.NEOSIA) to dataReads)
        assertEquals(SignInState.ON, auto.state(SignInSite.NEOSIA), "nothing to ask the student")
        clock.now += 6 * HOUR - 1
        assertEquals(NeosiaReadKind.CLOSED, auto.readNeosia { neosiaData(it) }.kind)
        assertEquals(2 to 2, knocks(SignInSite.NEOSIA) to dataReads)
        clock.now += 1
        auto.readNeosia { neosiaData(it) }
        assertEquals(3 to 4, knocks(SignInSite.NEOSIA) to dataReads)
        dataClosed = false
        clock.now += 6 * HOUR
        assertEquals(NeosiaReadKind.ANSWERED, auto.readNeosia { neosiaData(it) }.kind)
    }

    @Test
    fun troubleWithTheDataIsNoEndedSession() = inWorld {
        turnOn(SignInSite.NEOSIA)
        for (reply in listOf(LOST, null)) assertEquals(NeosiaReadKind.NOT_REACHED, auto.readNeosia { reply }.kind)
        for (status in listOf(403, 500)) assertEquals(status, auto.readNeosia { json("{}", status) }.reply?.status)
        assertEquals(1, knocks(SignInSite.NEOSIA))
    }

    @Test
    fun twoReadsWithTheSameDeadTokenSignInOnce() = inWorld {
        turnOn(SignInSite.NEOSIA)
        liveToken = null
        coroutineScopeOf {
            List(3) {
                async {
                    auto.readNeosia { token ->
                        val reply = neosiaData(token)
                        kotlinx.coroutines.yield()
                        reply
                    }
                }
            }
        }
        assertEquals(2, knocks(SignInSite.NEOSIA))
    }

    @Test
    fun whoWaitedBehindAnUnclearAnswerDoesNotTryAgain() = inWorld {
        turnOn(SignInSite.NEOSIA)
        liveToken = null
        instead = { if (it.method == "POST") json("{}") else null }
        coroutineScopeOf {
            List(3) {
                async {
                    auto.readNeosia { token ->
                        val reply = neosiaData(token)
                        kotlinx.coroutines.yield()
                        reply
                    }
                }
            }
        }
        assertEquals(SignInState.UNCLEAR, auto.state(SignInSite.NEOSIA))
        assertEquals(2, knocks(SignInSite.NEOSIA))
    }

    @Test
    fun aClockSetBackDoesNotKeepAnOldTokenForever() = inWorld {
        turnOn(SignInSite.NEOSIA)
        clock.now -= 30 * DAY
        assertEquals(NeosiaReadKind.ANSWERED, auto.readNeosia { neosiaData(it) }.kind)
        assertEquals(2, knocks(SignInSite.NEOSIA))
    }

    @Test
    fun withoutTheAppsOwnKeysNothingIsAsked() = inWorld {
        val none = AutoSignIn(Scheduler(this, store, clock, { 1.0 }), tokens, reads, NeosiaClient("", Secret("")), store, clock, secrets)
        assertEquals("no client", none.turnOn(SignInSite.NEOSIA, NAME, Secret(RIGHT)).why)
        assertEquals(0, sent.size)
    }
}

class SipakamaseSignInTest {
    @Test
    fun aSignInCountsOnlyWhenAPageOpens() = inWorld {
        turnOn(SignInSite.SIPAKAMASE)
        assertTrue(readConnection(store).state in listOf(ConnectionState.LIVE, ConnectionState.RESTING))
        assertNotNull(readSipakamaseData(store).parts.running, "the page that proved it is kept like any other read")
        assertEquals(listOf(SIPAKAMASE_DOOR, "https://sipakamase.unhas.ac.id/caktifitasmahasiswa/content"), sent.map { it.url })
        end(SignInSite.SIPAKAMASE)
        instead = { if (it.method == "POST") redirect("/home/") else null }
        assertEquals("still signed out", auto.renewEnded().getValue(SignInSite.SIPAKAMASE).why)
        assertEquals(SignInState.UNCLEAR, auto.state(SignInSite.SIPAKAMASE))
    }

    @Test
    fun aLiveSessionIsLeftAlone() = inWorld {
        turnOn(SignInSite.SIPAKAMASE)
        clock.now += 30 * DAY
        assertEquals(emptyMap(), auto.renewEnded())
        assertEquals(1, knocks(SignInSite.SIPAKAMASE))
    }

    @Test
    fun neosiasPasswordGoesThereOnlyAfterTheChoice() = inWorld {
        turnOn(SignInSite.NEOSIA)
        reads.refresh()
        auto.renewEnded()
        assertEquals(0, knocks(SignInSite.SIPAKAMASE))
        assertEquals(SignInKind.SIGNED_IN, auto.turnOnWithNeosia().kind)
        assertTrue(auto.usesNeosiasAccount())
        assertEquals(NAME, auto.username(SignInSite.SIPAKAMASE))
        assertTrue("sandi" !in vault.data.getValue(SecretSlot.SIPAKAMASE_ACCOUNT).reveal(), "the password is there once")
        auto.turnOff(SignInSite.NEOSIA)
        assertEquals(SignInState.OFF, auto.state(SignInSite.SIPAKAMASE), "they go together")
        assertEquals(emptyMap(), vault.data)
    }

    @Test
    fun whatSipakamaseRefusesLeavesNeosiaAlone() = inWorld {
        turnOn(SignInSite.NEOSIA)
        val before = vault.data
        passwords = passwords + (SignInSite.SIPAKAMASE to "lain")
        assertEquals(SignInKind.REFUSED, auto.turnOnWithNeosia().kind)
        assertEquals(before, vault.data)
        assertEquals(SignInState.OFF, auto.state(SignInSite.SIPAKAMASE))
        passwords = passwords + (SignInSite.SIPAKAMASE to RIGHT)
        auto.turnOnWithNeosia()
        end(SignInSite.SIPAKAMASE)
        passwords = passwords + (SignInSite.SIPAKAMASE to "lain")
        assertEquals(SignInKind.REFUSED, auto.renewEnded().getValue(SignInSite.SIPAKAMASE).kind)
        assertEquals(listOf(SignInState.ON, SignInState.REFUSED), listOf(auto.state(SignInSite.NEOSIA), auto.state(SignInSite.SIPAKAMASE)))
        assertEquals(before.getValue(SecretSlot.NEOSIA_ACCOUNT).reveal(), vault.data.getValue(SecretSlot.NEOSIA_ACCOUNT).reveal())
        assertEquals(SignInKind.SIGNED_IN, auto.turnOn(SignInSite.SIPAKAMASE, NAME, Secret("lain")).kind)
        auto.turnOff(SignInSite.NEOSIA)
        assertEquals(SignInState.ON, auto.state(SignInSite.SIPAKAMASE), "its own password now")
    }

    @Test
    fun whatNeosiaRefusesHoldsSipakamaseToo() = inWorld {
        turnOn(SignInSite.NEOSIA)
        auto.turnOnWithNeosia()
        passwords = passwords + (SignInSite.NEOSIA to "yang baru") + (SignInSite.SIPAKAMASE to "yang baru")
        end(SignInSite.SIPAKAMASE)
        liveToken = null
        assertEquals(NeosiaReadKind.CLOSED, auto.readNeosia { neosiaData(it) }.kind)
        assertEquals(listOf(SignInState.REFUSED, SignInState.WAITS_FOR_NEOSIA), listOf(auto.state(SignInSite.NEOSIA), auto.state(SignInSite.SIPAKAMASE)))
        val before = knocks(SignInSite.SIPAKAMASE)
        assertEquals(emptyMap(), auto.renewEnded())
        assertEquals(before, knocks(SignInSite.SIPAKAMASE), "the refused password is not tried there")
        auto.turnOn(SignInSite.NEOSIA, NAME, Secret("yang baru"))
        assertEquals(SignInState.ON, auto.state(SignInSite.SIPAKAMASE), "filled in once for both")
        assertEquals(SignInKind.SIGNED_IN, auto.renewEnded().getValue(SignInSite.SIPAKAMASE).kind)
    }
}

class SikolaSignInTest {
    @Test
    fun onlyWhenTheTokenAndTheWebSessionAreGone() = inWorld {
        turnOn(SignInSite.SIKOLA)
        assertEquals(emptyMap(), auto.renewEnded(), "the token still reads")
        end(SignInSite.SIKOLA)
        store.set("global:session", """{"state":"OK","userId":7,"checkedAt":1}""")
        assertEquals(emptyMap(), auto.renewEnded(), "the web session still lives")
        store.set("global:session", """{"state":"EXPIRED","userId":7,"checkedAt":1,"expiredAt":1}""")
        assertEquals(SignInKind.SIGNED_IN, auto.renewEnded().getValue(SignInSite.SIKOLA).kind)
        assertNotNull(vault.data[SecretSlot.SIKOLA_TOKEN])
    }

    @Test
    fun anotherStudentsPasswordIsNotKept() = inWorld {
        sikolaUser = 8
        assertEquals(SignInKind.OTHER_ACCOUNT, turnOn(SignInSite.SIKOLA).kind)
        assertEquals(emptyMap(), vault.data)
    }

    @Test
    fun aTapGetsItsWebSessionWithOneSignIn() = inWorld {
        turnOn(SignInSite.SIKOLA)
        end(SignInSite.SIKOLA)
        assertEquals(WebSessionKind.OPENED, auto.openWebSession(web, WebSessionNeed.HAND_IN).kind)
        assertEquals(2 to 1, knocks(SignInSite.SIKOLA) to webKeys)
        assertEquals(WebSessionKind.ALIVE, auto.openWebSession(web, WebSessionNeed.HAND_IN).kind)
        assertEquals(2 to 1, knocks(SignInSite.SIKOLA) to webKeys)
    }

    /** The token is stored but dead: that is found out by asking for the key, and must not cost the six minutes. */
    @Test
    fun aDeadTokenIsReplacedInTheSameTap() = inWorld {
        turnOn(SignInSite.SIKOLA)
        val kept = vault.data.getValue(SecretSlot.SIKOLA_TOKEN)
        end(SignInSite.SIKOLA)
        vault.write(SecretSlot.SIKOLA_TOKEN, kept)
        assertEquals(WebSessionKind.OPENED, auto.openWebSession(web, WebSessionNeed.ATTENDANCE).kind)
        assertEquals(2 to 1, knocks(SignInSite.SIKOLA) to webKeys)
    }
}

class SignInAddressTest {
    /** Both ways: a password goes nowhere else, and nothing else goes there. */
    @Test
    fun onlyTheExactAddressTakesAPassword() = inWorld {
        val scheduler = Scheduler(this, store, clock, { 1.0 })
        val doors = Domain.entries.associateWith { it.signInUrl }
        assertEquals(listOf(SIKOLA_DOOR, null, SIPAKAMASE_DOOR, NEOSIA_DOOR), doors.values.toList())
        for ((domain, door) in doors) {
            val origin = domain.origins.last()
            val wrong = listOf("$door?a=1", "$door/", "$door#x", door?.replace("https", "http"), door?.uppercase(), "$origin/", "$origin/login/index.php", "$origin/home", "https://lain.example/oauth/token")
            for (url in wrong.filterNotNull()) {
                assertNull(scheduler.request(domain, Outgoing(url, "POST", body = "x", trigger = "t", isSignIn = true)).reply, url)
            }
            if (door == null) continue
            assertNull(scheduler.request(domain, Outgoing(door, "GET", trigger = "t", isSignIn = true)).reply)
            for (method in listOf("GET", "POST")) for (url in listOf(door, "$door?a=1")) {
                assertNull(scheduler.request(domain, Outgoing(url, method, body = "x".takeIf { method == "POST" }, trigger = RequestSource.MANUAL.key)).reply, "$method $url")
            }
        }
        assertEquals(emptyList<HttpRequest>(), sent)
    }
}
