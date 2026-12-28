package dev.ikrar.sulo.core.token

import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.presensi.ScanAnswer
import dev.ikrar.sulo.core.presensi.ScanResult
import dev.ikrar.sulo.core.presensi.saysRecorded
import dev.ikrar.sulo.core.presensi.scanLink
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.request.SikolaWriter
import dev.ikrar.sulo.core.secret.SecretSlot
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.write.UserWrites
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

private const val PAGE = "/mod/attendance/attendance.php"

/** One scan is one request with the code in it, whatever SIKOLA answers. The answers are those of the practice server. */
class ScanSessionTest {
    private val link = scanLink("${Limits.SIKOLA_ORIGIN}$PAGE?qrpass=JEBAKANkode&sessid=84")!!

    private suspend fun world(isOn: Boolean = true, answer: HttpReply = leadTo("/mod/attendance/view.php?id=10")): TokenWorld = TokenWorld().apply {
        store.set("global:remoteConfig", """{"enabled":true,"minIntervalMinutes":180,"message":"","fetchedAt":0,"write":{"attendance":{"enabled":$isOn}}}""")
        store.set("u:7:presensi", """{"recap":{"fetchedAt":1,"rows":[{"courseId":3,"cmid":10,"taken":1,"points":null,"percent":null}]},"details":{},"lastRequestAt":null,"unknownShapeAt":null}""")
        vault.write(SecretSlot.SIKOLA_TOKEN, packed())
        broken = { request -> answer.takeIf { PAGE in request.url && webAlive } }
    }

    private fun leadTo(path: String) = HttpReply(HttpReplyKind.ANSWER, 303, mapOf("Location" to Limits.SIKOLA_ORIGIN + path))
    private fun page(status: Int, body: String) = HttpReply(HttpReplyKind.ANSWER, status, mapOf("Content-Type" to "text/html; charset=utf-8"), body)
    private fun manual(code: String) = """<a href="https://docs.moodle.org/404/id/error/mod_attendance/$code">Informasi</a>"""

    private suspend fun TokenWorld.scan(): ScanAnswer =
        UserWrites(SikolaWriter(gate), store, clock, StoreTurn(), web, Dispatchers.Unconfined).sendScan(link)

    @Test
    fun whatSikolaAnswersIsToldApart() = runBlocking {
        val answers = listOf(
            leadTo("/mod/attendance/view.php?id=10") to ScanAnswer(ScanResult.SENT, 3),
            leadTo("/mod/attendance/view.php?id=11") to ScanAnswer(ScanResult.SENT),
            leadTo("/enrol/index.php?id=21") to ScanAnswer(ScanResult.NOT_YOURS),
            page(404, manual("attendance_already_submitted")) to ScanAnswer(ScanResult.ALREADY),
            page(404, manual("qr_pass_wrong")) to ScanAnswer(ScanResult.CODE_CHANGED),
            page(200, """<form><input type="radio" name="status" value="9"></form>""") to ScanAnswer(ScanResult.CHOOSE),
            page(404, manual("something_new")) to ScanAnswer(ScanResult.UNSURE),
            page(200, "<p>lain</p>") to ScanAnswer(ScanResult.UNSURE),
            page(503, "") to ScanAnswer(ScanResult.UNSURE),
            HttpReply(HttpReplyKind.ANSWER, 303, mapOf("Location" to "https://lain.example/mod/attendance/view.php?id=10")) to ScanAnswer(ScanResult.UNSURE),
            HttpReply(HttpReplyKind.TIMEOUT) to ScanAnswer(ScanResult.UNSURE),
            HttpReply(HttpReplyKind.NETWORK_ERROR) to ScanAnswer(ScanResult.OFFLINE),
        )
        for ((given, expected) in answers) {
            val world = world(answer = given)
            val answer = world.scan()
            assertEquals(expected, answer, "$given")
            assertEquals(1, world.requestsTo(PAGE).size, "$given")
            assertFalse("JEBAKANkode" in listOf(world.store.data, world.log, answer).joinToString(), "the code is kept nowhere")
        }
    }

    @Test
    fun switchedOffNothingLeaves() = runBlocking {
        val world = world(isOn = false)
        assertEquals(ScanAnswer(ScanResult.OFF), world.scan())
        assertTrue(world.sent.isEmpty())
    }

    @Test
    fun anotherAccountsAttendanceIsNeverRecorded() = runBlocking {
        val world = world().apply { user = 8 }
        assertEquals(ScanAnswer(ScanResult.SIGN_IN), world.scan())
        assertTrue(world.requestsTo(PAGE).isEmpty())
    }

    /** Sulo thought the session was alive. The code has not left yet, so a new session may still be made for it. */
    @Test
    fun aSessionThatEndedUnnoticedIsMadeAnewBeforeTheCodeLeaves() = runBlocking {
        val world = world().apply { webAlive = false }
        assertEquals(ScanAnswer(ScanResult.SENT, 3), world.scan())
        assertEquals(1, world.requestsTo(PAGE).size)
        assertEquals(1, world.functions().count { it == "tool_mobile_get_autologin_key" })
    }

    @Test
    fun aCodeThatHasLeftIsNotSentAgain() = runBlocking {
        val world = world(answer = leadTo("/login/index.php"))
        world.scan()
        assertEquals(1, world.requestsTo(PAGE).size)
    }

    @Test
    fun withoutAnyKeyTheStudentSignsIn() = runBlocking {
        val world = world()
        world.vault.remove(listOf(SecretSlot.SIKOLA_TOKEN))
        world.endWeb()
        assertEquals(ScanAnswer(ScanResult.SIGN_IN), world.scan())
        assertTrue(world.requestsTo(PAGE).isEmpty())
    }

    @Test
    fun onlySikolasOwnSentenceCounts() {
        assertTrue(saysRecorded("<div>Kehadiran Anda di sesi ini telah direkam.</div>"))
        assertTrue(saysRecorded("<div>Your attendance in this session has been recorded.</div>"))
        assertFalse(saysRecorded("<div>Sesi ini saat ini tidak tersedia untuk presensi mandiri</div>"))
    }
}
