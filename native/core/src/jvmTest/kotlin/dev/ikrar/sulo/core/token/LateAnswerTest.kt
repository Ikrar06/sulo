package dev.ikrar.sulo.core.token

import dev.ikrar.sulo.core.account.WipeHost
import dev.ikrar.sulo.core.account.useNewAccount
import dev.ikrar.sulo.core.account.wipeAllData
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.support.MemoryShelf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking

/** The data is deleted, or the account changed, at every moment SIKOLA is still answering. Nothing may come back. */
class LateAnswerTest {
    private val turn = StoreTurn()

    private object Quiet : WipeHost {
        override suspend fun stopSchedules() = Unit
        override suspend fun clearNotifications() = Unit
        override suspend fun forgetSessions() = Unit
    }

    private suspend fun TokenWorld.wipe() = wipeAllData(store, clock, turn, secrets, MemoryShelf(), Quiet)

    private suspend fun TokenWorld.changeAccount() {
        store.set("global:accountPending", """{"userId":8,"detectedAt":1,"lastCheckAt":1,"deferredAt":null}""")
        useNewAccount(store, turn, secrets, MemoryShelf())
    }

    private fun TokenWorld.atRequest(number: Int, task: suspend TokenWorld.() -> Unit) {
        var seen = 0
        during = { if (++seen == number) task() }
    }

    @Test
    fun aTokenThatArrivesTooLateIsNotKept() = runBlocking {
        for (change in listOf<suspend TokenWorld.() -> Unit>({ wipe() }, { changeAccount() })) for (number in 1..2) for (isFirst in listOf(true, false)) {
            val world = TokenWorld()
            // The very first sign-in has no account yet, so the account alone cannot show that data was deleted.
            if (isFirst) world.store.remove(listOf("global:currentUser"))
            world.atRequest(number, change)
            assertNotEquals(TokenResultKind.SAVED, world.tokens.obtain().kind, "request $number, first $isFirst")
            assertEquals(emptyMap(), world.vault.data)
        }
    }

    @Test
    fun aSessionThatArrivesTooLateIsNotUsed() = runBlocking {
        for (change in listOf<suspend TokenWorld.() -> Unit>({ wipe() }, { changeAccount() })) for (number in 1..3) {
            val world = TokenWorld()
            world.tokens.obtain()
            world.endWeb()
            world.atRequest(number, change)
            assertEquals(WebSessionKind.SIGN_IN, world.web.open(WebSessionNeed.ATTENDANCE).kind, "request $number")
            assertNull(world.sesskey())
            assertEquals(emptyMap(), world.vault.data)
            assertEquals(if (number == 1) 0 else 1, world.discarded, "cookies of request $number")
            assertFalse("\"OK\"" in world.store.get("global:session").orEmpty())
        }
    }

    @Test
    fun aRefusedPrivateTokenDoesNotBringTheEntryBack() = runBlocking {
        val world = TokenWorld()
        world.tokens.obtain()
        world.endWeb()
        world.keyAnswer = "invalidprivatetoken"
        world.atRequest(1) { wipe() }
        world.web.open(WebSessionNeed.HAND_IN)
        assertEquals(emptyMap(), world.vault.data)
    }

    /** A reading that starts while the sessions are being deleted, when the first clearing of the vault is over. */
    @Test
    fun aReadingThatStartsDuringTheDeletionKeepsNothing() = runBlocking {
        for (isFirst in listOf(true, false)) {
            val world = TokenWorld()
            if (isFirst) world.store.remove(listOf("global:currentUser"))
            var during: TokenResultKind? = null
            val host = object : WipeHost by Quiet {
                override suspend fun forgetSessions() { during = world.tokens.obtain().kind }
            }
            wipeAllData(world.store, world.clock, turn, world.secrets, MemoryShelf(), host)
            assertNotEquals(TokenResultKind.SAVED, during, "first $isFirst")
            assertEquals(emptyMap(), world.vault.data)
        }
    }

    /** It began during the deletion and SIKOLA answered only when all was over. */
    @Test
    fun anAnswerAfterTheDeletionKeepsNothing() = runBlocking {
        val world = TokenWorld()
        world.store.remove(listOf("global:currentUser"))
        val isWiped = CompletableDeferred<Unit>()
        lateinit var reading: Deferred<TokenResult>
        world.during = { isWiped.await() }
        val host = object : WipeHost by Quiet {
            override suspend fun forgetSessions() {
                reading = async(start = CoroutineStart.UNDISPATCHED) { world.tokens.obtain() }
            }
        }
        wipeAllData(world.store, world.clock, turn, world.secrets, MemoryShelf(), host)
        assertEquals(1, world.sent.size, "it was already asking")
        isWiped.complete(Unit)
        assertNotEquals(TokenResultKind.SAVED, reading.await().kind)
        assertEquals(emptyMap(), world.vault.data)
    }

    @Test
    fun afterADeletionANewSignInIsKept() = runBlocking {
        val world = TokenWorld()
        world.wipe()
        assertEquals(TokenResultKind.SAVED, world.tokens.obtain().kind)
    }
}
