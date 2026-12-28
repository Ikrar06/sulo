package dev.ikrar.sulo.core.token

import dev.ikrar.sulo.core.account.readPending
import dev.ikrar.sulo.core.model.SessionState
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.request.readSession
import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.secret.SecretSlot
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.currentUser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class ArrivalTest {
    private var opened: Secret? = null
    private val host = object : WebSessionHost {
        override suspend fun onSessionOpened(sesskey: Secret) { opened = sesskey }
        override suspend fun onSessionDiscarded() = Unit
    }

    private fun world(test: suspend TokenWorld.(Arrival) -> Unit) = runBlocking {
        val world = TokenWorld()
        world.test(Arrival(world.tokens, host, StoreTurn()))
        world.assertNothingLeaked(opened)
    }

    @Test
    fun theFirstSignInMakesTheAccount() = world { arrival ->
        store.remove(listOf("global:currentUser"))
        startWeb()
        assertEquals(ArrivalKind.READY, arrival.signedIn())
        assertEquals(7, currentUser(store))
        assertEquals(SessionState.OK, readSession(store).state)
        assertEquals(NEW_SESSKEY, opened?.reveal())
        assertTrue("launch.php" in sent.first().url, "the token before any page")
        assertNotNull(tokens.keys()?.privateToken)
    }

    @Test
    fun signingInAgainKeepsTheData() = world { arrival ->
        store.set("u:7:tasks", "[]")
        endWeb()
        webAlive = true
        assertEquals(ArrivalKind.READY, arrival.signedIn())
        assertEquals("[]", store.get("u:7:tasks"))
    }

    @Test
    fun anotherAccountWaitsForAnAnswer() = world { arrival ->
        store.set("u:7:tasks", "[]")
        startWeb()
        user = 8
        assertEquals(ArrivalKind.OTHER_ACCOUNT, arrival.signedIn())
        assertEquals(7, currentUser(store))
        assertEquals(8, readPending(store)?.userId)
        assertEquals("[]", store.get("u:7:tasks"))
        assertNull(vault.data[SecretSlot.SIKOLA_TOKEN])
        user = 7
        assertEquals(ArrivalKind.READY, arrival.signedIn())
        assertNull(readPending(store), "back to the earlier account")
    }

    @Test
    fun withoutTheTokensServiceTheSessionIsEnough() = world { arrival ->
        store.remove(listOf("global:currentUser"))
        startWeb()
        serviceOff = true
        assertEquals(ArrivalKind.READY, arrival.signedIn())
        assertEquals(7, currentUser(store))
        assertNull(vault.data[SecretSlot.SIKOLA_TOKEN])
    }

    @Test
    fun nobodySignedInOrNoConnectionMakesNoAccount() = world { arrival ->
        store.remove(listOf("global:currentUser"))
        webAlive = false
        assertEquals(ArrivalKind.SIGN_IN, arrival.signedIn())
        webAlive = true
        broken = { HttpReply(HttpReplyKind.NETWORK_ERROR) }
        assertEquals(ArrivalKind.LATER, arrival.signedIn())
        assertNull(currentUser(store))
    }

    /** "Hapus semua data" while SIKOLA is still answering. */
    @Test
    fun whatWasDeletedMeanwhileDoesNotComeBack() = world { arrival ->
        store.remove(listOf("global:currentUser"))
        startWeb()
        during = { if ("/my/" in it.url) secrets.forgetAll { store.remove(store.keys("")) } }
        assertEquals(ArrivalKind.SIGN_IN, arrival.signedIn())
        assertNull(currentUser(store))
        assertTrue(vault.data.isEmpty())
    }
}
