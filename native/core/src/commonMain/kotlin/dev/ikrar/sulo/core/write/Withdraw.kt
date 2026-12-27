package dev.ikrar.sulo.core.write

import dev.ikrar.sulo.core.request.MoodleWriter
import dev.ikrar.sulo.core.request.OutcomeKind

/**
 * Taking back everything [user] handed in to one assignment: SIKOLA's own "Remove submission". SIKOLA looks neither
 * at a grade nor at a group, and for a group it takes away everyone's, so Sulo looks at both first and leaves those
 * to SIKOLA. "Withdrawn" is only said once SIKOLA's status says that there is no submission.
 */
internal class Withdraw(private val writer: MoodleWriter, private val user: Long, private val cmId: Long) {
    private suspend fun status(): StatusRead? =
        writer.submitStep(SubmitStep.Read(SubmissionPage.STATUS, cmId), user).pageOrNull()?.let(::readStatusPage)

    /** [beforeWrite] runs right before the one request that changes anything. */
    suspend fun run(beforeWrite: suspend () -> Unit): WithdrawAnswer {
        val before = status() ?: return WithdrawAnswer.FAILED
        when {
            before.isGone -> return WithdrawAnswer.WITHDRAWN
            before.isGraded -> return WithdrawAnswer.GRADED
            !before.isAlone -> return WithdrawAnswer.GROUP
            before.code != SubmissionCode.SUBMITTED || !before.canWithdraw -> return WithdrawAnswer.CLOSED
        }
        beforeWrite()
        return unlessBroken(WithdrawAnswer.CUT_OFF) { ask() }
    }

    private suspend fun ask(): WithdrawAnswer {
        val done = writer.submitStep(SubmitStep.Withdraw(cmId, withdrawBody(cmId, user)), user)
        if (done.wasNeverSent) return WithdrawAnswer.FAILED
        val after = status() ?: return WithdrawAnswer.CUT_OFF
        return when {
            after.isGone -> WithdrawAnswer.WITHDRAWN
            // The look came at once: SIKOLA may still be busy with it.
            done.kind == OutcomeKind.NETWORK_ERROR || done.kind == OutcomeKind.TIMEOUT -> WithdrawAnswer.CUT_OFF
            else -> WithdrawAnswer.FAILED
        }
    }

    /** After one whose end nobody saw: only looks. */
    suspend fun check(): WithdrawAnswer {
        val now = status() ?: return WithdrawAnswer.CUT_OFF
        return if (now.isGone) WithdrawAnswer.WITHDRAWN else WithdrawAnswer.FAILED
    }
}
