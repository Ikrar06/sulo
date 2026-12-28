package dev.ikrar.sulo.core.practice

import dev.ikrar.sulo.core.model.SyncResult
import dev.ikrar.sulo.core.model.SyncTrigger
import dev.ikrar.sulo.core.presensi.AttendanceResult
import dev.ikrar.sulo.core.presensi.AttendanceStatus
import dev.ikrar.sulo.core.presensi.ScanResult
import dev.ikrar.sulo.core.presensi.SessionRow
import dev.ikrar.sulo.core.presensi.attendanceSummary
import dev.ikrar.sulo.core.presensi.recordedToday
import dev.ikrar.sulo.core.presensi.scanLink
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.long
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.support.textOrNull
import dev.ikrar.sulo.core.sync.SyncRequest
import dev.ikrar.sulo.core.time.localDateKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonElement

/** A class with a real attendance activity: the lecturer opens a session, the student scans, SIKOLA records. */
class PracticeAttendanceTest {
    /** The panel refuses when there is none to delete. */
    private fun PracticeSession.clearRecord() {
        runCatching { press("presensi.hapus_catatan", "akun" to "mahasiswa1") }.onFailure { if ("Tidak ada catatan" !in it.message.orEmpty()) throw it }
    }

    /** The server's day. The phone's clock runs ahead here and may already be past midnight. */
    private fun realNow(): Long = System.currentTimeMillis() / 1000

    private suspend fun Phone.ready() {
        clock.ahead += 900
        assertEquals(SyncResult.OK, reads.sync(SyncRequest(SyncTrigger.MANUAL)).status)
    }

    /** Today's sessions of every course, read again after a scan. */
    private suspend fun Phone.today(): List<SessionRow> {
        val user = assertNotNull(currentUser(store))
        val rows = assertNotNull(readUser(store, user, UserKeys.attendance).recap).rows
        val today = localDateKey(realNow(), clock.timeZone())
        clock.ahead += 900
        return rows.flatMap { row ->
            val outcome = reads.refreshAttendance(row.courseId, isForced = true)
            assertEquals(AttendanceResult.OK, outcome.status, "${outcome.reason}")
            readUser(store, user, UserKeys.attendance).details.getValue("${row.cmid}").sessions
        }.filter { row -> row.at?.let { localDateKey(it, clock.timeZone()) } == today }
    }

    @Test
    fun aScannedCodeIsRecordedBySikola() = practice { admin, phone ->
        phone.ready()
        for (kind in listOf("presensi.buka_tetap", "presensi.buka_ganti")) {
            admin.clearRecord()
            val opened = admin.press(kind, "akun" to "mahasiswa1")["data"]
            val code = opened["kode"].textOrNull ?: admin.changingCode(opened["sesi"].long)
            val link = assertNotNull(scanLink("${Limits.SIKOLA_ORIGIN}/mod/attendance/attendance.php?qrpass=$code&sessid=${opened["sesi"].long}"), kind)
            phone.session.visit(link)
            val seen = recordedToday(phone.today(), realNow(), phone.clock.timeZone())
            assertEquals(AttendanceStatus.PRESENT, seen?.status, kind)
        }
        assertTrue(phone.store.data.values.none { "qrpass" in it }, "no code is kept")
        val user = assertNotNull(currentUser(phone.store))
        val rows = assertNotNull(readUser(phone.store, user, UserKeys.attendance).recap).rows
        assertNotNull(attendanceSummary(rows, readUser(phone.store, user, UserKeys.courses)))
    }

    /** The whole way of the app: send the code, then look at the course's list at once and once more. */
    @Test
    fun theCodeIsHandedInBySuloItself() = practice { admin, phone ->
        phone.ready()
        val user = assertNotNull(currentUser(phone.store))
        phone.allowWrites(user)
        fun link(opened: JsonElement, code: String?) =
            assertNotNull(scanLink("${Limits.SIKOLA_ORIGIN}/mod/attendance/attendance.php?${code?.let { "qrpass=$it&" }.orEmpty()}sessid=${opened["sesi"].long}"))
        for (kind in listOf("presensi.buka_tetap", "presensi.buka_ganti")) {
            // The guard against loops counts what was asked within five minutes.
            phone.clock.ahead += 400
            admin.clearRecord()
            val opened = admin.press(kind, "akun" to "mahasiswa1")["data"]
            val scanned = link(opened, opened["kode"].textOrNull ?: admin.changingCode(opened["sesi"].long))
            val answer = phone.writes.sendScan(scanned)
            assertEquals(ScanResult.SENT, answer.result, kind)
            val course = assertNotNull(answer.courseId, kind)
            assertTrue(phone.reads.attendanceAroundScan(course).isConfirmed, kind)
            val again = phone.reads.attendanceAroundScan(course)
            assertEquals(AttendanceResult.OK to false, again.status to again.isConfirmed, "said once, and readable without a wait")
            assertEquals(ScanResult.ALREADY, phone.writes.sendScan(scanned).result, kind)
        }
        phone.clock.ahead += 400
        admin.clearRecord()
        val free = admin.press("presensi.buka_bebas", "akun" to "mahasiswa1")["data"]
        assertEquals(ScanResult.CHOOSE, phone.writes.sendScan(link(free, null)).result)
        for ((wrong, expected) in listOf("kedaluwarsa" to ScanResult.CODE_CHANGED, "lain" to ScanResult.NOT_YOURS)) {
            val shown = phone.session.screen(admin.press("presensi.qr_salah", "akun" to "mahasiswa1", "jenis" to wrong)["data"]["url"].text)
            assertEquals(expected, phone.writes.sendScan(assertNotNull(scanLink(shown))).result)
        }
        val shut = admin.press("presensi.buka_tetap", "akun" to "mahasiswa1")["data"]
        admin.press("presensi.tutup", "akun" to "mahasiswa1")
        val late = phone.writes.sendScan(link(shut, shut["kode"].text))
        assertEquals(ScanResult.SENT, late.result, "SIKOLA leads on as if it were recorded")
        assertFalse(phone.reads.attendanceAroundScan(assertNotNull(late.courseId)).isConfirmed)
    }

    @Test
    fun anOldCodeRecordsNothingAndAnotherAddressIsNotOpened() = practice { admin, phone ->
        phone.ready()
        assertNull(scanLink(phone.session.screen(admin.press("presensi.qr_salah", "akun" to "mahasiswa1", "jenis" to "bukan")["data"]["url"].text)))
        admin.clearRecord()
        val old = assertNotNull(scanLink(phone.session.screen(admin.press("presensi.qr_salah", "akun" to "mahasiswa1", "jenis" to "kedaluwarsa")["data"]["url"].text)))
        val before = phone.today()
        phone.session.visit(old)
        assertEquals(before, phone.today())
    }
}
