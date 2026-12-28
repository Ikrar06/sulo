package dev.ikrar.sulo.core.practice

import dev.ikrar.sulo.core.check.CheckCause
import dev.ikrar.sulo.core.model.SyncResult
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.request.*
import dev.ikrar.sulo.core.secret.SecretKeeper
import dev.ikrar.sulo.core.storage.*
import dev.ikrar.sulo.core.support.*
import dev.ikrar.sulo.core.sync.SikolaReads
import dev.ikrar.sulo.core.token.SikolaToken
import java.security.SecureRandom
import kotlin.test.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*

/**
 * Reading must leave nothing behind on SIKOLA. Moodle writes an empty hand-in down for whoever asks where their work
 * stands, so the rows are counted before and after. Only reads, without the panel.
 */
class PracticeNothingWrittenTest {
    @Test
    fun aCheckWritesNoHandIns(): Unit = runBlocking {
        val session = PracticeSession("mahasiswa3").signIn(opensDashboard = false)
        val phone = Phone(session)
        val gate = SikolaGate(Scheduler(session, phone.store, phone.clock, { 1.0 }), phone.store, phone.clock, phone, NativeLimits.gateSettings())
        val tokens = SikolaToken(gate, SecretKeeper(MemoryVault()), { ByteArray(it).also(SecureRandom()::nextBytes) }, session.site)
        val reads = SikolaReads(gate, phone.store, phone.clock, phone.turn, { 1.0 }, { "uji" }, settings = NativeLimits.gateSettings(), tokens = tokens)
        val user = tokens.obtain().userId!!
        phone.store.set("global:currentUser", "$user")
        val ids = tokens.callBatch(listOf(MoodleCalls.enrolledCourses())).results[0].data!!["courses"].jsonArray.map { it["id"].jsonPrimitive.long }
        suspend fun rows() = tokens.callBatch(ids.map { MoodleCalls.updatesSince(it, 1) }).results.flatMap { it.data!!["instances"].jsonArray }.flatMap { i -> i["updates"].jsonArray.filter { it["name"].jsonPrimitive.content == "submissions" }.map { i["id"].toString() + it.jsonObject["itemids"] } }
        val before = rows()
        assertEquals(SyncResult.OK, reads.check(CheckCause.OPENED).status)
        writeUser(phone.store, user, UserKeys.courses, readUser(phone.store, user, UserKeys.courses).map { it.copy(activePin = true) })
        phone.clock.ahead += 3600
        assertEquals(SyncResult.OK, reads.check(CheckCause.OPENED).status)
        val notes = readUser(phone.store, user, UserKeys.newsNotes)
        assertEquals(before, rows())
        assertTrue(notes.forums.isNotEmpty() && notes.grades.isNotEmpty())
    }
}
