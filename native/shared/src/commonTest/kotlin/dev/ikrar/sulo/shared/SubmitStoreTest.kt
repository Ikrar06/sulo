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
        var order: SendOrder? = null
        var finishes = 0
        var finishAnswer: suspend () -> SendAnswer = { SendAnswer.SUBMITTED }
        var status: suspend () -> SubmissionStatus? = { SubmissionStatus("new", emptyList()) }
        override suspend fun check(taskId: String, files: List<PickedFile>) = SendResult(verdictOf(status(), files))
        override suspend fun send(taskId: String, order: SendOrder, onStep: (Int, Boolean) -> Unit): SendResult {
            sends++
            this.order = order
            sent = order.files.map { it.name }
            return answer().let { SendResult(it, if (it == SendAnswer.EXISTS) setOf(0) else emptySet(), statement) }
        }
        override suspend fun finish(taskId: String, agreed: String): SendResult { finishes++; this.agreed = agreed; return SendResult(finishAnswer()) }
        var agreed: String? = null
        var statement = ""
        var interrupted = mutableSetOf<String>()
        override suspend fun wasInterrupted(taskId: String) = taskId in interrupted
        override suspend fun forgetInterrupted(taskId: String) { interrupted -= taskId }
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
        assertEquals("Tepat waktu, masih 3 jam lagi", sheet.points[1].before)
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
        assertEquals("20.50, masih 3 jam", receipt.due)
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
        gate.status = { SubmissionStatus("submitted", listOf(pdf, doc)) }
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
        assertTrue(s.sheet!!.points.any { it.kind == PointKind.LIMITS })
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
        assertEquals(listOf(PointKind.TASK, PointKind.ON_TIME, PointKind.LIMITS), kinds(report, FormRules()))
        assertEquals(
            listOf(PointKind.TASK, PointKind.LATE, PointKind.LIMITS, PointKind.BESIDE, PointKind.GRADED, PointKind.LOCKS),
            kinds(report.copy(dueAt = now - 60, grade = "80 / 100"), FormRules(fileCount = 1, drafts = true)),
        )
        // A deadline of one's own says nothing about being late on SIKOLA.
        assertEquals(listOf(PointKind.TASK, PointKind.LIMITS), kinds(report.copy(dueAt = null, personalDueAt = now - 60), FormRules()))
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
            if (s.sheet?.statement?.isNotEmpty() == true) s.ask(SubmitAsk.AGREE)
            if (s.sheet?.stage == SubmitStage.CONFIRM) s.ask(SubmitAsk.SEND)
            advanceTimeBy(20_000)
            if (play in listOf(SampleSend.SMOOTH, SampleSend.TWO, SampleSend.FOUR, SampleSend.SIX, SampleSend.SEVEN, SampleSend.EIGHT, SampleSend.TWELVE, SampleSend.MANY, SampleSend.FIVE, SampleSend.DRAFTS, SampleSend.STATEMENT, SampleSend.LONG_NAME)) assertNotNull(s.state.value.receipt) else assertEquals(SubmitStage.PROBLEM, s.sheet?.stage, play.name)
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
        advanceTimeBy(700)
        assertEquals("Memastikan sudah terkumpul", s.sheet!!.busy)
        advanceTimeBy(1_000)
        assertEquals("laporan-aliran-pipa.pdf dan\u00a02\u00a0lagi", s.state.value.receipt!!.fileLine)
        assertEquals("a dan\u00a04\u00a0lagi", SubmitTexts.names(listOf("a", "b", "c", "d", "e")))
        assertEquals("a dan b", SubmitTexts.names(listOf("a", "b")))
        val long = "laporan-praktikum-aliran-pipa-kelompok-tiga.pdf"
        assertEquals("$long dan\u00a01\u00a0lagi", SubmitTexts.names(listOf(long, long)))
    }

    private val twoSteps = FormAnswer.Ready(FormRules(maxFiles = 3, drafts = true))

    @Test
    fun oneTapHandsInWhereTheLecturerAsksForTwoSteps() = runTest {
        val gate = Gate(form = { twoSteps })
        val list = list(report)
        val s = submit(list, gate)
        s.pick("today", listOf(pdf)); runCurrent()
        assertEquals(listOf(SubmitAsk.SEND, SubmitAsk.SAVE_DRAFT, SubmitAsk.CLOSE), s.asks())
        // It cannot be undone, so that is said before the tap and not after it.
        assertTrue(s.sheet!!.points.any { it.kind == PointKind.LOCKS })
        s.ask(SubmitAsk.SEND); runCurrent()
        assertTrue(gate.order!!.handIn)
        assertNotNull(s.state.value.receipt)
        assertTrue(list.detail("today")!!.done)
    }

    @Test
    fun aDraftIsNeverCalledHandedIn() = runTest {
        val gate = Gate(form = { twoSteps }, answer = { SendAnswer.DRAFT })
        val list = list(report)
        val s = submit(list, gate)
        s.pick("today", listOf(pdf)); runCurrent(); s.ask(SubmitAsk.SEND); runCurrent()
        assertNull(s.state.value.receipt)
        assertEquals("Masih draf, belum terkirim", s.sheet!!.title)
        assertEquals(SubmitStage.PROBLEM, s.sheet!!.stage)
        assertFalse(list.detail("today")!!.done)
        advanceTimeBy(3_600_000)
        assertEquals(0, gate.finishes)
        // Confirmed once already, so this tap sends it; the file itself does not go a second time.
        s.ask(SubmitAsk.FINISH); runCurrent()
        assertEquals(1 to 1, gate.sends to gate.finishes)
        assertNotNull(s.state.value.receipt)
        assertEquals(listOf("laporan.pdf"), list.detail("today")!!.handedInFiles.map { it.name })
    }

    @Test
    fun aDraftOfOnesOwnChoiceWaitsUntilItIsSent() = runTest {
        val gate = Gate(form = { twoSteps }, answer = { SendAnswer.DRAFT })
        val list = list(report)
        val s = submit(list, gate)
        s.pick("today", listOf(pdf)); runCurrent(); s.ask(SubmitAsk.SAVE_DRAFT); runCurrent()
        assertFalse(gate.order!!.handIn)
        assertEquals("Tersimpan sebagai draf", s.sheet!!.title)
        assertEquals(SubmitStage.DRAFT, s.sheet!!.stage)
        s.ask(SubmitAsk.CLOSE)
        val waiting = list.detail("today")!!
        assertEquals(MainAction.FINISH, waiting.main)
        assertEquals("Masih draf", waiting.figures.last().value)
        assertEquals(Texts.DRAFT_FILES, waiting.filesTitle)
        assertNotNull(waiting.reminder)

        gate.form = { FormAnswer.Ready(FormRules(fileCount = 1, maxFiles = 1, drafts = true)) }
        s.finish("today"); runCurrent()
        // A full assignment does not stand in the way of what is there already.
        assertEquals("Kirim draf ini?", s.sheet!!.title)
        assertEquals(listOf(SubmitAsk.SEND, SubmitAsk.CLOSE), s.asks())
        assertFalse(s.sheet!!.canAdd || s.sheet!!.canChange || s.sheet!!.files.any { it.canRename || it.canRemove })
        assertEquals(0, gate.finishes)
        s.ask(SubmitAsk.SEND); runCurrent()
        assertEquals(1 to 1, gate.sends to gate.finishes)
        assertTrue(list.detail("today")!!.done)
        assertEquals("Selesai", list.detail("today")!!.figures.last().value)
    }

    @Test
    fun aDraftMadeOnSikolaCanBeFinishedAndAddedTo() = runTest {
        val gate = Gate(form = { FormAnswer.Ready(FormRules(fileCount = 1, maxFiles = 3, drafts = true)) })
        val list = list(report.copy(draft = listOf(pdf)))
        assertEquals("laporan.pdf", list.detail("today")!!.handedInFiles.single().name)
        val s = submit(list, gate)
        s.pick("today", listOf(doc)); runCurrent()
        assertTrue(s.sheet!!.points.any { it.kind == PointKind.BESIDE })
        s.ask(SubmitAsk.SEND); runCurrent()
        assertEquals(listOf("laporan.pdf", "data.docx"), list.detail("today")!!.handedInFiles.map { it.name })
    }

    @Test
    fun aLostEndIsReadFromWhatSikolaSaysAfterwards() = runTest {
        fun lost(after: SubmissionStatus?, form: FormAnswer = twoSteps): Pair<SubmitStore, TaskListStore> {
            val gate = Gate(form = { twoSteps }, answer = { SendAnswer.CUT_OFF })
            val list = list(report)
            val s = submit(list, gate)
            s.pick("today", listOf(pdf)); runCurrent(); s.ask(SubmitAsk.SEND); runCurrent()
            gate.status = { after }
            gate.form = { form }
            s.ask(SubmitAsk.CHECK_AGAIN); runCurrent()
            assertEquals(1, gate.sends)
            return s to list
        }
        assertNotNull(lost(SubmissionStatus("submitted", listOf(pdf))).first.state.value.receipt)
        // More files than before, or no form any more, is not enough without the status and the file itself.
        val more = FormAnswer.Ready(FormRules(fileCount = 2, maxFiles = 3))
        assertNull(lost(SubmissionStatus("submitted", listOf(doc)), more).first.state.value.receipt)
        assertNull(lost(SubmissionStatus("submitted", listOf(doc)), FormAnswer.HandedIn).first.state.value.receipt)
        assertEquals("Belum pasti terkirim", lost(null).first.sheet!!.title)
        val (kept, list) = lost(SubmissionStatus("draft", listOf(pdf)))
        assertEquals("Masih draf, belum terkirim", kept.sheet!!.title)
        assertEquals("Masih draf", list.detail("today")!!.figures.last().value)
        assertEquals(SubmitStage.CONFIRM, lost(SubmissionStatus("new", emptyList())).first.sheet!!.stage)
    }

    @Test
    fun finishingThatFailsKeepsTheDraft() = runTest {
        val gate = Gate(form = { FormAnswer.Ready(FormRules(fileCount = 1, drafts = true)) })
        val list = list(report.copy(draft = listOf(pdf)))
        val s = submit(list, gate)
        gate.finishAnswer = { SendAnswer.FAILED }
        s.finish("today"); runCurrent(); s.ask(SubmitAsk.SEND); runCurrent()
        assertTrue("aman sebagai draf" in s.sheet!!.hint)
        gate.finishAnswer = { SendAnswer.CUT_OFF }
        gate.status = { SubmissionStatus("draft", listOf(pdf)) }
        s.ask(SubmitAsk.CHECK_AGAIN); runCurrent(); s.ask(SubmitAsk.SEND); runCurrent()
        s.ask(SubmitAsk.CHECK_AGAIN); runCurrent()
        assertEquals("Masih draf, belum terkirim", s.sheet!!.title)
        assertEquals(MainAction.FINISH, list.detail("today")!!.main)
        gate.form = { FormAnswer.Ready(FormRules(drafts = true)) }
        s.close(); s.finish("today"); runCurrent()
        assertEquals("SIKOLA belum menyimpannya", s.sheet!!.title)
    }

    @Test
    fun theStatementIsOnlyEverTickedByTheStudent() = runTest {
        val gate = Gate(form = { FormAnswer.Ready(FormRules(drafts = true, statement = "Hasil kerjaku sendiri.")) })
        val s = submit(list(report), gate)
        s.pick("today", listOf(pdf)); runCurrent()
        assertFalse(s.sheet!!.agreed || s.sheet!!.buttons.first().enabled)
        s.ask(SubmitAsk.SEND); runCurrent()
        assertEquals(0, gate.sends)
        s.ask(SubmitAsk.AGREE)
        assertTrue(s.sheet!!.agreed && s.sheet!!.buttons.first().enabled)
        s.ask(SubmitAsk.SEND); runCurrent()
        assertEquals(s.sheet?.statement ?: gate.order!!.agreed, gate.order!!.agreed)
        assertTrue(gate.order!!.agreed.isNotEmpty())
        // The next one is asked again.
        s.leaveReceipt(); s.pick("today", listOf(doc)); runCurrent()
        assertFalse(s.sheet!!.agreed)
    }

    @Test
    fun whatIsHandedInForGoodIsSaidPlainly() = runTest {
        val s = submit(list(report), Gate(form = { FormAnswer.HandedIn }))
        s.pick("today", listOf(pdf)); runCurrent()
        assertEquals("Tugas ini sudah terkumpul", s.sheet!!.title)
        assertTrue(s.sheet!!.files.isEmpty())
        assertEquals(listOf(SubmitAsk.OPEN_SIKOLA, SubmitAsk.CLOSE), s.asks())
    }

    @Test
    fun aFileGoesUnderTheNameTheStudentGivesIt() = runTest {
        val gate = Gate()
        val s = submit(list(report), gate)
        s.pick("today", listOf(pdf.copy(name = "scan 001.PDF"), doc)); runCurrent()
        s.startRename(0)
        assertEquals(SubmitStage.NAMING, s.sheet!!.stage)
        assertEquals(NameField("scan 001", ".PDF"), s.sheet!!.naming)
        listOf("" to false, "a/b" to false, "data" to true, " Laporan akhir " to true).forEach { (text, ready) -> assertEquals(ready, s.nameReady(text), text) }
        assertEquals("Tanda seperti / : * ? tidak bisa dipakai.", s.nameHint("a?"))
        s.rename("a/b")
        assertEquals(SubmitStage.NAMING, s.sheet!!.stage)
        // The ending is kept, and not doubled when it is typed as well.
        s.rename("Laporan akhir.pdf")
        assertEquals("Laporan akhir.PDF", s.sheet!!.files.first().file.name)
        s.startRename(1)
        assertEquals("Nama file aslinya tetap sama.", s.nameHint("Laporan akhir"))
        s.ask(SubmitAsk.BACK)
        assertEquals(SubmitStage.CONFIRM, s.sheet!!.stage)
        s.ask(SubmitAsk.SEND); runCurrent()
        assertEquals(1, gate.forms)
        assertEquals(listOf("Laporan akhir.PDF", "data.docx"), gate.sent)
    }

    @Test
    fun troubleWithANameIsSolvedRightThere() = runTest {
        val gate = Gate()
        val s = submit(list(report), gate)
        s.pick("today", listOf(doc, pdf.copy(name = "laporan: revisi?.pdf")))
        assertEquals(listOf(SubmitAsk.RENAME, SubmitAsk.DROP, SubmitAsk.CLOSE), s.asks())
        s.ask(SubmitAsk.RENAME)
        assertEquals(NameField("laporan: revisi?", ".pdf"), s.sheet!!.naming)
        s.rename("laporan revisi"); runCurrent()
        assertEquals(SubmitStage.CONFIRM, s.sheet!!.stage)
        gate.answer = { SendAnswer.EXISTS }
        s.ask(SubmitAsk.SEND); runCurrent()
        s.ask(SubmitAsk.RENAME)
        s.rename("data")
        assertEquals("data.docx", s.sheet!!.files.first().file.name)
        s.startRename(1); assertFalse(s.nameReady("laporan revisi").not())
        // The same name twice is refused while it is typed.
        s.rename("x"); s.startRename(1)
        assertEquals("Nama ini sudah dipakai file lain.", submit(list(report), gate).let { other ->
            other.pick("today", listOf(pdf, photo)); runCurrent(); other.startRename(1); other.nameHint("laporan")
        })
    }

    @Test
    fun anEndedSessionLeadsToSigningInAndKeepsTheFiles() = runTest {
        var ended = 0
        val gate = Gate(form = { FormAnswer.SignIn })
        val s = SubmitStore(list(report), gate, { now }, zone, backgroundScope, onSessionEnded = { ended++ })
        s.pick("today", listOf(pdf)); runCurrent()
        assertEquals(1, ended)
        assertEquals(listOf(SubmitAsk.SIGN_IN, SubmitAsk.CHECK_AGAIN, SubmitAsk.CLOSE), s.asks())
        gate.form = { FormAnswer.Ready(FormRules()) }
        s.ask(SubmitAsk.CHECK_AGAIN); runCurrent()
        assertEquals(listOf("laporan.pdf"), s.sheet!!.files.map { it.file.name })
        assertEquals(SubmitStage.CONFIRM, s.sheet!!.stage)
    }

    @Test
    fun whatSikolaDoesNotConfirmIsNeverCalledHandedIn() = runTest {
        for (answer in SendAnswer.entries - SendAnswer.SUBMITTED) {
            val list = list(report)
            val s = submit(list, Gate(answer = { answer }))
            s.pick("today", listOf(pdf)); runCurrent(); s.ask(SubmitAsk.SEND); runCurrent()
            assertNull(s.state.value.receipt, "$answer")
            assertFalse(list.detail("today")!!.done, "$answer")
            assertNotNull(s.sheet, "$answer")
        }
    }

    /** Words the student has not seen are never agreed to for them. */
    @Test
    fun aDraftWithNewWordsAsksForThemFirst() = runTest {
        val gate = Gate(answer = { SendAnswer.DRAFT }).apply { statement = "Ini karyaku sendiri." }
        val s = submit(list(report), gate)
        s.pick("today", listOf(pdf)); runCurrent(); s.ask(SubmitAsk.SEND); runCurrent()
        s.ask(SubmitAsk.FINISH); runCurrent()
        assertEquals(0, gate.finishes)
        assertEquals("Ini karyaku sendiri.", s.sheet!!.statement)
        s.ask(SubmitAsk.AGREE); s.ask(SubmitAsk.SEND); runCurrent()
        assertEquals("Ini karyaku sendiri.", gate.agreed)
        assertNotNull(s.state.value.receipt)
    }

    @Test
    fun aGroupsDraftIsFinishedOnSikola() = runTest {
        val list = list(report)
        val s = submit(list, Gate(answer = { SendAnswer.DRAFT_ELSEWHERE }))
        s.pick("today", listOf(pdf)); runCurrent(); s.ask(SubmitAsk.SEND); runCurrent()
        assertEquals(listOf(SubmitAsk.OPEN_SIKOLA, SubmitAsk.CLOSE), s.asks())
        assertEquals(MainAction.HAND_IN_ON_SIKOLA, list.detail("today")!!.main)
        s.close(); s.finish("today"); runCurrent()
        assertNull(s.sheet)
    }

    @Test
    fun aSendSuloDidNotSeeTheEndOfIsToldOnce() = runTest {
        val gate = Gate().apply { interrupted += "today" }
        val s = submit(list(report, quiz), gate)
        s.resume("quiz"); runCurrent()
        assertNull(s.sheet)
        s.resume("today"); runCurrent()
        assertEquals("Belum pasti terkirim", s.sheet?.title)
        s.close(); runCurrent()
        assertTrue(gate.interrupted.isEmpty())
        s.resume("today"); runCurrent()
        assertNull(s.sheet)
    }

    @Test
    fun handingInFollowsTheSwitch() = runTest {
        val list = list(report, on = false)
        assertEquals(MainAction.HAND_IN_ON_SIKOLA, list.detail("today")!!.main)
        list.allowSubmit(true)
        assertEquals(MainAction.SUBMIT, list.detail("today")!!.main)
        list.allowSubmit(false)
        val gate = Gate()
        submit(list, gate).pick("today", listOf(pdf)); runCurrent()
        assertEquals(0, gate.forms)
    }

    @Test
    fun nothingIsLeftAfterTheStudentLeft() = runTest {
        val s = submit(list(report), Gate(answer = { SendAnswer.CUT_OFF }))
        s.pick("today", listOf(pdf)); runCurrent(); s.ask(SubmitAsk.SEND); runCurrent()
        s.forget()
        s.resume("today"); runCurrent()
        assertEquals(SubmitState(), s.state.value)
    }
}
