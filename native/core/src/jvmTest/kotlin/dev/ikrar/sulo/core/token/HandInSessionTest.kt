package dev.ikrar.sulo.core.token

import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.PickedFile
import dev.ikrar.sulo.core.request.SikolaWriter
import dev.ikrar.sulo.core.request.reply
import dev.ikrar.sulo.core.secret.SecretSlot
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.write.HandInAnswer
import dev.ikrar.sulo.core.write.HandInOrder
import dev.ikrar.sulo.core.write.HandInProblem
import dev.ikrar.sulo.core.write.UserWrites
import dev.ikrar.sulo.core.write.WithdrawAnswer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** Handing in when the web session is over: the token makes a new one, and only when it is needed. */
class HandInSessionTest {
    private fun story(name: String) = coreVectors("hand-in").getValue("stories").jsonArray.first { it["in"]["name"].text == name }["in"]
    private val order = HandInOrder(listOf(PickedFile("laporan.pdf", "application/pdf", 3, "r")))
    private val signIn = HandInAnswer.Problem(HandInProblem.SIGN_IN)

    private class World(val sikola: TokenWorld) {
        val writes = UserWrites(SikolaWriter(sikola.gate), sikola.store, sikola.clock, StoreTurn(), sikola.web, Dispatchers.Unconfined)
        val assignment get() = sikola.sent.filter { "/mod/assign/" in it.url || "/repository/" in it.url }
        val keys get() = sikola.functions().count { it == "tool_mobile_get_autologin_key" }
    }

    /** The assignment answers as recorded in [name]; without a web session every page of it leads to the login page. */
    private suspend fun world(name: String = "one file", withToken: Boolean = true, isOn: Boolean = true): World {
        val recorded = story(name)
        val sikola = TokenWorld()
        for ((key, value) in recorded["store"].jsonObject) sikola.store.set(key, "$value")
        if (!isOn) sikola.store.set("global:remoteConfig", """{"enabled":true,"minIntervalMinutes":180,"message":"","fetchedAt":0,"write":{}}""")
        if (withToken) sikola.vault.write(SecretSlot.SIKOLA_TOKEN, packed())
        val steps = recorded["steps"].jsonArray
        val sent = steps.flatMap { it["sent"].jsonArray }
        val answers = ArrayDeque(steps.flatMap { it["answers"].jsonArray }.zip(sent).filter { (_, request) -> "/lib/ajax/" !in request["url"].text }.map { reply(it.first) })
        sikola.broken = { request ->
            when {
                "/mod/assign/" !in request.url && "/repository/" !in request.url -> null
                !sikola.webAlive -> HttpReply(HttpReplyKind.ANSWER, 303, mapOf("Location" to "https://sikola-v2.unhas.ac.id/login/index.php"))
                else -> answers.removeFirst()
            }
        }
        return World(sikola)
    }

    @Test
    fun aLiveSessionCostsNothing() = runBlocking {
        val world = world()
        assertEquals(HandInAnswer.HandedIn, world.writes.handIn(4242, order))
        assertEquals(0, world.keys)
    }

    @Test
    fun anEndedSessionIsMadeAnew() = runBlocking {
        val world = world()
        world.sikola.endWeb()
        assertEquals(HandInAnswer.HandedIn, world.writes.handIn(4242, order))
        assertEquals(1, world.keys)
        world.sikola.assertNothingLeaked()
    }

    /** Sulo thought the session was alive; the first page says otherwise. Reading is done once more, a send never is. */
    @Test
    fun aReadThatFindsTheSessionEndedIsDoneOnceMore() = runBlocking {
        val reading = world("prepare: closed")
        reading.sikola.webAlive = false
        assertEquals(HandInProblem.CLOSED, reading.writes.prepareHandIn(4242).problem)
        assertEquals(1, reading.keys)

        val sending = world()
        sending.sikola.webAlive = false
        assertEquals(HandInAnswer.Problem(HandInProblem.FAILED), sending.writes.handIn(4242, order))
        assertEquals(0, sending.keys)
        assertTrue(sending.assignment.all { it.method == "GET" })
    }

    @Test
    fun withoutATokenTheUserSignsIn() = runBlocking {
        val world = world(withToken = false)
        world.sikola.endWeb()
        assertEquals(HandInProblem.SIGN_IN, world.writes.prepareHandIn(4242).problem)
        assertEquals(signIn, world.writes.handIn(4242, order))
        assertEquals(signIn, world.writes.finishDraft(4242))
        assertEquals(signIn, world.writes.checkHandIn(4242, emptyList()))
        assertEquals(WithdrawAnswer.SIGN_IN, world.writes.withdraw(4242))
        assertEquals(WithdrawAnswer.SIGN_IN, world.writes.checkWithdrawn(4242))
        assertEquals(emptyList(), world.assignment)
    }

    /** Looking could not happen, so whether the earlier send arrived is as open as before. */
    @Test
    fun theMarkOutlivesASignIn() = runBlocking {
        val world = world(withToken = false)
        world.sikola.store.set("u:7:sikolaWrites", """{"noCompletion":[],"calendar":{},"submitting":{"cmid":4242,"at":5}}""")
        world.sikola.endWeb()
        world.writes.checkHandIn(4242, emptyList())
        world.writes.checkWithdrawn(4242)
        assertTrue(world.writes.wasInterrupted(4242))
    }

    @Test
    fun noSessionIsMadeForWhatIsOffOrNotTheirs() = runBlocking {
        val off = world(isOn = false)
        off.sikola.endWeb()
        assertEquals(HandInAnswer.Problem(HandInProblem.FAILED), off.writes.handIn(4242, order))
        assertEquals(emptyList(), off.sikola.sent)
        val on = world()
        on.sikola.endWeb()
        assertEquals(HandInAnswer.Problem(HandInProblem.FAILED), on.writes.handIn(99, order))
        assertEquals(emptyList(), on.sikola.sent)
    }
}
