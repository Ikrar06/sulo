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
    /** SIKOLA answered, so what is kept of the task may be newer than the screens. */
    private val onAnswered: () -> Unit = {},
    /** SIKOLA wants the student to sign in again. */
    private val onSessionEnded: () -> Unit = {},
) {
    private sealed interface Step {
        data object Checking : Step
        data object Confirm : Step

        /** A new name is being typed; [back] is where it was asked for. */
        data class Naming(val place: Int, val back: Step) : Step
        data object Sending : Step

        /** Taking everything back: [answer] null before it was asked for, or while [busy]. */
        data class TakingBack(val answer: TakeBackAnswer? = null, val busy: Boolean = false) : Step
        data class Stopped(val problem: SubmitProblem, val which: Set<Int> = emptySet()) : Step
    }

    private var step: Step? = null
    private var taskId = ""
    private var files: List<PickedFile> = emptyList()

    /** The handed-in file that goes: [files] takes its place, or nothing does. */
    private var drop: TaskFile? = null
    private val removing get() = drop != null && files.isEmpty()
    private val working get() = step == Step.Sending || (step as? Step.TakingBack)?.busy == true

    /** Null until the form has been read for this task. */
    private var rules: FormRules? = null

    /** The files are on SIKOLA already, as a draft: only handing them in is left. */
    private var saved = false

    /** Whether the student ticked SIKOLA's statement. */
    private var agreed = false

    /** Only a draft was asked for. */
    private var keeping = false
    private var uploaded = 0
    private var stored = false
    private var sentAt = 0L

    private var receipt: Receipt? = null
    private var job: Job? = null
    private var looking: Job? = null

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
        if (files.isEmpty() || working || !tasks.canSubmit(taskId)) return
        // "Ganti" inside the sheet chooses again, still for the same place.
        val place = drop.takeIf { step != null && this.taskId == taskId }
        start(taskId, if (place == null) files else files.take(1), saved = false, drop = place)
    }

    /** Another file for the place of [old], which is handed in. */
    public fun replace(taskId: String, old: TaskFile, files: List<PickedFile>) {
        if (files.isEmpty() || working || !tasks.mayChange(taskId)) return
        start(taskId, files.take(1), saved = false, drop = old)
    }

    /** Takes one handed-in file out of several. Asks before SIKOLA is told. */
    public fun removeHandedIn(taskId: String, old: TaskFile) {
        if (working || !tasks.mayChange(taskId) || tasks.find(taskId)?.handedInFiles.orEmpty().size < 2) return
        start(taskId, emptyList(), saved = false, drop = old)
    }

    /** "Batalkan pengumpulan": only asks, nothing goes to SIKOLA yet. */
    public fun askTakeBack(taskId: String) {
        if (working || !tasks.mayChange(taskId)) return
        job?.cancel()
        this.taskId = taskId
        files = emptyList()
        drop = null
        go(Step.TakingBack())
    }

    /** [look]: only asks SIKOLA what became of the last try. */
    private fun takeBack(look: Boolean) {
        val at = step as? Step.TakingBack ?: return
        if (at.busy || look != (at.answer == TakeBackAnswer.CUT_OFF)) return
        go(Step.TakingBack(busy = true))
        job = scope.launch {
            val answer = asked(TakeBackAnswer.CUT_OFF) { if (look) gate.checkTakenBack(taskId) else gate.takeBack(taskId) }
            if (answer == TakeBackAnswer.SIGN_IN) onSessionEnded()
            if (answer == TakeBackAnswer.DONE) {
                step = null
                tasks.takenBack(taskId)
                publish()
            } else {
                go(Step.TakingBack(answer))
            }
            onAnswered()
        }
    }

    /** "Kirim draf ini": what SIKOLA has kept as a draft, by whichever way it came there. Asks before anything is sent. */
    public fun finish(taskId: String) {
        val draft = tasks.find(taskId)?.draft.orEmpty()
        if (draft.isEmpty() || tasks.find(taskId)?.draftElsewhere == true || working || !tasks.canSubmit(taskId)) return
        start(taskId, draft, saved = true)
    }

    private fun start(taskId: String, files: List<PickedFile>, saved: Boolean, drop: TaskFile? = null) {
        this.taskId = taskId
        this.files = files
        this.saved = saved
        this.drop = drop
        rules = null
        agreed = false
        keeping = false
        if (unsure == taskId) unsure = null
        review()
    }

    /** "Tambah file": beside those already in the list. */
    public fun add(files: List<PickedFile>) {
        if (files.isEmpty() || saved || drop != null || step != Step.Confirm) return
        this.files += files
        review()
    }

    /** Takes one out of the list; on the phone itself it stays where it is. */
    public fun remove(place: Int) {
        if (sheet()?.files?.getOrNull(place)?.canRemove != true) return
        files = files.filterIndexed { i, _ -> i != place }
        review()
    }

    /** Tapped on a file's name: another one can be typed for it. On the phone itself it keeps its own. */
    public fun startRename(place: Int) {
        val back = step ?: return
        if (lines(back).none { it.place == place && it.canRename }) return
        go(Step.Naming(place, back))
    }

    /** What the line under the field says while [text] is in it. */
    public fun nameHint(text: String): String = SubmitTexts.nameHint(nameProblem(text))

    public fun nameReady(text: String): Boolean = text.isNotBlank() && nameProblem(text) == null

    /** Takes over the typed name. A list that changes after the form was read costs no request. */
    public fun rename(text: String) {
        val place = (step as? Step.Naming)?.place ?: return
        if (!nameReady(text)) return
        files = files.mapIndexed { i, file -> if (i == place) file.renamed(text) else file }
        review()
    }

    private fun nameProblem(text: String): SubmitProblem? {
        val place = (step as? Step.Naming)?.place ?: return null
        if (text.isBlank()) return null
        val next = files[place].renamed(text)
        return when {
            problemOf(next) == SubmitProblem.BAD_NAME -> SubmitProblem.BAD_NAME
            files.withIndex().any { (i, file) -> i != place && file.name == next.name } -> SubmitProblem.SAME_NAME
            else -> null
        }
    }

    /** The trial's own files, taken instead of opening the phone's picker; empty when that should open. */
    public fun sample(more: Boolean): List<PickedFile> =
        if (more && samples.isNotEmpty()) listOf(PickedFile("lampiran-${files.size}.pdf", MB)) else samples

    /** What a button of the sheet asked. Choosing files and opening SIKOLA happen outside. */
    public fun ask(what: SubmitAsk): Unit = when (what) {
        SubmitAsk.SEND -> send(handIn = true)
        SubmitAsk.SAVE_DRAFT -> send(handIn = false)
        SubmitAsk.FINISH -> finishDraft()
        SubmitAsk.AGREE -> agree()
        SubmitAsk.RENAME -> (step as? Step.Stopped)?.which?.firstOrNull()?.let(::startRename) ?: Unit
        SubmitAsk.BACK -> (step as? Step.Naming)?.back?.let(::go) ?: Unit
        SubmitAsk.CHECK_AGAIN -> checkAgain()
        SubmitAsk.DROP -> drop()
        SubmitAsk.TAKE_BACK -> takeBack(look = false)
        SubmitAsk.LOOK_AGAIN -> takeBack(look = true)
        SubmitAsk.CLOSE -> close()
        SubmitAsk.NAME, SubmitAsk.PICK, SubmitAsk.OPEN_SIKOLA, SubmitAsk.SIGN_IN -> Unit
    }

    /** Leaves everything as it was. Not while a file is being saved. */
    public fun close() {
        if (step == null || working) return
        job?.cancel()
        if (stoppedBy(SubmitProblem.CUT_OFF) || (step as? Step.TakingBack)?.answer == TakeBackAnswer.CUT_OFF) {
            unsure = null
            val told = taskId
            scope.launch { asked(Unit) { gate.forgetInterrupted(told) } }
        }
        step = null
        files = emptyList()
        publish()
    }

    /** The student left: what they had chosen or sent is no longer spoken of. */
    internal fun forget() {
        job?.cancel()
        looking?.cancel()
        unsure = null
        step = null
        files = emptyList()
        receipt = null
        publish()
    }

    /**
     * Files came from another app. A question that is still open makes room for them. A send that is under way, or one whose end
     * nobody saw, does not: they wait for it.
     */
    internal fun giveWay() {
        if (!stoppedBy(SubmitProblem.CUT_OFF)) close()
    }

    /** The task was opened: says so once when its last send was cut off. */
    public fun resume(taskId: String) {
        looking?.cancel()
        if (step != null || !tasks.canSubmit(taskId)) return
        if (unsure == taskId) return tellUnsure(taskId)
        looking = scope.launch {
            if (!asked(false) { gate.wasInterrupted(taskId) }) return@launch
            val isBack = asked(false) { gate.wasTakingBack(taskId) }
            if (step != null) return@launch
            if (isBack) tellNotSureTakenBack(taskId) else tellUnsure(taskId)
        }
    }

    private fun tellNotSureTakenBack(taskId: String) {
        this.taskId = taskId
        files = emptyList()
        drop = null
        saved = false
        go(Step.TakingBack(TakeBackAnswer.CUT_OFF))
    }

    private fun tellUnsure(taskId: String) {
        this.taskId = taskId
        files = emptyList()
        drop = null
        saved = false
        stop(SubmitProblem.CUT_OFF)
    }

    public fun leaveReceipt() {
        receipt = null
        publish()
    }

    private fun stoppedBy(problem: SubmitProblem) = (step as? Step.Stopped)?.problem == problem

    /** Reads the form afresh. After a send that was cut off, what became of it is asked first. */
    private fun checkAgain() {
        if (files.isEmpty() && !removing) return
        if (stoppedBy(SubmitProblem.CUT_OFF)) return askWhatBecame()
        if (!stoppedBy(SubmitProblem.FAILED) && !stoppedBy(SubmitProblem.SIGN_IN)) return
        rules = null
        review()
    }

    /** Held to the same rule as a send that was seen to its end: counting files, or a form that is gone, proves nothing. */
    private fun askWhatBecame() {
        go(Step.Checking)
        job = scope.launch {
            val result = asked(SendResult(SendAnswer.CUT_OFF)) { gate.check(taskId, files) }
            if (result.answer != SendAnswer.CUT_OFF && result.answer != SendAnswer.SIGN_IN) unsure = null
            when (result.answer) {
                SendAnswer.SUBMITTED -> arrived()
                SendAnswer.DRAFT, SendAnswer.DRAFT_ELSEWHERE -> drafted(result)
                SendAnswer.NOT_SAVED -> {
                    rules = null
                    review()
                }
                SendAnswer.UNCONFIRMED -> stop(SubmitProblem.UNCONFIRMED)
                SendAnswer.SIGN_IN -> {
                    onSessionEnded()
                    stop(SubmitProblem.CUT_OFF)
                }
                else -> stop(SubmitProblem.CUT_OFF)
            }
            onAnswered()
        }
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
        if (!saved) obstacleOf(files, rules, isMade = drop != null)?.let { return stop(it.problem, it.which) }
        if (rules == null) readForm() else go(Step.Confirm)
    }

    private fun readForm() {
        go(Step.Checking)
        job = scope.launch {
            when (val answer = asked(FormAnswer.Failed) { gate.prepare(taskId) }) {
                is FormAnswer.Ready -> {
                    // One goes, so it counts as gone already.
                    val gone = if (drop == null) 0 else 1
                    rules = answer.rules.copy(fileCount = maxOf(0, answer.rules.fileCount - gone))
                    when {
                        // Removed on SIKOLA in the meantime.
                        saved && answer.rules.fileCount == 0 -> stop(SubmitProblem.NOT_SAVED)
                        gone > 0 && answer.rules.fileCount == 0 || removing && answer.rules.fileCount < 2 -> stop(SubmitProblem.GONE)
                        else -> review()
                    }
                }
                FormAnswer.HandedIn -> stop(SubmitProblem.HANDED_IN)
                FormAnswer.Closed -> stop(SubmitProblem.CLOSED)
                FormAnswer.Unsupported -> stop(SubmitProblem.UNSUPPORTED)
                FormAnswer.SignIn -> {
                    onSessionEnded()
                    stop(SubmitProblem.SIGN_IN)
                }
                FormAnswer.Failed -> stop(SubmitProblem.FAILED)
            }
        }
    }

    private fun agree() {
        if (step != Step.Confirm) return
        agreed = !agreed
        publish()
    }

    private fun mayHandIn() = agreed || rules?.statement.isNullOrEmpty()

    /** A draft that was wanted is asked about once more, since handing in locks it. One that was not has been confirmed already. */
    private fun finishDraft() {
        if (!stoppedBy(SubmitProblem.DRAFT)) return
        go(Step.Confirm)
        if (!keeping) send(handIn = true)
    }

    private fun send(handIn: Boolean) {
        if (files.isEmpty() && !removing || step != Step.Confirm || handIn && !mayHandIn()) return
        uploaded = 0
        stored = false
        keeping = !handIn
        sentAt = clock.now()
        val ticked = rules?.statement.orEmpty().takeIf { agreed }.orEmpty()
        go(Step.Sending)
        unsure = taskId
        job = scope.launch {
            // An error nobody foresaw may have come after the files did, so it counts as cut off, not as failed.
            val result = asked(SendResult(SendAnswer.CUT_OFF)) {
                if (saved) gate.finish(taskId, ticked) else gate.send(taskId, SendOrder(files, handIn, ticked, listOfNotNull(drop?.name)), ::seen)
            }
            if (result.answer != SendAnswer.CUT_OFF) unsure = null
            when (result.answer) {
                SendAnswer.SUBMITTED -> {
                    sentAt = clock.now()
                    arrived()
                }
                SendAnswer.DRAFT, SendAnswer.DRAFT_ELSEWHERE -> drafted(result)
                else -> {
                    if (result.answer == SendAnswer.SIGN_IN) onSessionEnded()
                    stop(problemOf(result.answer), result.which)
                }
            }
            onAnswered()
        }
    }

    private fun seen(count: Int, inForm: Boolean) {
        uploaded = count
        stored = inForm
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
        // What was a draft before went along with the new ones.
        val sent = files.map { it.asTaskFile() }
        val before = if (saved) emptyList() else task?.draft.orEmpty().map { it.asTaskFile() }.ifEmpty { task?.handedInFiles.orEmpty() }
        val all = before.filter { old -> old.name != drop?.name && sent.none { it.name == old.name } } + sent
        if (removing) {
            tasks.removed(taskId, all, at)
        } else {
            tasks.handedIn(taskId, all, at)
            receipt = task?.let { receiptOf(it, files, at, tasks.others(taskId), zone) }
        }
        step = null
        files = emptyList()
        publish()
    }

    /** SIKOLA keeps them, but they are not handed in: never shown as "Terkumpul". */
    private fun drafted(result: SendResult) {
        val elsewhere = result.answer == SendAnswer.DRAFT_ELSEWHERE
        val all = if (saved) files else tasks.find(taskId)?.draft.orEmpty() + files
        tasks.drafted(taskId, all, elsewhere)
        files = all
        saved = true
        if (result.statement.isNotEmpty() && result.statement != rules?.statement) {
            // Other words than those that were ticked, or the first time SIKOLA shows them.
            rules = (rules ?: FormRules()).copy(drafts = true, statement = result.statement)
            agreed = false
        }
        stop(if (elsewhere) SubmitProblem.DRAFT_ELSEWHERE else SubmitProblem.DRAFT)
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
        if (step is Step.TakingBack) return takeBackSheet(task, step.answer, step.busy, clock.now(), zone)
        val cancel = listOf(SubmitButton(Texts.CANCEL, SubmitAsk.CLOSE, ButtonLook.PLAIN))
        val rules = rules ?: FormRules()
        val confirm = step == Step.Confirm
        val open = confirm && !saved
        val sending = listOfNotNull(
            SubmitButton(if (removing) TakeBackTexts.REMOVE_NOW else SubmitTexts.SEND, SubmitAsk.SEND, ButtonLook.EMBER, enabled = mayHandIn()),
            SubmitButton(SubmitTexts.SAVE_DRAFT, SubmitAsk.SAVE_DRAFT, ButtonLook.SOFT).takeIf { rules.drafts && !saved && drop == null },
        )
        val base = SubmitSheet(
            taskId, SubmitStage.CHECKING, if (removing) "Hapus file ini dari SIKOLA?" else if (drop != null) "Ganti dengan file ini?" else SubmitTexts.confirm(files.size, saved), lines(step),
            canChange = open && files.size == 1, canAdd = open && drop == null && files.size < roomIn(rules), room = SubmitTexts.room(rules, files.size),
            boxed = true, points = emptyList(), hint = "", busy = "", buttons = emptyList(), link = task.link,
        )
        return when (step) {
            Step.Checking -> base.copy(busy = SubmitTexts.CHECKING, buttons = cancel)
            Step.Confirm -> base.copy(stage = SubmitStage.CONFIRM, points = if (removing) removalPoints(task, rules) else pointsOf(task, rules, clock.now(), saved, drop), buttons = sending + cancel, statement = rules.statement, agreed = agreed)
            is Step.Naming -> base.copy(
                stage = SubmitStage.NAMING, title = SubmitTexts.RENAME, files = emptyList(), naming = nameField(files[step.place]),
                buttons = listOf(
                    SubmitButton(SubmitTexts.USE_NAME, SubmitAsk.NAME, ButtonLook.EMBER),
                    SubmitButton(Texts.CANCEL, SubmitAsk.BACK, ButtonLook.PLAIN),
                ),
            )
            Step.Sending -> base.copy(
                stage = SubmitStage.SENDING, title = if (removing) TakeBackTexts.REMOVING else if (keeping) SubmitTexts.KEEPING else SubmitTexts.SENDING, hint = SubmitTexts.STAY,
                busy = if (removing) TakeBackTexts.REMOVING else if (saved) SubmitTexts.SENDING else SubmitTexts.progress(uploaded, files.size, stored, keeping),
            )
            is Step.TakingBack -> base
            is Step.Stopped -> base.copy(
                stage = if (step.problem == SubmitProblem.DRAFT && keeping) SubmitStage.DRAFT else SubmitStage.PROBLEM,
                title = TakeBackTexts.removalTitle(step.problem)?.takeIf { removing } ?: SubmitTexts.title(step.problem, step.which.size, keeping),
                boxed = step.problem in ON_A_CARD || files.size > 1,
                hint = TakeBackTexts.removalHint(step.problem)?.takeIf { removing } ?: SubmitTexts.hint(step.problem, rules, files.size, saved),
                buttons = buttonsOf(step.problem, step.which.size, others = step.which.size < files.size, removing = removing),
            )
        }
    }

    private fun lines(step: Step): List<SheetFile> {
        // As drawn: a closed task has no file to talk about.
        if (step is Step.Stopped && step.problem in NO_FILE) return emptyList()
        if (removing) return listOfNotNull(drop?.let { SheetFile(it, FileMark.NONE, canRemove = false, canRename = false, place = 0) })
        val removable = files.size > 1 && !saved && (step == Step.Confirm || stoppedBy(SubmitProblem.TOO_MANY))
        val renamable = !saved && (step == Step.Confirm || step is Step.Stopped && step.problem in ABOUT_NAMES)
        val shown = (step as? Step.Stopped)?.which ?: files.indices.toSet()
        return files.withIndex().filter { it.index in shown }.map { (i, file) ->
            val mark = when {
                step != Step.Sending || files.size == 1 || saved -> FileMark.NONE
                i < uploaded -> FileMark.SENT
                i == uploaded -> FileMark.SENDING
                else -> FileMark.NONE
            }
            SheetFile(file.asTaskFile(), mark, removable, renamable, i)
        }
    }

    private fun nameField(file: PickedFile) = endingOf(file.name).let { NameField(file.name.dropLast(it.length), it) }

    public companion object {
        private val NO_FILE = setOf(SubmitProblem.CLOSED, SubmitProblem.UNSUPPORTED, SubmitProblem.HANDED_IN, SubmitProblem.GONE)
        private val ON_A_CARD = setOf(SubmitProblem.CUT_OFF, SubmitProblem.DRAFT, SubmitProblem.DRAFT_ELSEWHERE, SubmitProblem.UNCONFIRMED)
        private val ABOUT_NAMES = setOf(SubmitProblem.BAD_NAME, SubmitProblem.EXISTS, SubmitProblem.SAME_NAME)

        /** The trial's store: a made-up form and a made-up answer, no request anywhere. */
        public fun sample(tasks: TaskListStore, clock: SuloClock, play: SampleSend): SubmitStore =
            SubmitStore(
                tasks, SampleGate(play), clock, TimeZone.currentSystemDefault(), MainScope(),
                unsure = SAMPLE_TASK.takeIf { play == SampleSend.KILLED },
                samples = play.files,
            )
    }
}
