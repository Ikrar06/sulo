package dev.ikrar.sulo.shared

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone

/**
 * Files on their way into one assignment: chosen, checked against the form, confirmed, sent together. Every step forward is a
 * tap of the student's own; the store never sends, or tries again, by itself. Called from the main thread only.
 */
public class SubmitStore(
    private val tasks: TaskListStore,
    private val gate: SubmissionGate,
    private val clock: SuloClock,
    private val zone: TimeZone,
    private val scope: CoroutineScope,
    /** The task whose last send never came back, because Sulo was closed in the middle. */
    private var unsure: String? = null,
    private val samples: List<PickedFile> = emptyList(),
) {
    private sealed interface Step {
        data object Checking : Step
        data object Confirm : Step
        data object Sending : Step
        data class Stopped(val problem: SubmitProblem, val which: Set<Int> = emptySet()) : Step
    }

    private var step: Step? = null
    private var taskId = ""
    private var files: List<PickedFile> = emptyList()

    /** Null until the form has been read for this task. */
    private var rules: FormRules? = null
    private var uploaded = 0
    private var sentAt = 0L

    /** How many files the form counted before a send whose end nobody saw. */
    private var before: Int? = null
    private var receipt: Receipt? = null
    private var job: Job? = null

    private val mutable = MutableStateFlow(SubmitState())
    public val state: StateFlow<SubmitState> = mutable.asStateFlow()

    /** For Swift, which needs something to draw before the first [observe] call comes back. */
    public fun current(): SubmitState = state.value

    /** For Swift, which cannot collect a flow by itself. */
    public fun observe(onState: (SubmitState) -> Unit): Subscription {
        val job = state.onEach { onState(it) }.launchIn(scope)
        return Subscription { job.cancel() }
    }

    /** Files were chosen for this task, in place of any before. Only looks at them and at the form; nothing is sent. */
    public fun pick(taskId: String, files: List<PickedFile>) {
        if (files.isEmpty() || step == Step.Sending || !tasks.canSubmit(taskId)) return
        this.taskId = taskId
        this.files = files
        rules = null
        before = null
        if (unsure == taskId) unsure = null
        review()
    }

    /** "Tambah file": beside those already in the list. */
    public fun add(files: List<PickedFile>) {
        if (files.isEmpty() || step != Step.Confirm) return
        this.files += files
        review()
    }

    /** Takes one out of the list; on the phone itself it stays where it is. */
    public fun remove(place: Int) {
        if (sheet()?.files?.getOrNull(place)?.canRemove != true) return
        files = files.filterIndexed { i, _ -> i != place }
        review()
    }

    /** The trial's own files, taken instead of opening the phone's picker; empty when that should open. */
    public fun sample(more: Boolean): List<PickedFile> =
        if (more && samples.isNotEmpty()) listOf(PickedFile("lampiran-${files.size}.pdf", MB)) else samples

    /** What a button of the sheet asked. Choosing files and opening SIKOLA happen outside. */
    public fun ask(what: SubmitAsk): Unit = when (what) {
        SubmitAsk.SEND -> send()
        SubmitAsk.CHECK_AGAIN -> checkAgain()
        SubmitAsk.DROP -> drop()
        SubmitAsk.CLOSE -> close()
        SubmitAsk.PICK, SubmitAsk.OPEN_SIKOLA -> Unit
    }

    /** Leaves everything as it was. Not while a file is being saved. */
    public fun close() {
        if (step == null || step == Step.Sending) return
        job?.cancel()
        if (stoppedBy(SubmitProblem.CUT_OFF)) unsure = null
        step = null
        files = emptyList()
        publish()
    }

    /** The task was opened: says so once when its last send was cut off. */
    public fun resume(taskId: String) {
        if (step != null || unsure != taskId || !tasks.canSubmit(taskId)) return
        this.taskId = taskId
        files = emptyList()
        stop(SubmitProblem.CUT_OFF)
    }

    public fun leaveReceipt() {
        receipt = null
        publish()
    }

    private fun stoppedBy(problem: SubmitProblem) = (step as? Step.Stopped)?.problem == problem

    /** Reads the form afresh. After a send that was cut off it also tells whether the files did arrive. */
    private fun checkAgain() {
        val lost = stoppedBy(SubmitProblem.CUT_OFF)
        if (files.isEmpty() || !lost && !stoppedBy(SubmitProblem.FAILED)) return
        if (lost) before = rules?.fileCount
        unsure = null
        rules = null
        review()
    }

    private fun drop() {
        val bad = (step as? Step.Stopped)?.which ?: return
        val left = files.filterIndexed { i, _ -> i !in bad }
        if (left.isEmpty()) return
        files = left
        review()
    }

    /** Whether they may go. The form is read once for a task; a list that changes after that costs no request. */
    private fun review() {
        job?.cancel()
        obstacleOf(files, rules)?.let { return stop(it.problem, it.which) }
        if (rules == null) readForm() else go(Step.Confirm)
    }

    private fun readForm() {
        go(Step.Checking)
        job = scope.launch {
            when (val answer = asked(FormAnswer.Failed) { gate.prepare(taskId) }) {
                is FormAnswer.Ready -> {
                    val had = before
                    rules = answer.rules
                    before = null
                    if (had != null && answer.rules.fileCount >= had + files.size) arrived() else review()
                }
                FormAnswer.Closed -> stop(SubmitProblem.CLOSED)
                FormAnswer.Unsupported -> stop(SubmitProblem.UNSUPPORTED)
                FormAnswer.Failed -> stop(SubmitProblem.FAILED)
            }
        }
    }

    private fun send() {
        if (files.isEmpty() || step != Step.Confirm) return
        uploaded = 0
        sentAt = clock.now()
        go(Step.Sending)
        unsure = taskId
        job = scope.launch {
            // An error nobody foresaw may have come after the files did, so it counts as cut off, not as failed.
            val result = asked(SendResult(SendAnswer.CUT_OFF)) { gate.send(taskId, files, ::seenUploaded) }
            if (result.answer != SendAnswer.CUT_OFF) unsure = null
            when (result.answer) {
                SendAnswer.SUBMITTED -> {
                    sentAt = clock.now()
                    arrived()
                }
                SendAnswer.EXISTS -> stop(SubmitProblem.EXISTS, setOfNotNull(result.file))
                SendAnswer.NOT_SAVED -> stop(SubmitProblem.NOT_SAVED)
                SendAnswer.CLOSED -> stop(SubmitProblem.CLOSED)
                SendAnswer.UNSUPPORTED -> stop(SubmitProblem.UNSUPPORTED)
                SendAnswer.FAILED -> stop(SubmitProblem.FAILED)
                SendAnswer.CUT_OFF -> stop(SubmitProblem.CUT_OFF)
            }
        }
    }

    private fun seenUploaded(count: Int) {
        uploaded = count
        publish()
    }

    private suspend fun <T> asked(otherwise: T, call: suspend () -> T): T = try {
        call()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        otherwise
    }

    private fun arrived() {
        val at = sentAt
        val task = tasks.find(taskId)
        tasks.handedIn(taskId, files.map { it.asTaskFile() }, at)
        receipt = task?.let { receiptOf(it, files, at, tasks.others(taskId), zone) }
        step = null
        files = emptyList()
        publish()
    }

    /** Without [which] it is about all of them. */
    private fun stop(problem: SubmitProblem, which: Set<Int> = emptySet()) =
        go(Step.Stopped(problem, which.ifEmpty { files.indices.toSet() }))

    private fun go(next: Step) {
        step = next
        publish()
    }

    private fun publish() {
        mutable.value = SubmitState(sheet(), receipt)
    }

    private fun sheet(): SubmitSheet? {
        val step = step ?: return null
        val task = tasks.find(taskId) ?: return null
        val sending = listOf(SubmitButton(SubmitTexts.SEND, SubmitAsk.SEND, ButtonLook.EMBER))
        val cancel = listOf(SubmitButton(Texts.CANCEL, SubmitAsk.CLOSE, ButtonLook.PLAIN))
        val rules = rules ?: FormRules()
        val confirm = step == Step.Confirm
        val base = SubmitSheet(
            taskId, SubmitStage.CHECKING, SubmitTexts.confirm(files.size), lines(step),
            canChange = confirm && files.size == 1, canAdd = confirm && files.size < roomIn(rules), room = SubmitTexts.room(rules, files.size),
            boxed = true, points = emptyList(), hint = "", busy = "", buttons = emptyList(), link = task.link,
        )
        return when (step) {
            Step.Checking -> base.copy(busy = SubmitTexts.CHECKING, buttons = cancel)
            Step.Confirm -> base.copy(stage = SubmitStage.CONFIRM, points = pointsOf(task, rules, clock.now()), buttons = sending + cancel)
            Step.Sending -> base.copy(
                stage = SubmitStage.SENDING, title = SubmitTexts.SENDING, hint = SubmitTexts.STAY,
                busy = SubmitTexts.progress(uploaded, files.size),
            )
            is Step.Stopped -> base.copy(
                stage = SubmitStage.PROBLEM,
                title = SubmitTexts.title(step.problem, step.which.size),
                boxed = step.problem == SubmitProblem.CUT_OFF || files.size > 1,
                hint = SubmitTexts.hint(step.problem, rules, files.size),
                buttons = buttonsOf(step.problem, step.which.size, others = step.which.size < files.size),
            )
        }
    }

    private fun lines(step: Step): List<SheetFile> {
        // As drawn: a closed task has no file to talk about.
        if (stoppedBy(SubmitProblem.CLOSED) || stoppedBy(SubmitProblem.UNSUPPORTED)) return emptyList()
        val removable = files.size > 1 && (step == Step.Confirm || stoppedBy(SubmitProblem.TOO_MANY))
        val shown = (step as? Step.Stopped)?.which ?: files.indices.toSet()
        return files.withIndex().filter { it.index in shown }.map { (i, file) ->
            val mark = when {
                step != Step.Sending || files.size == 1 -> FileMark.NONE
                i < uploaded -> FileMark.SENT
                i == uploaded -> FileMark.SENDING
                else -> FileMark.NONE
            }
            SheetFile(file.asTaskFile(), mark, removable)
        }
    }

    public companion object {
        /** The trial's store: a made-up form and a made-up answer, no request anywhere. */
        public fun sample(tasks: TaskListStore, clock: SuloClock, play: SampleSend): SubmitStore =
            SubmitStore(
                tasks, SampleGate(play), clock, TimeZone.currentSystemDefault(), MainScope(),
                unsure = SAMPLE_TASK.takeIf { play == SampleSend.KILLED },
                samples = play.files,
            )
    }
}
