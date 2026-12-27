package dev.ikrar.sulo.core.token

import dev.ikrar.sulo.core.model.SessionState
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.UserAgent
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.request.MoodleCalls
import dev.ikrar.sulo.core.request.OutcomeKind
import dev.ikrar.sulo.core.request.readSession
import dev.ikrar.sulo.core.secret.SecretSlot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking

private const val KEY = "tool_mobile_get_autologin_key"

class WebSessionTest {
    private suspend fun signedIn(): TokenWorld = TokenWorld().also {
        it.tokens.obtain()
        it.endWeb()
        it.sent.clear()
    }

    private fun TokenWorld.keysAsked(): Int = functions().count { it == KEY }

    @Test
    fun aTapOpensASessionAndOnlyTheKeyHasTheOtherName() = runBlocking {
        val world = signedIn()
        val opened = world.web.open(WebSessionNeed.ATTENDANCE)
        assertEquals(WebSessionKind.OPENED, opened.kind, opened.why)
        assertEquals(NEW_SESSKEY, world.sesskey())
        assertEquals(SessionState.OK, readSession(world.store).state)
        assertEquals(listOf(KEY), world.sent.filter { it.agent == UserAgent.MOODLE_COMPATIBLE }.map { world.functions().single() })
        assertEquals(OutcomeKind.OK, world.gate.callBatch(listOf(MoodleCalls.sessionTimeRemaining())).kind)
        world.assertNothingLeaked(opened)
    }

    @Test
    fun aLivingSessionAsksNothing() = runBlocking {
        val world = TokenWorld()
        world.tokens.obtain()
        world.sent.clear()
        assertEquals(WebSessionKind.ALIVE, world.web.open(WebSessionNeed.HAND_IN).kind)
        assertEquals(emptyList(), world.sent.toList())
    }

    @Test
    fun everyRefusalLeadsToTheSignInPageAfterOneTry() = runBlocking {
        for (code in listOf("apprequired", "autologinkeygenerationlockout", "autologinnotallowedtoadmins", "invalidprivatetoken")) {
            val world = signedIn().apply { keyAnswer = code }
            repeat(3) { assertEquals(WebSessionKind.SIGN_IN, world.web.open(WebSessionNeed.HAND_IN).kind, code) }
            assertEquals(1, world.keysAsked(), code)
            assertEquals(SessionState.EXPIRED, readSession(world.store).state)
            val left = world.vault.read(SecretSlot.SIKOLA_TOKEN)?.reveal()
            assertEquals(packed(private = PRIVATE.takeIf { code != "invalidprivatetoken" }).reveal(), left, "the token still reads")
        }
    }

    @Test
    fun aKeyThatIsNotTakenKeepsTheOldEnd() = runBlocking {
        val login = HttpReply(HttpReplyKind.ANSWER, 303, mapOf("Location" to "${Limits.SIKOLA_ORIGIN}/login/index.php"))
        val elsewhere = HttpReply(HttpReplyKind.ANSWER, 303, mapOf("Location" to "https://example.com/"))
        val page = HttpReply(HttpReplyKind.ANSWER, 404, mapOf("Content-Type" to "text/html"), "<p>x</p>")
        for (reply in listOf(login, elsewhere, page)) {
            val world = signedIn().apply { entry = reply }
            val before = readSession(world.store)
            assertEquals(WebSessionKind.SIGN_IN, world.web.open(WebSessionNeed.ATTENDANCE).kind)
            assertEquals(before, readSession(world.store))
        }
    }

    @Test
    fun aSessionOfAnotherAccountIsNotUsed() = runBlocking {
        val world = signedIn()
        world.user = 8
        assertEquals(WebSessionKind.SIGN_IN, world.web.open(WebSessionNeed.ATTENDANCE).kind)
        assertNull(world.sesskey())
        assertEquals(SessionState.EXPIRED, readSession(world.store).state)
        assertEquals(1L, readSession(world.store).expiredAt, "no second notification for the same end")
    }

    @Test
    fun noLineIsNotARefusal() = runBlocking {
        val world = signedIn()
        world.broken = { HttpReply(HttpReplyKind.NETWORK_ERROR) }
        assertEquals(WebSessionKind.LATER, world.web.open(WebSessionNeed.HAND_IN).kind)
        world.broken = { null }
        assertEquals(WebSessionKind.OPENED, world.web.open(WebSessionNeed.HAND_IN).kind, "SIKOLA got nothing, so its wait has not begun")
    }

    @Test
    fun withoutTheKeysNothingIsAsked() = runBlocking {
        val world = signedIn()
        world.vault.write(SecretSlot.SIKOLA_TOKEN, packed(private = null))
        assertEquals(WebSessionKind.SIGN_IN, world.web.open(WebSessionNeed.ATTENDANCE).kind)
        world.vault.remove(SecretSlot.entries)
        assertEquals(WebSessionKind.SIGN_IN, world.web.open(WebSessionNeed.ATTENDANCE).kind)
        assertEquals(emptyList(), world.sent.toList())
    }
}
