package dev.ikrar.sulo.core.practice

import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.model.ClientRefusal
import dev.ikrar.sulo.core.model.RequestSource
import dev.ikrar.sulo.core.request.BACKOFF_KEY
import dev.ikrar.sulo.core.request.MoodleCalls
import dev.ikrar.sulo.core.request.OutcomeKind
import dev.ikrar.sulo.core.request.RequestOptions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

class PracticeGateTest {
    private val who = listOf(MoodleCalls.sessionTimeRemaining())

    @Test
    fun readsOneAtATime() = practice { _, phone ->
        val all = who + MoodleCalls.calendarActionEvents(phone.clock.nowSeconds()) + MoodleCalls.enrolledCourses()
        val first = phone.gate.callBatch(all)
        assertEquals(OutcomeKind.OK, first.kind, first.logLine)
        assertTrue(first.results.all { it.isOk })
        assertEquals(setOf("userid", "timeremaining"), first.results[0].data.asObject()!!.keys)
        val quiet = RequestOptions(RequestSource.ASSIGN)
        val kinds = coroutineScope { List(12) { async { if (it % 2 == 0) phone.gate.callBatch(who, quiet) else phone.gate.fetchPage("/my/", quiet) } }.awaitAll() }
        assertEquals(listOf(OutcomeKind.OK), kinds.map { it.kind }.distinct())
    }

    @Test
    fun troubleIsNamedAndLeavesSikolaAlone() = practice { admin, phone ->
        suspend fun during(vararg trouble: Pair<String, String>): String {
            admin.press("gangguan.nyalakan", *trouble, "lingkup" to "semua", "kali" to "0")
            phone.store.remove(listOf(BACKOFF_KEY))
            phone.clock.ahead += 900
            val outcome = phone.gate.callBatch(who)
            admin.press("gangguan.matikan")
            return outcome.logLine + " " + outcome.detail.orEmpty()
        }
        for (code in listOf("500", "502", "503", "429")) {
            assertEquals("http_error $code ", during("jenis" to "error", "kode" to code))
            assertEquals(ClientRefusal.BACKING_OFF, phone.gate.callBatch(who).refusal)
        }
        println("cut off: ${during("jenis" to "potong")}")
        println("maintenance: ${during("jenis" to "perawatan")}")
        println("lost: ${during("jenis" to "hilang")}")
        println("login page: ${during("jenis" to "masuk")}, ended ${phone.ended}")
        phone.store.remove(listOf("global:session"))
        assertEquals("ok ", during("jenis" to "lambat", "detik" to "2"))
        assertEquals("timeout ", during("jenis" to "lambat", "detik" to "40"))
    }

    @Test
    fun anEndedSessionIsAskedTwiceThenLeftAlone() = practice { admin, phone ->
        assertEquals(OutcomeKind.OK, phone.gate.callBatch(who).kind)
        admin.press("sesi.akhiri", "akun" to "mahasiswa1")
        val before = phone.session.requests.size
        val outcome = phone.gate.callBatch(who)
        assertEquals(OutcomeKind.LOGIN_REQUIRED, outcome.kind, outcome.logLine)
        assertEquals(2, phone.session.requests.size - before)
        println("ended: ${phone.ended}")
        assertEquals(1, phone.ended.size)
        assertEquals(ClientRefusal.SESSION_EXPIRED, phone.gate.callBatch(who).refusal)
        assertEquals(2, phone.session.requests.size - before)
    }
}
