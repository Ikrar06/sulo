package dev.ikrar.sulo.core.write

import dev.ikrar.sulo.core.model.HandInRecord
import dev.ikrar.sulo.core.model.KeptFile
import dev.ikrar.sulo.core.model.Task
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.storage.writeUser
import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.tasks.setNote
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** What Sulo remembers of a hand-in, for the screens. */
class HandInRecordsTest {
    private val story = coreVectors("hand-in").getValue("stories").jsonArray.first { it["in"]["name"].text == "one file" }["in"]
    private val report = KeptFile("laporan.pdf", 3)
    private val photo = KeptFile("foto.jpg", 9)

    private class Kept(val store: MemoryStore) {
        val records = HandInRecords(store, StoreTurn())
        suspend fun task(): Task = readUser(store, 7, UserKeys.tasks).first { it.cmId == 4242L }
        suspend fun record(): HandInRecord? = task().let { recordOf(readUser(store, 7, UserKeys.taskState)[it.eventId.toString()], it) }
    }

    private fun kept() = Kept(MemoryStore(story["store"].jsonObject.mapValues { it.value.toString() }))

    @Test
    fun whatArrivedIsKnownAfterwards() {
        val world = WriteWorld(story)
        val step = story["steps"][0]
        world.act(step["action"], step["answers"])
        runBlocking {
            val kept = Kept(world.store)
            val record = assertNotNull(kept.record())
            assertEquals(listOf("laporan.pdf"), record.files.map { it.name })
            assertEquals(record.at, kept.task().missingSince)
        }
    }

    @Test
    fun aDraftStaysOpenAndGrows() = runBlocking {
        val kept = kept()
        kept.records.drafted(7, 4242, listOf(report), elsewhere = false, at = 100)
        assertEquals(HandInRecord(100, draft = true, elsewhere = false, listOf(report)), kept.record())
        assertNull(kept.task().missingSince)
        val both = filesTogether(kept.records.filesOf(7, 4242), listOf(photo, report.copy(size = 5)))
        assertEquals(listOf(photo, report.copy(size = 5)), both)
    }

    /** SIKOLA's own list has the last word. */
    @Test
    fun aRecordThatSikolaContradictsIsNotShown() = runBlocking {
        val kept = kept()
        kept.records.handedIn(7, 4242, listOf(report), at = 100)
        writeUser(kept.store, 7, UserKeys.tasks, readUser(kept.store, 7, UserKeys.tasks).map { it.copy(missingSince = null) })
        assertNull(kept.record())
        assertEquals(emptyList(), kept.records.filesOf(7, 4242))
    }

    @Test
    fun takenBackIsOpenAgainAndKeepsTheNote() = runBlocking {
        val kept = kept()
        val id = kept.task().eventId
        writeUser(kept.store, 7, UserKeys.taskState, setNote(emptyMap(), id, "bab 3"))
        kept.records.handedIn(7, 4242, listOf(report), at = 100)
        kept.records.takenBack(7, 4242)
        assertNull(kept.record())
        assertNull(kept.task().missingSince)
        assertEquals("bab 3", readUser(kept.store, 7, UserKeys.taskState).getValue("$id").note)
    }
}
