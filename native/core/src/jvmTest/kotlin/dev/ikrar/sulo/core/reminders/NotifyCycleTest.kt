package dev.ikrar.sulo.core.reminders

import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.long
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.runBlocking

private const val NOW = 1_794_535_200L

class NotifyCycleTest {
    private val news = (1..4).joinToString(",", "[", "]") {
        """{"id":"n$it","at":$NOW,"change":{"kind":"added","courseId":$it,"cmId":$it,"module":"page","name":"Bab","url":null,"since":1},"notify":true,"seen":false,"opens":0}"""
    }
    private val threeCourses = news.replace("\"courseId\":4", "\"courseId\":3")
    private val store = MemoryStore(mapOf("global:currentUser" to "7", "u:7:changes" to threeCourses))
    private val request = CycleRequest(NOW, "Asia/Makassar", CampusDates())

    @Test
    fun theKeysAreStoredBeforeAnythingIsShown() = runBlocking {
        runNotifyCycle(store, StoreTurn(), request) { _, _ -> assertNotNull(store.json("u:7:notified")["c:n1"]) }
        assertEquals(3, readShownLog(store).size)
        val again = runNotifyCycle(store, StoreTurn(), request) { _, _ -> error("told twice") }
        assertEquals(emptyList(), again.shown)
    }

    @Test
    fun anotherAccountStopsTheRest() = runBlocking {
        val shown = mutableListOf<String>()
        val result = runNotifyCycle(store, StoreTurn(), request) { id, _ -> shown += id; store.set("global:currentUser", "8") }
        assertEquals(1, shown.size)
        assertEquals(CycleResult(null, listOf(NoticeKind.NEWS)), result)
    }

    @Test
    fun aScheduledPlanIsRemembered() = runBlocking {
        notePlanScheduled(store, StoreTurn(), NOW, NOW + 7)
        assertEquals(NOW, store.json("u:7:notified")["meta:cycle"].long)
        assertEquals(NOW + 7, store.json("u:7:notified")["meta:covered"].long)
    }

    @Test
    fun aBrokenLogEntryIsLeftOut() = runBlocking {
        store.set("global:notifyLog", """[{"at":5,"kind":"task","stage":"60"},{"at":"x","kind":"task"},{"at":5,"kind":"lain"},7]""")
        assertEquals(listOf(ShownEntry(5, "task", "60")), readShownLog(store))
        store.set("global:notifyLog", "{}")
        assertEquals(emptyList(), readShownLog(store))
    }
}
