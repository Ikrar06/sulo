package dev.ikrar.sulo.shared

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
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

@OptIn(ExperimentalCoroutinesApi::class)
class SubmitStoreTest {
    private val zone = TimeZone.of("Asia/Makassar")
    private fun at(text: String) = LocalDateTime.parse(text).toInstant(zone).epochSeconds
    private val now = at("2026-11-16T17:41")
    private val report = SuloTask("today", "Laporan aliran pipa", "Mekanika Fluida", at("2026-11-16T20:50"))
    private val quiz = SuloTask("quiz", "Kuis pekan 5", "Wilayah", at("2026-11-17T23:59"))
    private val pdf = PickedFile("laporan.pdf", 3_250_586)

    /** Counts every call, so a test can say that none was made. */
    private class Gate(
        var form: suspend () -> FormAnswer = { FormAnswer.Ready(FormRules(maxBytes = 10 * MB, accepted = listOf(".pdf", ".docx"))) },
        var answer: suspend () -> SendAnswer = { SendAnswer.SUBMITTED },
    ) : SubmissionGate {
        var forms = 0
        var sends = 0
        override suspend fun prepare(taskId: String): FormAnswer { forms++; return form() }
        var sent = emptyList<String>()
        override suspend fun send(taskId: String, files: List<PickedFile>, onUploaded: (Int) -> Unit): SendResult {
            sends++
            sent = files.map { it.name }
            return answer().let { SendResult(it, 0.takeIf { _ -> it == SendAnswer.EXISTS }) }
        }
    }

    private fun TestScope.list(vararg tasks: SuloTask, on: Boolean = true) =
        TaskListStore({ now }, zone, tasks.toList(), backgroundScope, submitOn = on)

    private fun TestScope.submit(list: TaskListStore, gate: Gate, unsure: String? = null) =
        SubmitStore(list, gate, { now }, zone, backgroundScope, unsure)

    private val SubmitStore.sheet get() = state.value.sheet
    private fun SubmitStore.asks() = sheet!!.buttons.map { it.ask }

    @Test
    fun everyFileHasTheIconOfItsKind() {
        val looks = listOf("a.pdf", "b.JPG", "c.docx", "d.pptx", "e.xlsx", "f.zip", "g").map { PickedFile(it, 1).asTaskFile().look }
        assertEquals(
            listOf(FileKind.PDF, FileKind.PICTURE, FileKind.DOCUMENT, FileKind.SLIDES, FileKind.SPREADSHEET, FileKind.OTHER, FileKind.OTHER),
            looks,
        )
        assertEquals(FileKind.PDF, TaskFile("Modul 6 aliran pipa", "PDF", "2,4 MB").look)
    }

    @Test
    fun nothingIsSentBeforeTheStudentSaysSo() = runTest {
        val gate = Gate()
        val list = list(report, quiz)
        val s = submit(list, gate)
        s.pick("today", listOf(pdf))
        assertEquals(SubmitStage.CHECKING, s.sheet?.stage)
        runCurrent()
        val sheet = assertNotNull(s.sheet)
        assertEquals(SubmitStage.CONFIRM, sheet.stage)
        assertEquals(TaskFile("laporan.pdf", "PDF", "3,1 MB"), sheet.files.single().file)
        assertEquals("Tepat waktu, tenggatnya masih 3 jam lagi", sheet.points[1].before)
        advanceTimeBy(3_600_000)
        assertEquals(0, gate.sends)
        assertFalse(list.detail("today")!!.done)

        s.ask(SubmitAsk.SEND)
        assertTrue(s.sheet!!.locked)
        // A second tap and an attempt to leave change nothing.
        s.ask(SubmitAsk.SEND)
        s.close()
        s.pick("today", listOf(pdf))
        assertTrue(s.sheet!!.locked)
        runCurrent()
        assertEquals(1, gate.sends)
        assertNull(s.sheet)
    }

