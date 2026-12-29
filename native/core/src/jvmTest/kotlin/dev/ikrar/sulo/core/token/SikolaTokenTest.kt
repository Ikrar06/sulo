package dev.ikrar.sulo.core.token

import dev.ikrar.sulo.core.account.studentName
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.model.ClientRefusal
import dev.ikrar.sulo.core.model.RequestSource
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.UserAgent
import dev.ikrar.sulo.core.request.MoodleCalls
import dev.ikrar.sulo.core.request.OutcomeKind
import dev.ikrar.sulo.core.request.RequestOptions
import dev.ikrar.sulo.core.secret.SecretSlot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class SikolaTokenTest {
    private val reads = listOf(MoodleCalls.calendarActionEvents(1), MoodleCalls.popupNotifications(7))
    private suspend fun TokenWorld.kept(): String? = vault.read(SecretSlot.SIKOLA_TOKEN)?.reveal()

    @Test
    fun signsInOnceAndReadsWithoutCookies() = runBlocking {
        val world = TokenWorld()
        val got = world.tokens.obtain()
        assertEquals(TokenResultKind.SAVED, got.kind, got.why)
        assertTrue(got.makesWebSessions)
        assertEquals(packed().reveal(), world.kept())
        world.endWeb()
        val read = world.tokens.callBatch(reads)
        assertEquals(OutcomeKind.OK, read.kind)
        assertEquals(2, read.results.size)
        val rest = world.requestsTo("rest/server.php")
        assertTrue(rest.isNotEmpty() && rest.none { it.sendsCookies || '?' in it.url || it.agent != UserAgent.SULO })
        world.assertNothingLeaked(got, read)
    }

    @Test
    fun anIphoneGetsTheTokenFromThePage() = runBlocking {
        val world = TokenWorld().apply { asPage = true }
        assertEquals(TokenResultKind.SAVED, world.tokens.obtain().kind)
        assertEquals(packed().reveal(), world.kept())
    }

    @Test
    fun anAnswerToAnotherQuestionIsThrownAway() = runBlocking {
        val world = TokenWorld().apply { signedSite = "https://sikola-v2.unhas.ac.id.example.com" }
        assertEquals(TokenResultKind.FAILED, world.tokens.obtain().kind)
        assertNull(world.kept())
        assertEquals(emptyList(), world.functions(), "a token nobody asked for is not tried")
        world.assertNothingLeaked()
    }

    @Test
    fun aTokenOfAnotherAccountIsThrownAway() = runBlocking {
        val world = TokenWorld().apply { user = 8 }
        assertEquals(TokenResultKind.OTHER_ACCOUNT, world.tokens.obtain().kind)
        assertNull(world.kept())
        world.vault.write(SecretSlot.SIKOLA_TOKEN, packed(user = 8))
        assertEquals(ClientRefusal.NO_TOKEN, world.tokens.callBatch(reads, RequestOptions(RequestSource.WATCH)).refusal)
        assertFalse(world.functions().any { it == BATCH_FUNCTION }, "another account's token is never used")
    }

    /** SIKOLA leaves the private token out when another page was opened first; the one already stored still fits. */
    @Test
    fun theSameTokenKeepsItsPrivateToken() = runBlocking {
        val world = TokenWorld()
        world.tokens.obtain()
        val since = readTokenNote(world.store).since
        world.privateAlong = false
        world.clock.now += 5000
        assertTrue(world.tokens.obtain().makesWebSessions)
        assertEquals(since, readTokenNote(world.store).since)
        world.token = NEXT_TOKEN
        assertFalse(world.tokens.obtain().makesWebSessions, "never paired with another token")
        assertNotEquals(since, readTokenNote(world.store).since)
    }

    @Test
    fun theNameLiesInOnePlaceAlone() = runBlocking {
        val world = TokenWorld()
        val result = world.tokens.obtain()
        assertEquals("Jebakan Nama", readUser(world.store, 7, UserKeys.studentName))
        assertEquals(listOf("u:7:studentName"), world.store.data.filterValues { "jebakan nama" in it.lowercase() }.keys.toList())
        assertFalse("jebakan nama" in listOf(world.log, world.sent, result).joinToString().lowercase())
    }

    @Test
    fun aNameInCapitalsIsMadeReadable() {
        assertEquals("Andi Siti-Nur Contoh", studentName(" ANDI  SITI-NUR CONTOH "))
        assertEquals("Muh. A.B. Contoh", studentName("MUH. A.B. CONTOH"))
        assertEquals("Andi de Contoh", studentName("Andi de Contoh"))
        assertEquals("", studentName(" "))
    }

    @Test
    fun anEndedTokenIsReplacedWhileTheWebSessionLives() = runBlocking {
        val world = TokenWorld()
        world.tokens.obtain()
        world.expiresNow = true
        world.nextToken = NEXT_TOKEN
        val read = world.tokens.callBatch(reads)
        assertEquals(OutcomeKind.OK, read.kind)
        assertEquals(packed(NEXT_TOKEN).reveal(), world.kept())
        world.assertNothingLeaked(read)
    }

    @Test
    fun withBothOverNothingMoreIsAsked() = runBlocking {
        val world = TokenWorld()
        world.tokens.obtain()
        world.endWeb()
        world.expiresNow = true
        assertEquals(OutcomeKind.TOKEN_ENDED, world.tokens.callBatch(reads).kind)
        assertNull(world.kept())
        val before = world.sent.size
        repeat(3) { assertEquals(ClientRefusal.NO_TOKEN, world.tokens.callBatch(reads).refusal) }
        assertEquals(before, world.sent.size)
    }

    @Test
    fun aServiceThatIsOffDoesNotCostTheToken() = runBlocking {
        val world = TokenWorld()
        world.tokens.obtain()
        world.serviceOff = true
        repeat(3) { assertEquals(OutcomeKind.SERVICE_OFF, world.tokens.callBatch(reads).kind) }
        assertEquals(packed().reveal(), world.kept())
        world.serviceOff = false
        assertEquals(OutcomeKind.OK, world.tokens.callBatch(reads).kind)
    }

    @Test
    fun oneBadAnswerOrNoLineDoesNotCostTheToken() = runBlocking {
        val world = TokenWorld()
        world.tokens.obtain()
        var first = true
        world.broken = {
            if (first) HttpReply(HttpReplyKind.ANSWER, 200, mapOf("Content-Type" to "application/json"), """{"errorcode":"invalidtoken"}""").also { first = false } else null
        }
        assertEquals(OutcomeKind.TOKEN_UNCONFIRMED, world.tokens.callBatch(reads).kind)
        // The Wi-Fi's own sign-in page, a server error, no answer.
        val bad = listOf(
            HttpReply(HttpReplyKind.ANSWER, 200, mapOf("Content-Type" to "text/html"), "<h1>Masuk Wi-Fi</h1>"),
            HttpReply(HttpReplyKind.ANSWER, 503), HttpReply(HttpReplyKind.NETWORK_ERROR), HttpReply(HttpReplyKind.TIMEOUT),
        )
        for (reply in bad) {
            world.broken = { reply }
            world.store.remove(listOf("global:backoff"))
            assertNotEquals(OutcomeKind.TOKEN_ENDED, world.tokens.callBatch(reads).kind)
        }
        assertEquals(packed().reveal(), world.kept())
    }

    @Test
    fun aFailedRenewalWaitsAnHourInTheBackground() = runBlocking {
        val world = TokenWorld().apply { signedSite = "x" }
        val quiet = RequestOptions(RequestSource.WATCH)
        world.tokens.callBatch(reads, quiet)
        assertEquals(1, world.requestsTo("launch.php").size)
        world.tokens.callBatch(reads, quiet)
        assertEquals(1, world.requestsTo("launch.php").size)
        world.clock.now += 3600
        world.tokens.callBatch(reads, quiet)
        assertEquals(2, world.requestsTo("launch.php").size)
    }

    @Test
    fun onlyReadsAndNothingWhileAnotherAccountWaits() = runBlocking {
        val world = TokenWorld()
        world.tokens.obtain()
        val before = world.sent.size
        for (call in listOf(MoodleCalls.sessionTimeRemaining(), MoodleCalls.courseState(4))) {
            assertEquals(ClientRefusal.NOT_ALLOWLISTED, world.tokens.callBatch(listOf(call)).refusal)
        }
        world.store.set("global:accountPending", """{"userId":8,"detectedAt":1,"lastCheckAt":1,"deferredAt":null}""")
        assertEquals(ClientRefusal.NO_TOKEN, world.tokens.callBatch(reads).refusal)
        assertEquals(TokenResultKind.OTHER_ACCOUNT, world.tokens.obtain().kind)
        assertEquals(before, world.sent.size)
    }
}
