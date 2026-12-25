package dev.ikrar.sulo.core.practice

import dev.ikrar.sulo.core.model.Task
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.platform.coreJson
import dev.ikrar.sulo.core.request.GateHost
import dev.ikrar.sulo.core.request.SikolaGate
import dev.ikrar.sulo.core.request.SikolaWriter
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.long
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.sync.SikolaReads
import dev.ikrar.sulo.core.time.Clock
import dev.ikrar.sulo.core.write.UserWrites
import dev.ikrar.sulo.core.write.WriteFeature
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlin.test.assertEquals
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonArray

/** The computer's time, moved forward by [ahead] so two actions are not two taps in a second. */
class PracticeClock : Clock {
    var ahead = 0L
    override fun nowSeconds(): Long = System.currentTimeMillis() / 1000 + ahead
    override fun timeZone(): String = "Asia/Makassar"
}

/** The core as an app would hold it, signed in as one practice student. */
class Phone(val session: PracticeSession) : GateHost {
    val store = MemoryStore()
    val clock = PracticeClock()
    val turn = StoreTurn()
    val gate = SikolaGate(Scheduler(session, store, clock, { 1.0 }), store, clock, this)
    val writes = UserWrites(SikolaWriter(gate), store, clock, turn)
    val reads = SikolaReads(gate, store, clock, turn, { 1.0 }, { UUID.randomUUID().toString() })
    var user = 0L
    val ended = mutableListOf<String>()

    override suspend fun sesskey(): String = session.sesskey
    override suspend fun updateRequired(): Boolean = false
    override suspend fun waitBeforeConfirming(): Unit = delay(300)
    override suspend fun onSessionEnded(why: String) { ended += why }

    suspend fun allowWrites(userId: Long, vararg cmIds: Long) {
        user = userId
        val switches = WriteFeature.entries.joinToString(",") { "\"${it.key}\":{\"enabled\":true}" }
        store.set("global:remoteConfig", """{"enabled":true,"minIntervalMinutes":180,"message":"","fetchedAt":0,"write":{$switches}}""")
        store.set("global:currentUser", "$userId")
        store.set("global:prefs", """{"doneToSikola":true,"ownToSikolaCalendar":true}""")
        val tasks = cmIds.map { Task(it, it, 1, "Uji", "assign", null, "", false, 0, 0, null) }
        store.set("u:$userId:tasks", coreJson.encodeToString(tasks))
    }
}

/** A server left at the end of a semester has nothing to follow: the student's courses then run again, until the state is put back. */
private fun PracticeSession.keepCoursesRunning(account: String) {
    val seen = look("mahasiswa")
    val ids = seen["daftar"].jsonArray.single { it["akun"].text == account }["matkul_ids"].jsonArray.map { it.long }
    val courses = seen["matkul"].jsonArray.filter { it["id"].long in ids }
    val now = System.currentTimeMillis() / 1000
    if (courses.any { it["selesai"].long > now }) return
    val end = Instant.ofEpochSecond(now + 60 * 86_400).atZone(ZoneId.of("Asia/Makassar")).toLocalDate()
    courses.forEach { press("matkul.ubah", "id" to it["id"].text, "selesai" to "$end") }
}

/** Runs a test and puts the server back as it was, whatever happened. */
fun practice(account: String = "mahasiswa1", test: suspend (admin: PracticeSession, phone: Phone) -> Unit) {
    val admin = PracticeSession("admin", "uji inti, panel").signIn()
    val saved = admin.press("keadaan.simpan", "nama" to "uji inti")["data"]["simpanan"].text
    try {
        if (account == "mahasiswa1") admin.keepCoursesRunning(account)
        val session = PracticeSession(account).signIn()
        runBlocking { test(admin, Phone(session)) }
        assertEquals(1, session.most.get(), "requests at the same time")
    } finally {
        admin.press("gangguan.matikan")
        admin.press("keadaan.kembalikan", "nama" to saved)
        PracticeSession("admin", "uji inti, panel").signIn().press("keadaan.hapus", "nama" to saved)
    }
}

fun sha1(bytes: ByteArray): String = MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02x".format(it) }