    @Test
    fun theReceiptSaysWhatArrivedAndWhatIsNext() = runTest {
        val list = list(report, quiz, quiz.copy(id = "old", dueAt = now - 90_000))
        val s = submit(list, Gate())
        s.pick("today", listOf(pdf)); runCurrent(); s.ask(SubmitAsk.SEND); runCurrent()
        val receipt = assertNotNull(s.state.value.receipt)
        assertEquals("SIKOLA menerimanya pukul 17.41", receipt.received)
        assertEquals("20.50, masih 3 jam lagi", receipt.due)
        assertTrue(receipt.onTime)
        assertEquals(NextTask("quiz", "Kuis pekan 5, besok 23.59"), receipt.next)
        val detail = list.detail("today")!!
        assertEquals(listOf("Terkumpul: 16 November", "Status: Selesai"), detail.figures.map { "${it.label}: ${it.value}" })
        assertEquals("laporan.pdf", detail.handedInFiles.single().name)
        assertNull(detail.reminder)
        list.toggleDone("today")
        assertEquals("Sudah terkumpul", list.detail("today")!!.figures.last().value)
        s.leaveReceipt()
        assertEquals(SubmitState(), s.state.value)
    }

    @Test
    fun aFileThatCannotGoCostsNoRequest() = runTest {
        val gate = Gate()
        val s = submit(list(report), gate)
        val wrong = mapOf(
            pdf.copy(bytes = null) to "File ini belum bisa dibuka",
            pdf.copy(bytes = 0) to "File ini kosong",
            pdf.copy(name = "laporan: revisi.pdf") to "Nama filenya perlu diganti",
            pdf.copy(bytes = 51 * MB) to "File ini terlalu besar",
        )
        wrong.forEach { (file, title) ->
            s.pick("today", listOf(file))
            runCurrent()
            assertEquals(title, s.sheet?.title)
            s.ask(SubmitAsk.SEND)
        }
        assertEquals(0, gate.forms + gate.sends)
    }

    @Test
    fun theFormDecidesWhatFits() = runTest {
        val gate = Gate()
        val s = submit(list(report), gate)
        s.pick("today", listOf(pdf.copy(bytes = 24 * MB))); runCurrent()
        assertTrue("Paling besar 10 MB" in s.sheet!!.hint)
        assertEquals("24 MB", s.sheet!!.files.single().file.size)
        assertEquals(listOf(SubmitAsk.PICK, SubmitAsk.CLOSE), s.asks())
        s.pick("today", listOf(PickedFile("rekaman.mp4", 5))); runCurrent()
        assertEquals("Tugas ini hanya menerima PDF dan Word.", s.sheet!!.hint)
        s.pick("today", listOf(PickedFile("LAPORAN.PDF", 5))); runCurrent()
        assertEquals(SubmitStage.CONFIRM, s.sheet!!.stage)
        gate.form = { FormAnswer.Ready(FormRules(fileCount = 2, maxFiles = 2)) }
        s.pick("today", listOf(pdf)); runCurrent()
        assertEquals("Tugas ini sudah penuh", s.sheet!!.title)
        gate.form = { FormAnswer.Closed }
        s.pick("today", listOf(pdf)); runCurrent()
        assertTrue(s.sheet!!.files.isEmpty())
        assertEquals(0, gate.sends)
    }

    @Test
    fun failedMayTryAgainButStillAsksFirst() = runTest {
        val gate = Gate(answer = { SendAnswer.FAILED })
        val s = submit(list(report), gate)
        s.pick("today", listOf(pdf)); runCurrent(); s.ask(SubmitAsk.SEND); runCurrent()
        assertEquals("Belum terkirim", s.sheet!!.title)
        s.ask(SubmitAsk.SEND); runCurrent()
        assertEquals(1, gate.sends)
        s.ask(SubmitAsk.CHECK_AGAIN); runCurrent()
        assertEquals(SubmitStage.CONFIRM, s.sheet!!.stage)
        assertEquals(1, gate.sends)
    }

    @Test
    fun anUnknownEndIsNeverCalledFailedNorRepeated() = runTest {
        val gate = Gate(answer = { error("lost") })
        val list = list(report)
        val s = submit(list, gate)
        s.pick("today", listOf(pdf)); runCurrent(); s.ask(SubmitAsk.SEND); runCurrent()
        assertEquals("Belum pasti terkirim", s.sheet!!.title)
        assertEquals(SubmitAsk.OPEN_SIKOLA, s.asks().first())
        advanceTimeBy(3_600_000)
        assertEquals(1, gate.sends)
        assertFalse(list.detail("today")!!.done)
        // "Kirim lagi" looks at the form first, and asks once more.
        s.ask(SubmitAsk.SEND); runCurrent()
        assertEquals(1, gate.sends)
        s.ask(SubmitAsk.CHECK_AGAIN); runCurrent()
        assertEquals(SubmitStage.CONFIRM, s.sheet!!.stage)
        gate.answer = { SendAnswer.EXISTS }
        s.ask(SubmitAsk.SEND); runCurrent()
        assertEquals("Sudah ada file dengan nama ini", s.sheet!!.title)
    }

