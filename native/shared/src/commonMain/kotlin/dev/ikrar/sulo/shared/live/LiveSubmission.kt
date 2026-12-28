package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.write.HandInAnswer
import dev.ikrar.sulo.core.write.HandInOrder
import dev.ikrar.sulo.core.write.HandInProblem
import dev.ikrar.sulo.core.write.HandInStep
import dev.ikrar.sulo.core.write.Preparation
import dev.ikrar.sulo.core.write.PreparedForm
import dev.ikrar.sulo.core.write.StoredFile
import dev.ikrar.sulo.core.write.WithdrawAnswer
import dev.ikrar.sulo.shared.FormAnswer
import dev.ikrar.sulo.shared.FormRules
import dev.ikrar.sulo.shared.PickedFile
import dev.ikrar.sulo.shared.SendAnswer
import dev.ikrar.sulo.shared.SendOrder
import dev.ikrar.sulo.shared.SendResult
import dev.ikrar.sulo.shared.SubmissionGate
import dev.ikrar.sulo.shared.TakeBackAnswer
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import dev.ikrar.sulo.core.platform.PickedFile as CoreFile

/** SIKOLA's own form. [makeRoom]: a material on its way would keep the student waiting. [isOpen]: no account is being deleted. */
internal class LiveSubmission(private val core: LiveCore, private val makeRoom: () -> Unit, private val isOpen: () -> Boolean) : SubmissionGate {
    /** The form the confirmation was made from. Used once: its draft area on SIKOLA may hold files after that. */
    private var prepared: Pair<Long, PreparedForm>? = null

    /** What to look for after a send whose end nobody saw. */
    private var cutOff: Pair<Long, HandInAnswer.CutOff>? = null

    override suspend fun prepare(taskId: String): FormAnswer {
        val cmId = cmIdOf(taskId) ?: return FormAnswer.Failed
        makeRoom()
        val read = core.writes.prepareHandIn(cmId)
        prepared = read.prepared?.let { cmId to it }
        return formAnswerOf(read)
    }

    override suspend fun send(taskId: String, order: SendOrder, onStep: (uploaded: Int, saved: Boolean) -> Unit): SendResult {
        val cmId = cmIdOf(taskId) ?: return SendResult(SendAnswer.FAILED)
        makeRoom()
        val form = prepared?.takeIf { it.first == cmId }?.second
        prepared = null
        val files = order.files.map { CoreFile(it.name, it.type, it.bytes ?: 0, it.source) }
        val answer = coroutineScope {
            // The core tells its steps from its own thread; the screen hears of them on this one.
            val steps = Channel<HandInStep>(Channel.UNLIMITED)
            val telling = launch { for (step in steps) tell(step, files.size, onStep) }
            try {
                core.writes.handIn(cmId, HandInOrder(files, keepsDraft = !order.handIn, agreed = order.agreed, drop = order.drop), form) { steps.trySend(it) }
            } finally {
                steps.close()
                telling.join()
            }
        }
        return kept(cmId, answer)
    }

    private fun tell(step: HandInStep, count: Int, onStep: (uploaded: Int, saved: Boolean) -> Unit): Unit = when (step) {
        is HandInStep.File -> onStep(step.at - 1, false)
        HandInStep.Saving -> onStep(count, false)
        HandInStep.MakingSure -> onStep(count, true)
    }

    override suspend fun finish(taskId: String, agreed: String): SendResult {
        val cmId = cmIdOf(taskId) ?: return SendResult(SendAnswer.FAILED)
        makeRoom()
        return kept(cmId, core.writes.finishDraft(cmId, agreed))
    }

    override suspend fun check(taskId: String, files: List<PickedFile>): SendResult {
        val cmId = cmIdOf(taskId) ?: return SendResult(SendAnswer.CUT_OFF)
        // The names SIKOLA gave them; without those, the ones they were sent under.
        val left = cutOff?.takeIf { it.first == cmId }?.second ?: HandInAnswer.CutOff(files.map { StoredFile(it.name, it.bytes) })
        return kept(cmId, core.writes.checkHandIn(cmId, left.sent, left.gone))
    }

    override suspend fun takeBack(taskId: String): TakeBackAnswer {
        val cmId = cmIdOf(taskId) ?: return TakeBackAnswer.FAILED
        makeRoom()
        return takeBackAnswerOf(core.writes.withdraw(cmId))
    }

    override suspend fun checkTakenBack(taskId: String): TakeBackAnswer =
        cmIdOf(taskId)?.let { takeBackAnswerOf(core.writes.checkWithdrawn(it)) } ?: TakeBackAnswer.CUT_OFF

