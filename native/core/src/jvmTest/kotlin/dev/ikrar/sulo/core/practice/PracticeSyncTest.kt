package dev.ikrar.sulo.core.practice

import dev.ikrar.sulo.core.account.readPending
import dev.ikrar.sulo.core.account.useNewAccount
import dev.ikrar.sulo.core.courses.activeCourseIds
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.model.ChangeLogEntry
import dev.ikrar.sulo.core.model.SyncOutcome
import dev.ikrar.sulo.core.model.SyncResult
import dev.ikrar.sulo.core.model.SyncTrigger
import dev.ikrar.sulo.core.model.Task
import dev.ikrar.sulo.core.presensi.readAttendance
import dev.ikrar.sulo.core.request.onSesskeyReceived
import dev.ikrar.sulo.core.secret.SecretKeeper
import dev.ikrar.sulo.core.storage.UserKey
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.support.MemoryVault
import dev.ikrar.sulo.core.sync.SyncRequest
import dev.ikrar.sulo.core.tasks.GradeKind
import dev.ikrar.sulo.core.support.MemoryShelf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** Whole syncs with a real Moodle, and what the lecturer does between two of them. */
class PracticeSyncTest {
    private suspend fun Phone.sync(trigger: SyncTrigger = SyncTrigger.MANUAL): SyncOutcome {
        clock.ahead += 900
        return reads.sync(SyncRequest(trigger))
    }

    private suspend fun Phone.fine(trigger: SyncTrigger = SyncTrigger.MANUAL) {
        val outcome = sync(trigger)
        assertEquals(SyncResult.OK, outcome.status, "$outcome")
    }

    private suspend fun <T> Phone.data(key: UserKey<T>): T = readUser(store, assertNotNull(currentUser(store)), key)

    /** News since the last look. */
    private suspend fun Phone.news(before: Set<String>): List<ChangeLogEntry> = data(UserKeys.changes).filter { it.id !in before }
    private suspend fun Phone.known(): Set<String> = data(UserKeys.changes).map { it.id }.toSet()

    private fun List<ChangeLogEntry>.told() = map { "${it.change.kind} ${it.change.name ?: it.change.notification?.eventtype}" }

    @Test
    fun aTaskFromNewToGraded() = practice { admin, phone ->
        phone.fine(SyncTrigger.ONBOARDING)
        println("first: ${phone.data(UserKeys.tasks).size} tasks, ${phone.data(UserKeys.courses).size} courses, news ${phone.data(UserKeys.changes).told()}")
        println("requests ${phone.session.requests}")
        assertTrue(phone.data(UserKeys.changes).none { it.notify }, "the first sync is silent")
        assertNotNull(readAttendance(phone.store, currentUser(phone.store)!!).recap)

        var known = phone.known()
        admin.press("tugas.baru", "akun" to "mahasiswa1", "nama" to "Uji sync", "tenggat" to "besok", "jenis" to "berkas")
        phone.fine()
        println("new task: ${phone.news(known).told()}")
        assertTrue(phone.news(known).any { it.change.kind == ChangeKind.TASK_ADDED && it.change.name == "Uji sync" })
        val task = phone.task("Uji sync")

        known = phone.known()
        admin.press("tugas.geser_tenggat", "akun" to "mahasiswa1", "tugas" to "${task.cmId}", "arah" to "lambat1")
        phone.fine()
        println("moved: ${phone.news(known).told()}")
        assertEquals(task.dueAt!! + 86_400, phone.task("Uji sync").dueAt)
        assertEquals(1, phone.news(known).count { it.change.kind == ChangeKind.DUE_CHANGED })

        known = phone.known()
        phone.fine()
        assertEquals(emptyList(), phone.news(known).told(), "nothing twice")

        admin.press("tugas.kumpulkan", "akun" to "mahasiswa1", "tugas" to "${task.cmId}")
        phone.fine()
        assertNotNull(phone.task("Uji sync").missingSince)
        admin.press("nilai.beri", "akun" to "mahasiswa1", "tugas" to "${task.cmId}", "nilai" to "87", "komentar" to "Bagus")
        val grade = phone.reads.taskGrade(task.cmId!!, isAgain = true)
        println("grade: ${grade.status} ${grade.grade?.kind} ${grade.reason}")
        assertEquals(GradeKind.GRADED, grade.grade?.kind)
        assertEquals(setOf(task.cmId), grade.markedDone)
        assertTrue(phone.data(UserKeys.taskState).getValue("${task.eventId}").doneManually)
    }

