package dev.ikrar.sulo.core.practice

import dev.ikrar.sulo.core.check.CheckCause
import dev.ikrar.sulo.core.json.asInteger
import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.model.Change
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.model.SyncResult
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.platform.PickedFile
import dev.ikrar.sulo.core.request.MoodleCalls
import dev.ikrar.sulo.core.request.NativeLimits
import dev.ikrar.sulo.core.request.SikolaGate
import dev.ikrar.sulo.core.secret.SecretKeeper
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.support.MemoryVault
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.sync.SikolaReads
import dev.ikrar.sulo.core.token.SikolaToken
import dev.ikrar.sulo.core.write.HandInAnswer
import dev.ikrar.sulo.core.write.HandInOrder
import java.security.SecureRandom
import kotlin.test.Test
import kotlin.test.assertEquals

/** The panel plays the lecturer and a fellow student in a real Moodle; the check runs in the background after each step. */
class PracticeNewsTest {
    private class Watcher(private val phone: Phone) {
        private val gate = SikolaGate(Scheduler(phone.session, phone.store, phone.clock, { 1.0 }), phone.store, phone.clock, phone, NativeLimits.gateSettings())
        private val tokens = SikolaToken(gate, SecretKeeper(MemoryVault()), { ByteArray(it).also(SecureRandom()::nextBytes) }, phone.session.site)
        private val reads = SikolaReads(gate, phone.store, phone.clock, phone.turn, { 1.0 }, { "uji" }, settings = NativeLimits.gateSettings(), tokens = tokens)
        private var user = 0L
        private var known = emptySet<String>()

        suspend fun start() {
            user = tokens.obtain().userId!!
            phone.store.set("global:currentUser", "$user")
            repeat(2) { look(CheckCause.OPENED) }
        }

        suspend fun look(cause: CheckCause = CheckCause.BACKGROUND): List<Change> {
            phone.clock.ahead += 1800
            assertEquals(SyncResult.OK, reads.check(cause).status)
            val log = readUser(phone.store, user, UserKeys.changes)
            val fresh = log.filter { it.id !in known }
            known = known + fresh.map { it.id }
            return fresh.map { it.change }
        }
    }

    @Test
    fun whatTheLecturerAndTheGroupDo() = practice { admin, phone ->
        val me = "akun" to "mahasiswa1"
        fun task(name: String, kind: String) = admin.press("tugas.baru", me, "nama" to name, "tenggat" to "pekan", "jenis" to kind)["data"]["tugas"].text
        val graded = task("Uji nilai", "berkas")
        val draft = task("Uji draf", "berkas")
        val again = task("Uji ulang", "berkas")
        val commented = task("Uji komentar", "berkas")
        val flow = task("Uji alur", "berkas")
        val book = task("Uji buku", "tanpa")
        val group = task("Uji kelompok", "kelompok")
        val panelGroup = task("Uji kelompok panel", "kelompok")
        val own = task("Uji kelompok sendiri", "kelompok")
        val mate = Phone(PracticeSession("mahasiswa2").signIn()).apply {
            val id = gate.callBatch(listOf(MoodleCalls.sessionTimeRemaining())).results.first().data.asObject()!!["userid"].asInteger()!!
            allowWrites(id, group.toLong())
        }
        val watcher = Watcher(phone).apply { start() }

        val wrong = mutableListOf<String>()
        suspend fun step(what: String, vararg expected: ChangeKind, act: suspend () -> Unit) {
            act()
            val before = phone.session.requests.size
            val told = watcher.look()
            val asked = phone.session.requests.size - before
            val twice = watcher.look()
            println("$what: ${told.map { "${it.kind} ${it.name}" }}, $asked requests" + if (twice.isEmpty()) "" else ", AGAIN ${twice.map { "${it.kind} ${it.name}" }}")
            if (told.map { it.kind }.sorted() != expected.sorted() || twice.isNotEmpty()) wrong += what
            // The mark and the comment themselves stay out of every change.
            if (told.any { change -> SECRET_WORDS.any { it in change.toString() } }) wrong += "$what: says too much"
        }
        fun press(action: String, cmId: String, vararg options: Pair<String, String>) = { admin.press(action, me, "tugas" to cmId, *options); Unit }

        step("nothing") {}
        step("the student hands in") { listOf(graded, draft, again, commented, flow).forEach { press("tugas.kumpulkan", it)() } }
        step("grade", ChangeKind.GRADE, act = press("nilai.beri", graded, "nilai" to "83.25", "komentar" to "JEBAKAN kata dosen"))
        step("grade changed", ChangeKind.GRADE_CHANGED, act = press("nilai.ubah", graded, "nilai" to "91.75"))
        step("grade hidden", act = press("nilai.sembunyikan", graded, "keadaan" to "sembunyi"))
        step("comment only", ChangeKind.COMMENT, act = press("nilai.komentar", commented, "komentar" to "JEBAKAN kata dosen"))
        step("grade held back", act = press("nilai.alur", flow, "langkah" to "tahan", "nilai" to "83.25"))
        step("grade released", ChangeKind.GRADE, act = press("nilai.alur", flow, "langkah" to "rilis"))
        step("grade in the grade book", ChangeKind.GRADE, act = press("nilai.buku_nilai", book, "nilai" to "83.25"))
        step("back to draft", ChangeKind.RETURNED, act = press("tugas.ke_draf", draft))
        step("hand in again", ChangeKind.RETURNED, act = press("tugas.kumpul_ulang", again))
        step("a fellow student hands in", ChangeKind.GROUP_HANDED_IN, act = press("tugas.teman_kumpul", panelGroup))
        step("a fellow student hands in on the page itself", ChangeKind.GROUP_HANDED_IN) { mate.handIn(group.toLong()) }
        step("the student hands in for the group") {
            phone.store.set("global:remoteConfig", """{"enabled":true,"minIntervalMinutes":180,"message":"","fetchedAt":0,"write":{"submit":{"enabled":true}}}""")
            phone.handIn(own.toLong())
        }
        step("announcement", ChangeKind.ANNOUNCEMENT) { admin.press("forum.pengumuman", me, "judul" to "Uji pengumuman", "isi" to "Kelas pindah ruang") }
        step("a fellow student writes in a forum") { admin.press("forum.kiriman_teman", me) }
        assertEquals(emptyList(), wrong.toList())
    }

    private suspend fun Phone.handIn(cmId: Long) {
        val bytes = "%PDF-1.4\n% uji inti Sulo\n%%EOF\n".toByteArray()
        session.files = mapOf("r" to bytes)
        clock.ahead += 900
        assertEquals(HandInAnswer.HandedIn, writes.handIn(cmId, HandInOrder(listOf(PickedFile("laporan.pdf", "application/pdf", bytes.size.toLong(), "r")))))
    }

    private companion object {
        val SECRET_WORDS = listOf("83.25", "83,25", "91.75", "91,75", "JEBAKAN")
    }
}
