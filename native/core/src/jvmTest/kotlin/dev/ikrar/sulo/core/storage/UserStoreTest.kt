package dev.ikrar.sulo.core.storage

import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.write.SikolaWrites
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class UserStoreTest {
    private val writes = SikolaWrites(noCompletion = listOf(1), calendar = emptyMap())

    @Test
    fun anotherAccountStartsEmpty() = runBlocking {
        val store = MemoryStore()
        assertFalse(switchUser(store, 7))
        writeUser(store, 7, UserKeys.sikolaWrites, writes)
        assertFalse(switchUser(store, 7))
        assertEquals(writes, readUser(store, 7, UserKeys.sikolaWrites))
        assertTrue(switchUser(store, 70))
        assertEquals(setOf(CURRENT_USER_KEY), store.data.keys)
        assertEquals(70, currentUser(store))
    }

    @Test
    fun aLateWriteOfThePreviousAccountIsDropped() = runBlocking {
        val store = MemoryStore(mapOf(CURRENT_USER_KEY to "70"))
        assertFalse(writeUserIfCurrent(store, 7, UserKeys.sikolaWrites, writes))
        assertTrue(writeUserIfCurrent(store, 70, UserKeys.sikolaWrites, writes))
        assertEquals(setOf(CURRENT_USER_KEY, "u:70:sikolaWrites"), store.data.keys)
    }

    @Test
    fun onlyTheNamedAccountsAreKept() = runBlocking {
        val store = MemoryStore(listOf("u:7:tasks", "u:70:tasks", "u:8:tasks", "global:x").associateWith { "[]" } + (CURRENT_USER_KEY to "7"))
        assertEquals(listOf("u:70:tasks"), pruneOrphanUserKeys(store, listOf(8, null)))
        assertEquals(setOf("u:7:tasks", "u:8:tasks", "global:x", CURRENT_USER_KEY), store.data.keys)
    }

    /** The user's notes are never lost to a default written over them. */
    @Test
    fun whatCannotBeReadIsPutAside() = runBlocking {
        val store = MemoryStore(mapOf("u:7:tasks" to """{"odd":true}""", "u:7:changes" to "null"))
        assertEquals(emptyList(), readUser(store, 7, UserKeys.tasks))
        assertEquals("""{"odd":true}""", store.data["u:7:tasks.unreadable"])
        assertEquals(emptyList(), readUser(store, 7, UserKeys.changes))
        assertEquals(3, store.data.size)
    }
}