    @Test
    fun filesThatDidArriveAreNotSentTwice() = runTest {
        val gate = Gate(answer = { SendAnswer.CUT_OFF }, form = { FormAnswer.Ready(FormRules(fileCount = 1, maxFiles = 3)) })
        val list = list(report)
        val s = submit(list, gate)
        s.pick("today", listOf(pdf, doc)); runCurrent(); s.ask(SubmitAsk.SEND); runCurrent()
        gate.form = { FormAnswer.Ready(FormRules(fileCount = 3, maxFiles = 3)) }
        s.ask(SubmitAsk.CHECK_AGAIN); runCurrent()
        assertNotNull(s.state.value.receipt)
        assertTrue(list.detail("today")!!.done)
        assertEquals(1, gate.sends)
    }

    @Test
    fun theLecturersLimitsAreShownBeforeAndWhileSending() = runTest {
        val rules = FormRules(maxFiles = 3, maxBytes = 10 * MB, accepted = listOf(".docx", ".pdf"))
        val list = list(report.copy(limits = rules), quiz)
        assertEquals("Tugas ini menerima sampai 3 file PDF atau Word, paling besar 10 MB per file.", list.detail("today")!!.explanation)
        assertEquals("", list.detail("quiz")!!.explanation)
        val s = submit(list, Gate(form = { FormAnswer.Ready(rules.copy(fileCount = 1)) }))
        s.pick("today", listOf(pdf)); runCurrent()
        assertEquals("Masih bisa 1 lagi", s.sheet!!.room)
        assertTrue(s.sheet!!.points.any { it.kind == PointKind.LIMITS && "sampai 3 file" in it.before })
        assertEquals("satu file jenis apa saja, paling besar 50 MB lewat Sulo", SubmitTexts.limits(FormRules(maxFiles = 1, maxBytes = 100 * MB)))
        assertEquals("file jenis apa saja, paling besar 50 MB per file lewat Sulo", SubmitTexts.limits(FormRules()))
    }

    @Test
    fun aSendThatNeverCameBackIsToldOnce() = runTest {
        val s = submit(list(report, quiz), Gate(), unsure = "today")
        s.resume("quiz")
        assertNull(s.sheet)
        s.resume("today")
        assertEquals("Belum pasti terkirim", s.sheet!!.title)
        assertTrue(s.sheet!!.files.isEmpty())
        assertEquals(listOf(SubmitAsk.OPEN_SIKOLA, SubmitAsk.PICK, SubmitAsk.CLOSE), s.asks())
        s.close()
        s.resume("today")
        assertNull(s.sheet)
    }

    @Test
    fun leavingWhileCheckingStopsIt() = runTest {
        val wait = CompletableDeferred<FormAnswer>()
        val s = submit(list(report), Gate(form = { wait.await() }))
        s.pick("today", listOf(pdf)); runCurrent()
        s.ask(SubmitAsk.CLOSE)
        wait.complete(FormAnswer.Closed); runCurrent()
        assertNull(s.sheet)
    }

    @Test
    fun theSwitchAndTheKindOfTaskAreKept() = runTest {
        val gate = Gate()
        val off = list(report, on = false)
        submit(off, gate).also { it.pick("today", listOf(pdf)); runCurrent(); assertNull(it.sheet) }
        assertEquals(MainAction.HAND_IN_ON_SIKOLA, off.detail("today")!!.main)
        assertEquals(Texts.SUBMIT_OFF, off.detail("today")!!.explanation)
        val own = submit(list(report.copy(handIn = HandIn.NOWHERE)), gate)
        own.pick("today", listOf(pdf)); runCurrent()
        assertNull(own.sheet)
        assertEquals(0, gate.forms)
    }

