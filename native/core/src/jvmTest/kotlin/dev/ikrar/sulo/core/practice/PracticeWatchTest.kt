package dev.ikrar.sulo.core.practice

import dev.ikrar.sulo.core.model.RequestSource
import dev.ikrar.sulo.core.model.SyncResult
import dev.ikrar.sulo.core.model.SyncTrigger
import dev.ikrar.sulo.core.request.GateOutcome
import dev.ikrar.sulo.core.request.OutcomeKind
import dev.ikrar.sulo.core.request.RequestOptions
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.sync.SyncRequest
import dev.ikrar.sulo.core.watch.EMPTY_MEMORY
import dev.ikrar.sulo.core.watch.NewsKind
import dev.ikrar.sulo.core.watch.WatchAnswer
import dev.ikrar.sulo.core.watch.WatchFindings
import dev.ikrar.sulo.core.watch.WatchMemory
import dev.ikrar.sulo.core.watch.WatchPlan
import dev.ikrar.sulo.core.watch.applyWatchAnswers
import dev.ikrar.sulo.core.watch.findNews
import dev.ikrar.sulo.core.watch.markChangesHandled
import dev.ikrar.sulo.core.watch.pickRadar
import dev.ikrar.sulo.core.watch.readWatchPlan
import dev.ikrar.sulo.core.watch.watchAnswer
import dev.ikrar.sulo.core.watch.watchCalls
import dev.ikrar.sulo.core.watch.watchNotices
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Background checks with a real Moodle while the app is closed, and the app opened after them. */
class PracticeWatchTest {
    private class Check(val outcome: GateOutcome, val found: WatchFindings?, val answer: WatchAnswer?)

    private suspend fun Phone.ready(): WatchPlan {
        clock.ahead += 900
        assertEquals(SyncResult.OK, reads.sync(SyncRequest(SyncTrigger.MANUAL)).status)
        markChangesHandled(store, turn, clock.nowSeconds())
        return assertNotNull(readWatchPlan(store, clock.nowSeconds(), isSwitchedOn = true, isConnected = true))
    }

    private suspend fun Phone.check(plan: WatchPlan, memory: WatchMemory, withRadar: Boolean = false): Check {
        clock.ahead += 1200
        val now = clock.nowSeconds()
        val radarIds = if (withRadar) pickRadar(plan.radar.courseIds, cursor = 0).courseIds else emptyList()
        val outcome = gate.callBatch(watchCalls(plan, now, radarIds), RequestOptions(RequestSource.WATCH, keepSession = true))
        val found = if (outcome.kind == OutcomeKind.OK) findNews(plan, memory, now, outcome.results, radarIds) else null
        return Check(outcome, found, watchAnswer(now, now, radarIds, outcome))
    }

    @Test
    fun aNewTaskIsToldOnceByTheWorkerAndKeptByTheApp() = practice { admin, phone ->
        val plan = phone.ready()
        val quiet = phone.check(plan, EMPTY_MEMORY)
        assertEquals(emptyList(), assertNotNull(quiet.found).news, "nothing happened yet")

        admin.press("tugas.baru", "akun" to "mahasiswa1", "nama" to "Uji pantau", "tenggat" to "besok", "jenis" to "berkas")
        val first = phone.check(plan, quiet.found.memory)
        val found = assertNotNull(first.found)
        println("found ${found.news.map { "${it.kind} ${it.name}" }}")
        assertEquals(listOf(NewsKind.TASK_ADDED), found.news.map { it.kind })
        val notice = watchNotices(plan.copy(quiet = plan.quiet.copy(enabled = false)), found.news, emptyList(), phone.clock.nowSeconds(), 600).send.single()
        assertEquals("Uji pantau", notice.name)
        assertNotNull(notice.courseName)
        assertEquals(emptyList(), phone.check(plan, found.memory).found?.news, "told once")

        val applied = applyWatchAnswers(phone.store, phone.clock, phone.turn, { 1.0 }, listOfNotNull(first.answer, quiet.answer))
        assertEquals(listOf(SyncResult.OK, SyncResult.OK), applied.map { it.outcome?.status })
        val user = assertNotNull(currentUser(phone.store))
        val task = readUser(phone.store, user, UserKeys.tasks).single { it.name == "Uji pantau" }
        val entry = readUser(phone.store, user, UserKeys.changes).single { it.change.eventId == task.eventId }
        assertEquals(found.news.single().key, entry.id, "one name for one piece of news")
        assertTrue(markChangesHandled(phone.store, phone.turn, phone.clock.nowSeconds()) > 0)
        println("requests ${phone.session.requests.size}")
    }

    @Test
    fun manyThingsAtOnce() = practice { admin, phone ->
        val plan = phone.ready()
        admin.press("skenario.semua_kabar", "akun" to "mahasiswa1")
        val found = assertNotNull(phone.check(plan, EMPTY_MEMORY).found)
        println("everything: ${found.news.map { "${it.kind} ${it.name}" }}")
        assertTrue(found.news.size > 1)
    }

    /** Moodle writes the ids of activities as text; the worker of 1.2.0 took only numbers and said nothing. */
    @Test
    fun newMaterialIsToldFromTheBackground() = practice { admin, phone ->
        val plan = phone.ready()
        admin.press("skenario.semua_kabar", "akun" to "mahasiswa1")
        val check = phone.check(plan, EMPTY_MEMORY, withRadar = true)
        val found = assertNotNull(check.found)
        val told = found.news.filter { it.kind == NewsKind.MATERIAL || it.kind == NewsKind.TASK_ACTIVITY }
        println("from the courses: ${told.map { "${it.kind} ${it.name}" }}")
        assertTrue(told.any { it.kind == NewsKind.MATERIAL })
        val again = assertNotNull(phone.check(plan, found.memory, withRadar = true).found)
        assertEquals(emptyList(), again.news, "told once")

        applyWatchAnswers(phone.store, phone.clock, phone.turn, { 1.0 }, listOfNotNull(check.answer))
        val kept = readUser(phone.store, assertNotNull(currentUser(phone.store)), UserKeys.changes).map { it.id }
        // The log adds the time, so an activity that went and came back is new again.
        for (news in told) assertTrue(kept.any { it.startsWith("${news.key}:") }, "the app keeps ${news.key}")
    }

    @Test
    fun anEndedSessionSaysNothing() = practice { admin, phone ->
        val plan = phone.ready()
        admin.press("sesi.akhiri", "akun" to "mahasiswa1")
        val check = phone.check(plan, EMPTY_MEMORY)
        assertEquals(OutcomeKind.LOGIN_REQUIRED, check.outcome.kind)
        assertEquals(null, check.answer)
        assertEquals(1, phone.ended.size)
    }
}
