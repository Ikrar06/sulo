package dev.ikrar.sulo.shared

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Changing what is handed in already: another file in its place, one out, or all of it back. */
@OptIn(ExperimentalCoroutinesApi::class)
class TakeBackTest {
    private val zone = TimeZone.of("Asia/Makassar")
    private fun at(text: String) = LocalDateTime.parse(text).toInstant(zone).epochSeconds
    private val now = at("2026-11-16T17:41")
    private val one = TaskFile("satu.pdf", "PDF", "1 MB")
    private val two = TaskFile("dua.pdf", "PDF", "2 MB")
    private val new = PickedFile("baru.pdf", 3 * MB)
    private val task = SuloTask(
        "t", "Laporan", "Mekanika", at("2026-11-17T23:59"), done = true, isDoneOnSikola = true, handedInAt = now - 60,
        handedInFiles = listOf(one, two), limits = FormRules(maxFiles = 3),
    )

    private class Gate(var count: Int = 2, var answer: SendAnswer = SendAnswer.SUBMITTED, var back: TakeBackAnswer = TakeBackAnswer.DONE) : SubmissionGate {
        val orders = mutableListOf<SendOrder>()
        var backs = 0
        var looks = 0
        override suspend fun prepare(taskId: String) = FormAnswer.Ready(FormRules(fileCount = count, maxFiles = 2))
        override suspend fun send(taskId: String, order: SendOrder, onStep: (Int, Boolean) -> Unit): SendResult { orders += order; return SendResult(answer) }
        override suspend fun finish(taskId: String, agreed: String) = SendResult(SendAnswer.FAILED)
        override suspend fun check(taskId: String, files: List<PickedFile>) = SendResult(SendAnswer.SUBMITTED)
        override suspend fun takeBack(taskId: String): TakeBackAnswer { backs++; return back }
        var isCutOff = false
        override suspend fun wasInterrupted(taskId: String) = isCutOff
        override suspend fun wasTakingBack(taskId: String) = isCutOff
        override suspend fun forgetInterrupted(taskId: String) { isCutOff = false }
        override suspend fun checkTakenBack(taskId: String): TakeBackAnswer { looks++; return TakeBackAnswer.DONE }
    }

    private fun TestScope.list(task: SuloTask = this@TakeBackTest.task, on: Boolean = true) = TaskListStore({ now }, zone, listOf(task), backgroundScope, submitOn = on)
    private fun TestScope.submit(list: TaskListStore, gate: Gate) = SubmitStore(list, gate, { now }, zone, backgroundScope)
    private val SubmitStore.sheet get() = state.value.sheet
    private fun SubmitStore.asks() = sheet!!.buttons.map { it.ask }
    private fun TaskListStore.names() = detail("t")!!.handedInFiles.map { it.name }

    @Test
    fun onlyBeforeTheDeadlineAndBeforeAGrade() = runTest {
        fun may(task: SuloTask, on: Boolean = true) = list(task, on).detail("t")!!.canChange
        assertTrue(may(task))
        assertTrue(may(task.copy(dueAt = null)))
        assertFalse(may(task, on = false))
        assertFalse(may(task.copy(dueAt = now - 1)))
        assertFalse(may(task.copy(grade = "80 / 100")))
        assertFalse(may(task.copy(handedInFiles = emptyList())))
        assertFalse(may(task.copy(handIn = HandIn.ON_SIKOLA)))
        assertFalse(list(task.copy(handedInFiles = listOf(one))).detail("t")!!.canRemoveFile)
        assertTrue(list().detail("t")!!.canAddFile)
        assertFalse(list(task.copy(limits = FormRules(maxFiles = 2))).detail("t")!!.canAddFile)
        // The buttons are gone, and a late tap does nothing either.
        val s = submit(list(task.copy(grade = "80 / 100")), Gate())
        s.replace("t", one, listOf(new)); s.removeHandedIn("t", one); s.askTakeBack("t")
        assertNull(s.sheet)
    }

    @Test
    fun anotherFileTakesThePlaceInOneGoEvenWhenItIsFull() = runTest {
        val gate = Gate()
        val list = list()
        val s = submit(list, gate)
        s.replace("t", one, listOf(new, new.copy(name = "lagi.pdf")))
        runCurrent()
        assertEquals("Ganti dengan file ini?", s.sheet!!.title)
        assertEquals(listOf("baru.pdf"), s.sheet!!.files.map { it.file.name })
        assertTrue(s.sheet!!.points.any { it.kind == PointKind.SWAP && it.strong == "satu.pdf" })
        assertFalse(s.sheet!!.canAdd)
        // Chosen again inside the sheet: still for the same place.
        s.pick("t", listOf(new.copy(name = "lain.pdf")))
        runCurrent()
        assertEquals("Ganti dengan file ini?", s.sheet!!.title)
        assertEquals(0, gate.orders.size)
        s.ask(SubmitAsk.SEND)
        runCurrent()
        assertEquals(listOf("satu.pdf"), gate.orders.single().drop)
        assertEquals(listOf("dua.pdf", "lain.pdf"), list.names())
        assertNotNull(s.state.value.receipt)
    }