    @Test
    fun theConfirmationWarnsWhereItMatters() {
        val kinds = { task: SuloTask, rules: FormRules -> pointsOf(task, rules, now).map { it.kind } }
        assertEquals(listOf(PointKind.TASK, PointKind.ON_TIME, PointKind.LIMITS, PointKind.NOTE), kinds(report, FormRules()))
        assertEquals(
            listOf(PointKind.TASK, PointKind.LATE, PointKind.LIMITS, PointKind.BESIDE, PointKind.GRADED, PointKind.NOTE),
            kinds(report.copy(dueAt = now - 60, grade = "80 / 100"), FormRules(fileCount = 1)),
        )
        // A deadline of one's own says nothing about being late on SIKOLA.
        assertEquals(listOf(PointKind.TASK, PointKind.LIMITS, PointKind.NOTE), kinds(report.copy(dueAt = null, personalDueAt = now - 60), FormRules()))
        val late = receiptOf(report.copy(dueAt = now - 2 * 86_400), listOf(pdf), now, emptyList(), zone)
        assertEquals("14 November, lewat 2 hari", late.due)
        assertNull(late.next)
    }

    @Test
    fun sizesAndKindsReadNaturally() {
        assertEquals(listOf("1 KB", "812 KB", "10 MB", "3,1 MB"), listOf(5L, 831_488L, 10 * MB, 3_250_586L).map(::sizeLabel))
        assertEquals("PDF", SubmitTexts.kinds(listOf(".pdf")))
        assertEquals("PDF, Word, dan ZIP", SubmitTexts.kinds(listOf(".pdf", ".doc", ".docx", ".zip")))
        assertEquals("PDF, Word, PowerPoint, dan beberapa jenis lain", SubmitTexts.kinds(listOf(".pdf", ".doc", ".xls", ".ppt", ".zip")))
        assertEquals("File", PickedFile("tugas", 4).asTaskFile().kind)
    }

    @Test
    fun everySampleEndsWhereItSays() = runTest {
        SampleSend.entries.filter { it.files.isNotEmpty() }.forEach { play ->
            val s = SubmitStore(list(report), SampleGate(play), { now }, zone, backgroundScope)
            s.pick("today", play.files)
            advanceTimeBy(1_000)
            if (s.sheet?.stage == SubmitStage.CONFIRM) s.ask(SubmitAsk.SEND)
            advanceTimeBy(20_000)
            if (play in listOf(SampleSend.SMOOTH, SampleSend.TWO, SampleSend.FOUR, SampleSend.SIX, SampleSend.SEVEN, SampleSend.EIGHT, SampleSend.TWELVE, SampleSend.MANY, SampleSend.FIVE)) assertNotNull(s.state.value.receipt) else assertEquals(SubmitStage.PROBLEM, s.sheet?.stage, play.name)
        }
    }

    private val doc = PickedFile("data.docx", 2 * MB)
    private val photo = PickedFile("alat.pdf", MB)

    @Test
    fun severalFilesGoInOneSend() = runTest {
        val gate = Gate()
        val list = list(report)
        val s = submit(list, gate)
        s.pick("today", listOf(pdf, doc)); runCurrent()
        assertEquals("Kumpulkan 2 file ini?", s.sheet!!.title)
        assertTrue(s.sheet!!.canAdd && !s.sheet!!.canChange && s.sheet!!.files.all { it.canRemove })
        s.add(listOf(photo))
        s.remove(1)
        // What changes in the list after the form was read costs no request.
        assertEquals(1, gate.forms)
        assertEquals(listOf("laporan.pdf", "alat.pdf"), s.sheet!!.files.map { it.file.name })
        s.ask(SubmitAsk.SEND); runCurrent()
        assertEquals(1, gate.sends)
        assertEquals(listOf("laporan.pdf", "alat.pdf"), gate.sent)
        assertEquals(2, list.detail("today")!!.handedInFiles.size)
        val receipt = s.state.value.receipt!!
        assertEquals("2 file, 4,1 MB", receipt.fileTitle)
        assertEquals("laporan.pdf dan alat.pdf", receipt.fileLine)
    }

    @Test
    fun aFileAloneIsChangedRatherThanRemoved() = runTest {
        val s = submit(list(report), Gate())
        s.pick("today", listOf(pdf, doc)); runCurrent()
        s.remove(0)
        assertTrue(s.sheet!!.canChange)
        s.remove(0)
        assertEquals(listOf("data.docx"), s.sheet!!.files.map { it.file.name })
    }