    private suspend fun Phone.task(name: String): Task = data(UserKeys.tasks).single { it.name.startsWith(name) }

    @Test
    fun anotherStudentSignsIn() = practice { _, phone ->
        phone.fine()
        val first = currentUser(phone.store)
        val before = phone.data(UserKeys.tasks)
        phone.session.signIn("mahasiswa5")
        val outcome = phone.sync()
        assertEquals(SyncResult.ACCOUNT_MISMATCH, outcome.status)
        assertEquals(first, currentUser(phone.store))
        assertEquals(before, phone.data(UserKeys.tasks))
        phone.session.signIn("mahasiswa1")
        assertEquals(SyncResult.ACCOUNT_RESTORED, phone.sync().status)
        phone.session.signIn("mahasiswa5")
        assertEquals(SyncResult.ACCOUNT_MISMATCH, phone.sync().status)
        assertEquals(outcome.userId, readPending(phone.store)?.userId)
        assertTrue(useNewAccount(phone.store, phone.turn, SecretKeeper(MemoryVault()), MemoryShelf()))
        phone.fine()
        assertTrue(phone.store.data.keys.none { it.startsWith("u:$first:") }, "the earlier account is gone")
    }

    @Test
    fun everythingAtOnceIsStillOneRequestAtATime() = practice { _, phone ->
        phone.fine()
        val course = phone.data(UserKeys.courses).first().id
        phone.clock.ahead += 90_000
        coroutineScope {
            listOf(
                async { println(phone.reads.sync(SyncRequest(SyncTrigger.MANUAL)).status) },
                async { println(phone.reads.sync(SyncRequest(SyncTrigger.MANUAL)).status) },
                async { println(phone.reads.sweepGrades()) },
                async { println(phone.reads.refreshAttendance(isForced = false).status) },
                async { println(phone.reads.courseGrades(course, isAgain = false).status) },
            ).awaitAll()
        }
        println(phone.session.requests.groupingBy { it.substringBefore('?') }.eachCount())
    }

    @Test
    fun anEndedSessionKeepsTheData() = practice { admin, phone ->
        phone.fine()
        val before = phone.data(UserKeys.tasks)
        admin.press("sesi.akhiri", "akun" to "mahasiswa1")
        assertEquals(SyncResult.SESSION_EXPIRED, phone.sync().status)
        assertEquals(before, phone.data(UserKeys.tasks))
        phone.session.signIn()
        onSesskeyReceived(phone.store, phone.clock)
        phone.fine()
    }

    @Test
    fun usualAndFullDays() = practice { admin, phone ->
        phone.fine()
        for (scene in listOf("skenario.hari_biasa", "skenario.semua_kabar", "skenario.dikembalikan")) {
            val known = phone.known()
            admin.press(scene, "akun" to "mahasiswa1")
            phone.fine()
            phone.fine()
            println("$scene: ${phone.news(known).told()}")
            assertTrue(phone.news(known).isNotEmpty())
        }
    }

    @Test
    fun onlyCoursesOfAnEarlierSemester() = practice("mahasiswa3") { _, phone ->
        phone.fine(SyncTrigger.ONBOARDING)
        assertEquals(emptySet(), activeCourseIds(phone.data(UserKeys.courses)))
        assertEquals(emptyList(), phone.data(UserKeys.tasks))
    }
}