    @Test
    fun aLaterFileIsNotMistakenForAReplacement() = runTest {
        val gate = Gate()
        val list = list()
        val s = submit(list, gate)
        s.replace("t", one, listOf(new))
        runCurrent()
        s.close()
        gate.count = 1
        s.pick("t", listOf(new))
        runCurrent()
        s.ask(SubmitAsk.SEND)
        runCurrent()
        assertEquals(emptyList(), gate.orders.single().drop)
        assertEquals(listOf("satu.pdf", "dua.pdf", "baru.pdf"), list.names())
    }

    @Test
    fun oneIsTakenOutAfterAsking() = runTest {
        val gate = Gate()
        val list = list()
        val s = submit(list, gate)
        s.removeHandedIn("t", two)
        runCurrent()
        assertEquals("Hapus file ini dari SIKOLA?", s.sheet!!.title)
        assertEquals(listOf("dua.pdf"), s.sheet!!.files.map { it.file.name })
        assertEquals("1 file lain tetap terkumpul", s.sheet!!.points.last().before)
        assertEquals(0, gate.orders.size)
        s.ask(SubmitAsk.SEND)
        runCurrent()
        assertEquals(SendOrder(emptyList(), true, "", listOf("dua.pdf")), gate.orders.single())
        assertEquals(listOf("satu.pdf"), list.names())
        // Nothing to celebrate.
        assertNull(s.state.value.receipt)
        assertNull(s.sheet)
        // The last one stays.
        s.removeHandedIn("t", one)
        assertNull(s.sheet)
    }

    @Test
    fun theLastOneOnSikolaIsNotTakenOutEvenWhenSuloKnowsOfMore() = runTest {
        val gate = Gate(count = 1)
        val s = submit(list(), gate)
        s.removeHandedIn("t", two)
        runCurrent()
        assertEquals("File ini tidak ada lagi di SIKOLA", s.sheet!!.title)
        s.ask(SubmitAsk.SEND)
        runCurrent()
        assertEquals(0, gate.orders.size)
    }

    @Test
    fun aRemovalNobodySawTheEndOfIsLookedAtNotRepeated() = runTest {
        val gate = Gate(answer = SendAnswer.CUT_OFF)
        val list = list()
        val s = submit(list, gate)
        s.removeHandedIn("t", two)
        runCurrent()
        s.ask(SubmitAsk.SEND)
        runCurrent()
        assertEquals("Belum pasti terhapus", s.sheet!!.title)
        s.ask(SubmitAsk.CHECK_AGAIN)
        runCurrent()
        assertEquals(1, gate.orders.size)
        assertEquals(listOf("satu.pdf"), list.names())
    }

    @Test
    fun everythingComesBackOnlyAfterAskingAndSikolasYes() = runTest {
        val gate = Gate()
        val list = list()
        val s = submit(list, gate)
        s.askTakeBack("t")
        runCurrent()
        assertEquals(SubmitStage.ASKING, s.sheet!!.stage)
        assertEquals(listOf("satu.pdf", "dua.pdf"), s.sheet!!.files.map { it.file.name })
        assertEquals("besok 23.59", s.sheet!!.points.single().strong)
        assertEquals(0, gate.backs)
        s.ask(SubmitAsk.TAKE_BACK)
        assertTrue(s.sheet!!.locked)
        s.close()
        s.ask(SubmitAsk.TAKE_BACK)
        runCurrent()
        assertEquals(1, gate.backs)
        assertNull(s.sheet)
        val after = list.detail("t")!!
        assertFalse(after.done)
        assertEquals(MainAction.SUBMIT, after.main)
        assertEquals(emptyList(), after.handedInFiles)
        assertEquals("Pengumpulan sudah dibatalkan", list.state.value.notice)
    }

    @Test
    fun suloClosedWhileTakingBackAsksAboutThatNotAboutASend() = runTest {
        // Before a check has read it, and after one that found it gone.
        for (seen in listOf(task, task.copy(done = false, isDoneOnSikola = false, handedInAt = null, handedInFiles = emptyList()))) {
            val gate = Gate().apply { isCutOff = true }
            val list = list(seen)
            val s = submit(list, gate)
            s.resume("t")
            runCurrent()
            assertEquals("Belum pasti dibatalkan", s.sheet?.title)
            s.ask(SubmitAsk.LOOK_AGAIN)
            runCurrent()
            assertEquals(1 to 0, gate.looks to gate.backs)
            assertNull(s.sheet)
            assertTrue(list.names().isEmpty())
        }
    }

    @Test
    fun anyOtherAnswerLeavesItHandedIn() = runTest {
        for (answer in TakeBackAnswer.entries - TakeBackAnswer.DONE) {
            val gate = Gate(back = answer)
            val list = list()
            val s = submit(list, gate)
            s.askTakeBack("t")
            s.ask(SubmitAsk.TAKE_BACK)
            runCurrent()
            assertEquals(SubmitStage.PROBLEM, s.sheet!!.stage, "$answer")
            assertTrue(list.detail("t")!!.done, "$answer")
            assertTrue(s.sheet!!.hint.length <= 60, "$answer")
            if (answer != TakeBackAnswer.CUT_OFF) continue
            // Only looks, whatever is pressed.
            assertFalse(SubmitAsk.TAKE_BACK in s.asks())
            s.ask(SubmitAsk.TAKE_BACK)
            runCurrent()
            assertEquals(1, gate.backs)
            s.ask(SubmitAsk.LOOK_AGAIN)
            runCurrent()
            assertEquals(1 to 1, gate.backs to gate.looks)
            assertFalse(list.detail("t")!!.done)
        }
    }
}