    override suspend fun wasInterrupted(taskId: String): Boolean = cmIdOf(taskId)?.let { core.writes.wasInterrupted(it) } == true

    override suspend fun wasTakingBack(taskId: String): Boolean = cmIdOf(taskId)?.let { core.writes.wasTakingBack(it) } == true

    override suspend fun forgetInterrupted(taskId: String) {
        cmIdOf(taskId)?.let { core.writes.forgetInterrupted(it) }
    }

    private fun kept(cmId: Long, answer: HandInAnswer): SendResult {
        if (answer is HandInAnswer.CutOff) cutOff = cmId to answer else if (answer != HandInAnswer.Problem(HandInProblem.SIGN_IN)) cutOff = null
        return sendResultOf(answer)
    }

    /** Only an assignment of whoever is signed in now. */
    private suspend fun cmIdOf(taskId: String): Long? {
        val event = taskId.toLongOrNull()?.takeIf { isOpen() } ?: return null
        val user = currentUser(core.store) ?: return null
        return readUser(core.store, user, UserKeys.tasks).firstOrNull { it.eventId == event }?.cmId
    }
}

internal fun takeBackAnswerOf(answer: WithdrawAnswer): TakeBackAnswer = when (answer) {
    WithdrawAnswer.WITHDRAWN -> TakeBackAnswer.DONE
    WithdrawAnswer.GROUP -> TakeBackAnswer.GROUP
    WithdrawAnswer.GRADED -> TakeBackAnswer.GRADED
    WithdrawAnswer.CLOSED -> TakeBackAnswer.CLOSED
    WithdrawAnswer.SIGN_IN -> TakeBackAnswer.SIGN_IN
    WithdrawAnswer.FAILED -> TakeBackAnswer.FAILED
    WithdrawAnswer.CUT_OFF -> TakeBackAnswer.CUT_OFF
}

internal fun formAnswerOf(read: Preparation): FormAnswer {
    val form = read.prepared?.form ?: return when (read.problem) {
        HandInProblem.HANDED_IN -> FormAnswer.HandedIn
        HandInProblem.CLOSED -> FormAnswer.Closed
        HandInProblem.UNSUPPORTED -> FormAnswer.Unsupported
        HandInProblem.SIGN_IN -> FormAnswer.SignIn
        else -> FormAnswer.Failed
    }
    return FormAnswer.Ready(
        FormRules(
            fileCount = form.fileCount.asCount(), maxFiles = form.maxFiles.asCount(), maxBytes = form.maxBytes, accepted = form.accepted,
            drafts = read.usesDrafts == true, statement = read.statement, mayLock = read.usesDrafts == null,
        ),
    )
}

private fun Long.asCount(): Int = coerceIn(0, Int.MAX_VALUE.toLong()).toInt()

internal fun sendResultOf(answer: HandInAnswer): SendResult = when (answer) {
    HandInAnswer.HandedIn -> SendResult(SendAnswer.SUBMITTED)
    is HandInAnswer.Draft -> SendResult(if (answer.elsewhere) SendAnswer.DRAFT_ELSEWHERE else SendAnswer.DRAFT, statement = answer.statement)
    is HandInAnswer.CutOff -> SendResult(SendAnswer.CUT_OFF)
    is HandInAnswer.Problem -> SendResult(sendAnswerOf(answer.problem), answer.which.toSet())
}

private fun sendAnswerOf(problem: HandInProblem): SendAnswer = when (problem) {
    HandInProblem.UNREADABLE -> SendAnswer.UNREADABLE
    HandInProblem.EMPTY -> SendAnswer.EMPTY
    HandInProblem.BAD_NAME -> SendAnswer.BAD_NAME
    HandInProblem.OVER_SULO -> SendAnswer.OVER_SULO
    HandInProblem.TOO_BIG -> SendAnswer.TOO_BIG
    HandInProblem.WRONG_TYPE -> SendAnswer.WRONG_TYPE
    HandInProblem.FULL -> SendAnswer.FULL
    HandInProblem.TOO_MANY -> SendAnswer.TOO_MANY
    HandInProblem.EXISTS -> SendAnswer.EXISTS
    HandInProblem.CLOSED -> SendAnswer.CLOSED
    HandInProblem.UNSUPPORTED -> SendAnswer.UNSUPPORTED
    HandInProblem.HANDED_IN -> SendAnswer.HANDED_IN
    HandInProblem.SIGN_IN -> SendAnswer.SIGN_IN
    HandInProblem.NOT_SAVED -> SendAnswer.NOT_SAVED
    HandInProblem.UNCONFIRMED -> SendAnswer.UNCONFIRMED
    HandInProblem.GONE -> SendAnswer.GONE
    HandInProblem.FAILED -> SendAnswer.FAILED
}
