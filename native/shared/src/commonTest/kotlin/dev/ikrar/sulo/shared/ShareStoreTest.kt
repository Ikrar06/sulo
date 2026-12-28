package dev.ikrar.sulo.shared

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class ShareStoreTest {
    private val zone = TimeZone.of("Asia/Makassar")
    private fun at(text: String) = LocalDateTime.parse(text).toInstant(zone).epochSeconds
    private val now = at("2026-11-16T17:41")
    private val report = SuloTask("today", "Laporan aliran pipa", "Mekanika Fluida", at("2026-11-16T20:50"))
    private val quiz = SuloTask("quiz", "Kuis pekan 5", "Wilayah", at("2026-11-17T23:59"))
    private val missed = SuloTask("missed", "Refleksi", "Etika", now - 2 * 86_400 - 60)
    private val undated = SuloTask("undated", "Esai", "Etika", null)
    private val pdf = PickedFile("laporan.pdf", 3_250_586)

    private class Gate(var answer: suspend () -> SendAnswer = { SendAnswer.SUBMITTED }) : SubmissionGate {
        var calls = 0
        override suspend fun prepare(taskId: String): FormAnswer { calls++; return FormAnswer.Ready(FormRules()) }
        override suspend fun send(taskId: String, order: SendOrder, onStep: (Int, Boolean) -> Unit): SendResult { calls++; return SendResult(answer()) }
        override suspend fun finish(taskId: String, agreed: String): SendResult = SendResult(answer())
        override suspend fun check(taskId: String, files: List<PickedFile>): SendResult = SendResult(SendAnswer.CUT_OFF)
    }

    private class Trio(val tasks: TaskListStore, val submit: SubmitStore, val share: ShareStore)

    private fun TestScope.trio(vararg tasks: SuloTask, gate: Gate = Gate(), on: Boolean = true, loaded: Boolean = true): Trio {
        val list = TaskListStore({ now }, zone, tasks.toList().takeIf { loaded }, backgroundScope, submitOn = on)
        val submit = SubmitStore(list, gate, { now }, zone, backgroundScope)
        return Trio(list, submit, ShareStore(list, submit, { now }, zone, backgroundScope)).also { runCurrent() }
    }

    @Test
    fun theNearestDeadlineIsOnTopAndChosen() = runTest {
        val own = SuloTask("own", "Belajar", "", now + 60, handIn = HandIn.NOWHERE)
        val onSikola = quiz.copy(id = "form", handIn = HandIn.ON_SIKOLA)
        val t = trio(undated, missed, quiz, report, own, onSikola, quiz.copy(id = "done", done = true))
        t.share.receive(listOf(pdf))
        val sheet = assertNotNull(t.share.current())
        assertEquals(ShareStage.CHOOSE, sheet.stage)
        assertEquals(listOf("today", "quiz", "missed", "undated"), sheet.rows.map { it.id })
        assertEquals(listOf("Mekanika Fluida, 3 jam lagi", "Wilayah, besok", "Etika, lewat 2 hari", "Etika"), sheet.rows.map { it.line })
        assertEquals("today", sheet.rows.single { it.chosen }.id)
        assertEquals("laporan.pdf" to "PDF, 3,1 MB", sheet.fileTitle to sheet.fileLine)
    }

    @Test
    fun theyGoTheUsualWayAndNothingIsSentFromHere() = runTest {
        val gate = Gate()
        val t = trio(report, quiz, gate = gate)
        t.share.receive(listOf(pdf, PickedFile("foto.jpg", MB)))
        t.share.choose("quiz")
        t.share.choose("nobody")
        assertEquals("quiz", t.share.current()!!.rows.single { it.chosen }.id)
        assertEquals(0, gate.calls)
        assertEquals("quiz", t.share.proceed())
        runCurrent()
        assertNull(t.share.current())
        val sheet = assertNotNull(t.submit.state.value.sheet)
        assertEquals("quiz" to SubmitStage.CONFIRM, sheet.taskId to sheet.stage)
        assertEquals(listOf("laporan.pdf", "foto.jpg"), sheet.files.map { it.file.name })
        // Only the form was read.
        assertEquals(1, gate.calls)
        t.submit.close(); runCurrent()
        assertNull(t.share.current())
        assertNull(t.share.proceed())
    }

    @Test
    fun severalFilesAreCountedAndASizeNobodyKnowsIsNotMadeUp() = runTest {
        val t = trio(report)
        t.share.receive(listOf(pdf, PickedFile("foto.jpg", MB)))
        assertEquals("2 file, 4,1 MB", t.share.current()!!.fileTitle)
        assertEquals(listOf(FileKind.PDF, FileKind.PICTURE), t.share.current()!!.looks)
        assertEquals("laporan.pdf dan foto.jpg", t.share.current()!!.fileLine)
        t.share.receive((1..7).map { PickedFile("lampiran-$it.pdf", MB) })
        assertEquals(3, t.share.current()!!.looks.size)
        assertEquals("7 file, 7 MB" to "lampiran-1.pdf dan\u00a06\u00a0lagi", t.share.current()!!.let { it.fileTitle to it.fileLine })
        t.share.receive(listOf(pdf, PickedFile("foto.jpg", null)))
        assertEquals("2 file", t.share.current()!!.fileTitle)
    }

    @Test
    fun aSendUnderWayAndItsResultAreNeverCovered() = runTest {
        val answer = CompletableDeferred<SendAnswer>()
        val t = trio(report, quiz, gate = Gate { answer.await() })
        t.submit.pick("today", listOf(pdf)); runCurrent(); t.submit.ask(SubmitAsk.SEND); runCurrent()
        t.share.coming(); t.share.receive(listOf(pdf)); runCurrent()
        assertNull(t.share.current())
        assertEquals(SubmitStage.SENDING, t.submit.state.value.sheet!!.stage)
        answer.complete(SendAnswer.SUBMITTED); runCurrent()
        assertNotNull(t.submit.state.value.receipt)
        assertNull(t.share.current())
        t.submit.leaveReceipt(); runCurrent()
        // What was just handed in is no longer offered.
        assertEquals(listOf("quiz"), t.share.current()!!.rows.map { it.id })
    }

    @Test
    fun anOpenQuestionMakesRoomButALostSendDoesNot() = runTest {
        val t = trio(report, gate = Gate { SendAnswer.CUT_OFF })
        t.submit.pick("today", listOf(pdf)); runCurrent()
        t.share.coming(); runCurrent()
        assertNull(t.submit.state.value.sheet)
        assertEquals(ShareStage.READING, t.share.current()!!.stage)
        t.share.close()
        t.submit.pick("today", listOf(pdf)); runCurrent(); t.submit.ask(SubmitAsk.SEND); runCurrent()
        t.share.coming(); t.share.receive(listOf(pdf)); runCurrent()
        assertEquals(SubmitStage.PROBLEM, t.submit.state.value.sheet!!.stage)
        assertNull(t.share.current())
    }

    @Test
    fun whatStandsInTheWayIsSaid() = runTest {
        assertEquals(ShareStage.NO_FILE, trio(report).share.also { it.receive(emptyList()) }.current()!!.stage)
        assertEquals(ShareStage.OFF, trio(report, on = false).share.also { it.receive(listOf(pdf)) }.current()!!.stage)
        assertEquals(ShareStage.NO_TASK, trio(report.copy(done = true)).share.also { it.receive(listOf(pdf)) }.current()!!.stage)
        val late = trio(loaded = false)
        late.share.receive(listOf(pdf))
        assertEquals(ShareStage.READING, late.share.current()!!.stage)
        assertNull(late.share.proceed())
        late.tasks.load(listOf(report)); runCurrent()
        assertEquals(ShareStage.CHOOSE, late.share.current()!!.stage)
    }
}
