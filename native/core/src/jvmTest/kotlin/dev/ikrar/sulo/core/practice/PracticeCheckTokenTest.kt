package dev.ikrar.sulo.core.practice

import dev.ikrar.sulo.core.check.CheckCause
import dev.ikrar.sulo.core.courses.activeCourseIds
import dev.ikrar.sulo.core.model.SyncResult
import dev.ikrar.sulo.core.model.SyncTrigger
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.platform.coreJson
import dev.ikrar.sulo.core.request.NativeLimits
import dev.ikrar.sulo.core.request.SikolaGate
import dev.ikrar.sulo.core.secret.SecretKeeper
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.storage.writeUser
import dev.ikrar.sulo.core.support.MemoryVault
import dev.ikrar.sulo.core.sync.SikolaReads
import dev.ikrar.sulo.core.sync.SyncRequest
import dev.ikrar.sulo.core.token.SikolaToken
import dev.ikrar.sulo.core.token.TokenResultKind
import java.security.SecureRandom
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString

/** Only reads, without the panel: nothing on the server changes, and nothing has to be put back. */
class PracticeCheckTokenTest {
    @Test
    fun theTokenSeesWhatTheOldRadarSaw() = runBlocking {
        val session = PracticeSession("mahasiswa2").signIn()
        val phone = Phone(session)
        val gate = SikolaGate(Scheduler(session, phone.store, phone.clock, { 1.0 }), phone.store, phone.clock, phone, NativeLimits.gateSettings())
        val tokens = SikolaToken(gate, SecretKeeper(MemoryVault()), { ByteArray(it).also(SecureRandom()::nextBytes) }, session.site)
        val reads = SikolaReads(gate, phone.store, phone.clock, phone.turn, { 1.0 }, { "uji" }, settings = NativeLimits.gateSettings(), tokens = tokens)
        val got = tokens.obtain()
        assertEquals(TokenResultKind.SAVED, got.kind, got.why)
        val user = got.userId!!

        // The old way: the web session, the course structures and the grade pages.
        assertEquals(SyncResult.OK, reads.sync(SyncRequest(SyncTrigger.MANUAL)).status)
        writeUser(phone.store, user, UserKeys.courses, readUser(phone.store, user, UserKeys.courses).map { it.copy(activePin = true) })
        phone.clock.ahead += 3600
        assertEquals(SyncResult.OK, reads.sync(SyncRequest(SyncTrigger.MANUAL)).status)
        phone.clock.ahead += 3600
        reads.sweepGrades()
        val structures = structures(phone, user)
        val tasks = readUser(phone.store, user, UserKeys.tasks).map { listOf(it.eventId, it.cmId, it.name, it.dueAt, it.url, it.missingSince != null) }
        val grades = grades(phone, user)
        val news = readUser(phone.store, user, UserKeys.changes)
        assertEquals(activeCourseIds(readUser(phone.store, user, UserKeys.courses)).size, structures.size)
        assertTrue(structures.size > 1 && grades.isNotEmpty())

        // The new way, without any cookie.
        session.dropCookies()
        phone.store.set("global:session", """{"state":"EXPIRED","userId":$user,"checkedAt":1,"expiredAt":1}""")
        phone.clock.ahead += 3600
        val before = session.requests.size
        assertEquals(SyncResult.OK, reads.check(CheckCause.OPENED).status)
        assertEquals(structures, structures(phone, user))
        assertEquals(tasks, readUser(phone.store, user, UserKeys.tasks).map { listOf(it.eventId, it.cmId, it.name, it.dueAt, it.url, it.missingSince != null) })
        assertEquals(grades, grades(phone, user))
        assertEquals(coreJson.encodeToString(news), coreJson.encodeToString(readUser(phone.store, user, UserKeys.changes)), "the change of way is no news")
        val whole = session.requests.size - before

        phone.clock.ahead += 3600
        val quiet = session.requests.size
        assertEquals(SyncResult.OK, reads.check(CheckCause.BACKGROUND).status)
        println("courses ${structures.size}, activities ${structures.values.sumOf { it.size }}, grades ${grades.size}; whole check $whole requests, quiet check ${session.requests.size - quiet}")
        assertEquals(1, session.requests.size - quiet)
        assertTrue(session.most.get() <= 1)
    }

    private suspend fun structures(phone: Phone, user: Long) = readUser(phone.store, user, UserKeys.snapshots).mapValues { (_, course) ->
        course.items.mapValues { (_, item) -> item.copy(firstSeenAt = 0) }.toSortedMap()
    }

    /** What stands for the grade, without the highest mark: the page does not always say it. */
    private suspend fun grades(phone: Phone, user: Long) =
        readUser(phone.store, user, UserKeys.taskGrades).mapValues { (_, entry) -> entry.grade?.let { listOf(it.kind, it.text, it.got) } }.toSortedMap()
}
