package dev.ikrar.sulo.core.practice

import dev.ikrar.sulo.core.json.asInteger
import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.platform.PickedFile
import dev.ikrar.sulo.core.request.MoodleCalls
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.tasks.OwnTask
import dev.ikrar.sulo.core.write.FileCheck
import dev.ikrar.sulo.core.write.HandInKind
import dev.ikrar.sulo.core.write.HandInResult
import dev.ikrar.sulo.core.write.OwnTaskEdit
import dev.ikrar.sulo.core.write.PrepareKind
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

    private suspend fun handIn(phone: Phone, cmId: Long, name: String = "laporan akhir é.pdf"): HandInResult {
        phone.session.files = mapOf("r" to bytes)
        phone.clock.ahead += 900
        return phone.writes.handIn(cmId, PickedFile(name, "application/pdf", bytes.size.toLong(), "r"))
    }

    @Test
    fun handsInOneFile() = practice { admin, phone ->
        val cmId = newTask(admin, "jenis" to "berkas")
        val five = newTask(admin, "jenis" to "lima")
        val text = newTask(admin, "jenis" to "teks")
        signedIn(phone, cmId, five, text)
        val ready = phone.writes.prepareHandIn(cmId)
        println("prepare: ${ready.kind} ${ready.why} ${ready.form?.copy(clientId = "x")}")
        assertEquals(PrepareKind.READY, ready.kind)
        assertEquals(PrepareKind.UNSUPPORTED, phone.writes.prepareHandIn(text).kind)

        assertEquals(HandInResult(HandInKind.SUBMITTED), handIn(phone, cmId))
        val proof = proof(admin, cmId)
        println("proof: $proof")
        assertEquals("submitted", proof["status"].text)
        assertEquals(listOf(sha1(bytes)), proof["berkas"].jsonArray.map { it["sidik"].text })
        println("second file into a one-file task: ${handIn(phone, cmId, "lain.pdf")}")

        assertEquals(HandInKind.SUBMITTED, handIn(phone, five).kind)
        assertEquals(HandInKind.EXISTS, handIn(phone, five).kind)
        assertEquals(HandInKind.SUBMITTED, handIn(phone, five, "kedua.pdf").kind)
        assertEquals(2, proof(admin, five)["berkas"].jsonArray.size)
        println("another kind: ${handIn(phone, five, "program.exe")}")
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
