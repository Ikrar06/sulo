package dev.ikrar.sulo.core.practice

import dev.ikrar.sulo.core.json.asInteger
import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.platform.PickedFile
import dev.ikrar.sulo.core.request.MoodleCalls
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.tasks.OwnTask
import dev.ikrar.sulo.core.write.HandInAnswer
import dev.ikrar.sulo.core.write.HandInOrder
import dev.ikrar.sulo.core.write.HandInProblem
import dev.ikrar.sulo.core.write.OwnTaskEdit
import dev.ikrar.sulo.core.write.WithdrawAnswer
import dev.ikrar.sulo.core.write.WriteResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.jsonArray

class PracticeWriteTest {
    private val bytes = "%PDF-1.4\n% uji inti Sulo\n%%EOF\n".toByteArray()

    private fun newTask(admin: PracticeSession, vararg options: Pair<String, String>): Long =
        admin.press("tugas.baru", "akun" to "mahasiswa1", "nama" to "Uji inti", "tenggat" to "besok", *options)["data"]["tugas"].text.toLong()

    private fun proof(admin: PracticeSession, cmId: Long) = admin.look("bukti", "akun" to "mahasiswa1", "tugas" to "$cmId")["tugas"]

    private suspend fun signedIn(phone: Phone, vararg cmIds: Long) {
        val me = phone.gate.callBatch(listOf(MoodleCalls.sessionTimeRemaining())).results.first().data.asObject()!!["userid"].asInteger()!!
        phone.allowWrites(me, *cmIds)
    }

    private suspend fun handIn(phone: Phone, cmId: Long, vararg names: String = arrayOf("laporan akhir é.pdf"), drop: List<String> = emptyList()): HandInAnswer {
        phone.session.files = mapOf("r" to bytes)
        phone.clock.ahead += 900
        return phone.writes.handIn(cmId, HandInOrder(names.map { PickedFile(it, "application/pdf", bytes.size.toLong(), "r") }, drop))
    }

    @Test
    fun handsInOneFile() = practice { admin, phone ->
        val cmId = newTask(admin, "jenis" to "berkas")
        val five = newTask(admin, "jenis" to "lima")
        val text = newTask(admin, "jenis" to "teks")
        signedIn(phone, cmId, five, text)
        val ready = phone.writes.prepareHandIn(cmId)
        println("prepare: ${ready.problem} ${ready.prepared?.form?.copy(clientId = "x")}")
        assertEquals(null, ready.problem)
        assertEquals(HandInProblem.UNSUPPORTED, phone.writes.prepareHandIn(text).problem)

        assertEquals(HandInAnswer.HandedIn, handIn(phone, cmId))
        val proof = proof(admin, cmId)
        println("proof: $proof")
        assertEquals("submitted", proof["status"].text)
        assertEquals(listOf(sha1(bytes)), proof["berkas"].jsonArray.map { it["sidik"].text })
        println("second file into a one-file task: ${handIn(phone, cmId, "lain.pdf")}")

        assertEquals(HandInAnswer.HandedIn, handIn(phone, five))
        assertEquals(HandInAnswer.Problem(HandInProblem.EXISTS, listOf(0)), handIn(phone, five))
        assertEquals(HandInAnswer.HandedIn, handIn(phone, five, "kedua.pdf", "ketiga.pdf"))
        assertEquals(3, proof(admin, five)["berkas"].jsonArray.size)
        assertEquals(HandInAnswer.HandedIn, handIn(phone, five, "ganti.pdf", drop = listOf("kedua.pdf")))
        assertEquals(3, proof(admin, five)["berkas"].jsonArray.size)
        phone.clock.ahead += 900
        println("taken back: ${phone.writes.withdraw(five).also { assertEquals(WithdrawAnswer.WITHDRAWN, it) }}")
        assertEquals(HandInAnswer.HandedIn, handIn(phone, five))
        println("another kind: ${handIn(phone, five, "program.exe")}")
    }

    /** Every assignment here allows several attempts, so SIKOLA counts them above the status, where a group stands too. */
    @Test
    fun onlyOnesOwnWorkIsTakenBack() = practice { admin, phone ->
        for (language in listOf("id", "en")) {
            admin.press("sesi.bahasa", "akun" to "mahasiswa1", "bahasa" to language)
            phone.session.signIn()
            val own = newTask(admin, "jenis" to "berkas")
            val group = newTask(admin, "jenis" to "kelompok")
            signedIn(phone, own, group)
            for (cmId in listOf(own, group)) assertEquals(HandInAnswer.HandedIn, handIn(phone, cmId))
            phone.clock.ahead += 900
            assertEquals(WithdrawAnswer.WITHDRAWN, phone.writes.withdraw(own), language)
            assertEquals(WithdrawAnswer.GROUP, phone.writes.withdraw(group), language)
            println("$language: ${proof(admin, own)["status"]} ${proof(admin, own)["berkas"].jsonArray.size}, group ${proof(admin, group)["status"]} ${proof(admin, group)["berkas"].jsonArray.size}")
            assertEquals(0, proof(admin, own)["berkas"].jsonArray.size)
            assertEquals("submitted", proof(admin, group)["status"].text)
            assertEquals(1, proof(admin, group)["berkas"].jsonArray.size)
        }
    }

    /** SIKOLA stored the file but the answer never came: Sulo must not send it again. */
    @Test
    fun aLostAnswerIsNeverSentAgain() = practice { admin, phone ->
        val cmId = newTask(admin, "jenis" to "lima")
        signedIn(phone, cmId)
        admin.press("gangguan.nyalakan", "jenis" to "hilang", "lingkup" to "simpan", "kali" to "1")
        val result = handIn(phone, cmId)
        println("lost answer: $result")
        assertEquals(1, phone.session.requests.count { it == "POST /mod/assign/view.php" })
        assertEquals(1, phone.session.requests.count { "repository_ajax" in it })
        assertEquals(1, proof(admin, cmId)["berkas"].jsonArray.size)
    }

    @Test
    fun ticksAndCalendar() = practice { admin, phone ->
        val cmId = newTask(admin, "jenis" to "berkas")
        signedIn(phone, cmId)
        println("tick: ${phone.writes.markCompletion(cmId, true)}, untick: ${phone.writes.markCompletion(cmId, false)}")
        val now = phone.clock.nowSeconds()
        val task = OwnTask(-5, "Presentasi & laporan 50% é", dueAt = now + 86_400, createdAt = now)
        phone.clock.ahead += 900
        assertEquals(WriteResult.SENT, phone.writes.updateCalendar(OwnTaskEdit(null, task)))
        println("calendar: ${phone.store.data["u:${phone.user}:sikolaWrites"]}")
        val moved = task.copy(dueAt = now + 90_000)
        phone.clock.ahead += 900
        assertEquals(WriteResult.SENT, phone.writes.updateCalendar(OwnTaskEdit(task, moved)))
        phone.clock.ahead += 900
        assertEquals(WriteResult.SENT, phone.writes.updateCalendar(OwnTaskEdit(moved, null)))
        assertEquals("{}", phone.store.json("u:${phone.user}:sikolaWrites")["calendar"].toString())
    }
}