    @Test
    fun theOnesThatFitGoOnWithoutTheRest() = runTest {
        val gate = Gate()
        val s = submit(list(report), gate)
        s.pick("today", listOf(pdf, PickedFile("a.mp4", 5), doc, PickedFile("b.mp4", 5), photo.copy(bytes = 0)))
        // Known without asking SIKOLA, so it comes first.
        assertEquals("File ini kosong", s.sheet!!.title)
        assertEquals(listOf(SubmitAsk.DROP, SubmitAsk.CLOSE), s.asks())
        s.ask(SubmitAsk.DROP); runCurrent()
        assertEquals("Jenis 2 file tidak diterima", s.sheet!!.title)
        assertEquals(listOf("a.mp4", "b.mp4"), s.sheet!!.files.map { it.file.name })
        assertEquals("Lanjut tanpa 2 file ini", s.sheet!!.buttons.first().label)
        s.ask(SubmitAsk.DROP); runCurrent()
        assertEquals(SubmitStage.CONFIRM, s.sheet!!.stage)
        assertEquals(1, gate.forms)
        // Dropping is not sending.
        assertEquals(0, gate.sends)
    }

    @Test
    fun moreThanTheAssignmentTakesAreTakenOutByHand() = runTest {
        val s = submit(list(report), Gate(form = { FormAnswer.Ready(FormRules(fileCount = 1, maxFiles = 3)) }))
        s.pick("today", listOf(pdf, doc, photo)); runCurrent()
        assertEquals("Filenya terlalu banyak", s.sheet!!.title)
        assertTrue("menerima 2 file" in s.sheet!!.hint)
        assertFalse(SubmitAsk.SEND in s.asks())
        s.remove(2)
        assertEquals(SubmitStage.CONFIRM, s.sheet!!.stage)
        assertFalse(s.sheet!!.canAdd)
        val open = submit(list(report), Gate(form = { FormAnswer.Ready(FormRules()) }))
        open.pick("today", (0..20).map { PickedFile("$it.pdf", 5) }); runCurrent()
        assertTrue("paling banyak 20 file" in open.sheet!!.hint)
    }

    @Test
    fun twoFilesOfOneNameNeverReachSikola() = runTest {
        val gate = Gate()
        val s = submit(list(report), gate)
        s.pick("today", listOf(pdf, doc, pdf.copy(bytes = 7)))
        assertEquals("Ada nama file yang sama", s.sheet!!.title)
        s.ask(SubmitAsk.DROP); runCurrent()
        assertEquals(listOf("3,1 MB", "2 MB"), s.sheet!!.files.map { it.file.size })
    }

    @Test
    fun oneThatIsAlreadyThereHoldsUpOnlyItself() = runTest {
        val gate = Gate(answer = { SendAnswer.EXISTS })
        val s = submit(list(report), gate)
        s.pick("today", listOf(pdf, doc)); runCurrent(); s.ask(SubmitAsk.SEND); runCurrent()
        assertEquals(listOf("laporan.pdf"), s.sheet!!.files.map { it.file.name })
        s.ask(SubmitAsk.DROP)
        assertEquals(SubmitStage.CONFIRM, s.sheet!!.stage)
        assertEquals(1, gate.sends)
    }

    @Test
    fun theSheetFollowsTheFilesOneByOne() = runTest {
        val s = SubmitStore(list(report), SampleGate(SampleSend.MANY), { now }, zone, backgroundScope)
        s.pick("today", SampleSend.MANY.files); advanceTimeBy(1_000)
        s.ask(SubmitAsk.SEND); runCurrent()
        assertEquals("Mengirim file 1 dari 3", s.sheet!!.busy)
        advanceTimeBy(1_200)
        assertEquals("Mengirim file 2 dari 3", s.sheet!!.busy)
        assertEquals(listOf(FileMark.SENT, FileMark.SENDING, FileMark.NONE), s.sheet!!.files.map { it.mark })
        advanceTimeBy(2_200)
        assertEquals("Menyimpan di SIKOLA", s.sheet!!.busy)
        advanceTimeBy(1_000)
        assertEquals("laporan-aliran-pipa.pdf dan\u00a02\u00a0lagi", s.state.value.receipt!!.fileLine)
        assertEquals("a dan\u00a04\u00a0lagi", SubmitTexts.names(listOf("a", "b", "c", "d", "e")))
    }
}
