package dev.ikrar.sulo.core.account

import dev.ikrar.sulo.core.request.readSession
import dev.ikrar.sulo.core.model.SessionState
import kotlinx.coroutines.cancelAndJoin
import dev.ikrar.sulo.core.model.TaskLocalState
import dev.ikrar.sulo.core.platform.FileFolder
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.request.TestClock
import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.secret.SecretKeeper
import dev.ikrar.sulo.core.secret.SecretSlot
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.UserEdits
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.support.MemoryShelf
import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.MemoryVault
import dev.ikrar.sulo.core.sync.SYNC_LOCK_KEY
import dev.ikrar.sulo.core.sync.SyncLock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class AccountStateTest {
    private val store = MemoryStore()
    private val clock = TestClock()
    private val turn = StoreTurn()
    private val vault = MemoryVault()
    private val edits = UserEdits(store, turn)
    private val steps = mutableListOf<String>()

    private inner class Host(val breaks: Boolean = false) : WipeHost {
        override suspend fun stopSchedules() { steps += "schedules, lock ${store.get(SYNC_LOCK_KEY) != null}" }
        override suspend fun clearNotifications() { steps += "notifications" }
        override suspend fun forgetSessions() { steps += "sessions"; if (breaks) error("no cookies") }
    }

    private fun shelf() = MemoryShelf().apply { FileFolder.entries.forEach { files[it to "a.pdf"] = ByteArray(1) } }

    @Test
    fun wipingWaitsForTheSyncAndLeavesNothing() = runBlocking {
        store.set("global:currentUser", "7")
        store.set("u:7:tasks", "[]")
        store.writeJson(SYNC_LOCK_KEY, SyncLock("a", clock.now + 100))
        vault.write(SecretSlot.SIKOLA_TOKEN, Secret("7:JEBAKAN:"))
        val shelf = shelf()
        launch { delay(700); store.set("u:7:courses", "[]"); store.remove(listOf(SYNC_LOCK_KEY)) }
        wipeAllData(store, clock, turn, SecretKeeper(vault), shelf, Host())
        assertEquals(emptySet(), shelf.files.keys)
        assertEquals(listOf("schedules, lock false", "notifications", "sessions"), steps)
        assertEquals(emptyMap(), vault.data)
        assertEquals(emptyMap(), store.data.toMap())
    }

    @Test
    fun aBrokenLogoutStillDeletesTheData() = runBlocking {
        store.set("global:currentUser", "7")
        vault.write(SecretSlot.SIKOLA_TOKEN, Secret("7:JEBAKAN:"))
        assertTrue(runCatching { wipeAllData(store, clock, turn, SecretKeeper(vault), MemoryShelf(), Host(breaks = true)) }.isFailure)
        assertEquals(emptyMap(), vault.data)
        assertEquals(setOf("global:wiping"), store.data.keys.toSet())
        // The next start does it over, and then nothing is left.
        assertTrue(isWiping(store))
        wipeAllData(store, clock, turn, SecretKeeper(vault), MemoryShelf(), Host())
        assertEquals(emptyMap(), store.data.toMap())
    }

    @Test
    fun aWipeCutShortIsNotForgotten() = runBlocking {
        store.set("global:currentUser", "7")
        store.writeJson(SYNC_LOCK_KEY, SyncLock("a", clock.now + 100))
        val wipe = launch { wipeAllData(store, clock, turn, SecretKeeper(vault), MemoryShelf(), Host()) }
        delay(100)
        wipe.cancelAndJoin()
        assertTrue(isWiping(store))
    }

    @Test
    fun keepingTheEarlierAccountDropsTheOthersSession() = runBlocking {
        store.set("global:currentUser", "7")
        store.set("u:7:tasks", "[]")
        markPending(store, 8, clock.now)
        vault.write(SecretSlot.SIKOLA_TOKEN, Secret("8:JEBAKAN:"))
        var isForgotten = false
        assertTrue(keepEarlierAccount(store, clock, turn, SecretKeeper(vault)) { isForgotten = true })
        assertTrue(isForgotten)
        assertEquals(emptyMap(), vault.data)
        assertEquals(null, readPending(store))
        assertEquals(SessionState.EXPIRED, readSession(store).state)
        assertEquals("[]", store.get("u:7:tasks"))
        assertEquals(false, keepEarlierAccount(store, clock, turn, SecretKeeper(vault)) { error("no question was open") })
    }

    /** Whoever signs in next may be another student: nothing the campus told about this one may stay. */
    @Test
    fun theNextAccountFindsNothingOfTheEarlierOnesOtherSites() = runBlocking {
        store.set("global:currentUser", "7")
        for (key in listOf("neosia:snap:dashboard", "neosia:courseMap", "sipakamase:data", "global:neosia", "global:sipakamase")) store.set(key, "{}")
        markPending(store, 8, clock.now)
        var isForgotten = false
        assertTrue(useNewAccount(store, turn, SecretKeeper(vault), MemoryShelf()) { isForgotten = true })
        assertTrue(isForgotten)
        assertEquals(setOf("global:currentUser"), store.data.keys.toSet())
    }

    @Test
    fun manyTapsAtOnceAllCount() = runBlocking {
        store.set("global:currentUser", "7")
        val taps = List(200) { index ->
            launch(Dispatchers.Default) { assertTrue(edits.taskState { it + ("t$index" to TaskLocalState(index.toLong(), true, null, emptyList(), "")) }) }
        }
        taps.forEach { it.join() }
        assertEquals(200, readUser(store, 7, UserKeys.taskState).size)
    }

    @Test
    fun nothingIsStoredWithoutAnAccount() = runBlocking {
        assertFalse(edits.news { error("not asked") })
        store.set("global:currentUser", "7")
        store.set(ACCOUNT_PENDING_KEY, """{"userId":8}""")
        assertFalse(edits.news { error("not asked") })
        assertFalse(useNewAccount(store, turn, SecretKeeper(vault), MemoryShelf()), "a broken note never deletes data")
        assertEquals("7", store.get("global:currentUser"))
        vault.write(SecretSlot.SIKOLA_TOKEN, Secret("7:JEBAKAN:"))
        markPending(store, 8, clock.now)
        val shelf = shelf()
        assertTrue(useNewAccount(store, turn, SecretKeeper(vault), shelf))
        assertEquals(setOf(FileFolder.SKY), shelf.files.keys.map { it.first }.toSet(), "the sky is nobody's")
        assertEquals("8", store.get("global:currentUser"))
        assertEquals(emptyMap(), vault.data)
        assertFalse(useNewAccount(store, turn, SecretKeeper(vault), MemoryShelf()))
    }
}
