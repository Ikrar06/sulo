package dev.ikrar.sulo.core.practice

import dev.ikrar.sulo.core.check.CheckCause
import dev.ikrar.sulo.core.materials.MaterialReads
import dev.ikrar.sulo.core.materials.MaterialResult
import dev.ikrar.sulo.core.materials.SavedState
import dev.ikrar.sulo.core.materials.SikolaFile
import dev.ikrar.sulo.core.materials.savedState
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.model.SyncResult
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.platform.FileFolder
import dev.ikrar.sulo.core.request.NativeLimits
import dev.ikrar.sulo.core.request.SikolaGate
import dev.ikrar.sulo.core.secret.SecretKeeper
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.support.MemoryVault
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.sync.SikolaReads
import dev.ikrar.sulo.core.tasks.TaskDetails
import dev.ikrar.sulo.core.token.SikolaToken
import java.security.SecureRandom
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What a lecturer puts up in a real Moodle: instructions, attached files and materials, all with the token alone. */
class PracticeMaterialsTest {
    @Test
    fun instructionsAndFiles() = practice { admin, phone ->
        val me = "akun" to "mahasiswa1"
        val session = phone.session
        val tasks = listOf("berkas", "lima", "teks", "tanpa").associateWith { admin.press("tugas.baru", me, "nama" to "Uji $it", "tenggat" to "pekan", "jenis" to it)["data"]["tugas"].text }
        for (kind in listOf("pdf", "folder", "tautan", "halaman")) admin.press("materi.unggah", me, "tipe" to kind, "nama" to "Uji materi $kind")

        val gate = SikolaGate(Scheduler(session, phone.store, phone.clock, { 1.0 }), phone.store, phone.clock, phone, NativeLimits.gateSettings())
        val tokens = SikolaToken(gate, SecretKeeper(MemoryVault()), { ByteArray(it).also(SecureRandom()::nextBytes) }, session.site)
        val reads = SikolaReads(gate, phone.store, phone.clock, phone.turn, { 1.0 }, { "uji" }, settings = NativeLimits.gateSettings(), tokens = tokens)
        val materials = MaterialReads(tokens, phone.store, phone.clock, phone.turn, session.shelf)
        val user = tokens.obtain().userId!!
        phone.store.set("global:currentUser", "$user")
        suspend fun look() { phone.clock.ahead += 1800; assertEquals(SyncResult.OK, reads.check(CheckCause.BACKGROUND).status) }
        suspend fun details(kind: String): TaskDetails = readUser(phone.store, user, UserKeys.taskDetails).getValue(tasks.getValue(kind))
        suspend fun told() = readUser(phone.store, user, UserKeys.changes).filter { it.change.kind == ChangeKind.TASK_TEXT }.map { it.change.name }
        repeat(2) { look() }
        session.dropCookies()

        for (kind in tasks.keys) println("$kind: ${details(kind).run { "$limits elsewhere $isElsewhere nothing $takesNothing shown $isShown, ${text.size} paragraphs, ${files.size} files" }}")
        assertEquals(listOf(1, 5), listOf("berkas", "lima").map { details(it).limits?.maxFiles })
        assertEquals(listOf(false, false, true, false), tasks.keys.map { details(it).isElsewhere })
        assertTrue(details("tanpa").takesNothing)

        val id = tasks.getValue("berkas")
        admin.press("tugas.ubah_petunjuk", me, "tugas" to id, "cara" to "teks", "teks" to "Baca bab dua, lalu tulis ringkasannya.")
        look()
        assertEquals(listOf("Uji berkas"), told())
        assertTrue(details("berkas").text.flatten().any { "ringkasannya" in it.text })
        admin.press("tugas.ubah_petunjuk", me, "tugas" to id, "cara" to "lampiran")
        look(); look()
        assertEquals(2, told().size)

        suspend fun fetch(file: SikolaFile): String {
            val got = materials.download(file)
            assertEquals(MaterialResult.OK, got.result, file.name)
            val bytes = session.shelf.read(FileFolder.MATERIALS, got.name!!)!!
            println("${file.name}: ${bytes.size} bytes of ${file.size}")
            if (file.size != null) assertEquals(file.size, bytes.size.toLong())
            return got.name
        }
        fetch(details("berkas").files.first())

        val course = details("berkas").courseId
        assertEquals(MaterialResult.OK, materials.open(course))
        val found = readUser(phone.store, user, UserKeys.materials).getValue("$course").items
        println("${found.size} materials, ${found.values.sumOf { it.files.size }} files, ${found.values.count { it.link != null }} links")
        val uploaded = found.values.flatMap { it.files }
        assertTrue(uploaded.isNotEmpty() && found.values.any { it.link != null })
        val file = uploaded.first { it.name.endsWith(".pdf") }
        fetch(file)
        val asked = session.requests.size
        fetch(file)
        assertEquals(asked, session.requests.size, "it is here already")
        assertEquals(SavedState.SAVED, savedState(file, materials.saved()))

        val gone = materials.download(file.copy(path = assertNotNull(Regex("(.*/)[^/]+").find(file.path)).groupValues[1] + "tidak-ada.pdf"))
        println("a file that is not there: ${gone.result}")
        assertEquals(MaterialResult.GONE, gone.result)
        assertEquals(MaterialResult.OK, materials.open(course, isAgain = true), "a missing file starts no wait")
    }
}
