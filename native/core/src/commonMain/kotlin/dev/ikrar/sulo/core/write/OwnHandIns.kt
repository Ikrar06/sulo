package dev.ikrar.sulo.core.write

import dev.ikrar.sulo.core.model.KeptFile
import dev.ikrar.sulo.core.model.SessionState
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.remote.readRemoteConfig
import dev.ikrar.sulo.core.request.MoodleWriter
import dev.ikrar.sulo.core.request.quietly
import dev.ikrar.sulo.core.request.readSession
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.tasks.gradedCmIds
import dev.ikrar.sulo.core.time.Clock
import dev.ikrar.sulo.core.token.WebSession
import dev.ikrar.sulo.core.token.WebSessionKind
import dev.ikrar.sulo.core.token.WebSessionNeed
import dev.ikrar.sulo.core.write.HandInAnswer.CutOff
import dev.ikrar.sulo.core.write.HandInAnswer.Problem

/** Long enough for the next check to see it. */
private const val KEPT_SEC = 30 * 86_400L

/**
 * Handing in for whoever is signed in now, and only to their own assignments. Leaves a mark (ids only) while the end
 * of a send is unknown, and makes a web session from the token when the old one is over.
 */
internal class OwnHandIns(
    private val writer: MoodleWriter,
    private val store: KeyValueStore,
    private val clock: Clock,
    private val webSession: WebSession?,
    private val records: HandInRecords,
) {
    suspend fun prepare(cmId: Long): Preparation {
        val user = ownerOf(cmId) ?: return Preparation(problem = HandInProblem.FAILED)
        val read = looking({ Preparation(problem = it) }, { it.problem == HandInProblem.FAILED }) { HandIn(writer, user, cmId).prepare() }
        val (isGraded, isLate) = factsOf(user, cmId)
        return read.copy(isGraded = isGraded, isLate = isLate)
    }

    suspend fun send(cmId: Long, order: HandInOrder, prepared: PreparedForm?, onStep: (HandInStep) -> Unit): HandInAnswer {
        val user = ownerOf(cmId) ?: return Problem(HandInProblem.FAILED)
        if (order.drop.isNotEmpty() && !mayChange(user, cmId)) return Problem(HandInProblem.CLOSED)
        shut()?.let { return Problem(it) }
        return marked(user, cmId, { it is CutOff }) { mark ->
            // The form's own list is newer than what Sulo remembers.
            val before = prepared?.files?.kept() ?: records.filesOf(user, cmId)
            val there = filesTogether(before.filter { it.name !in order.drop }, order.files.map { KeptFile(it.name, it.size) })
            noted(user, cmId, HandIn(writer, user, cmId).send(order, prepared, onStep, mark), there)
        }
    }

    suspend fun finishDraft(cmId: Long, agreed: String): HandInAnswer {
        val user = ownerOf(cmId) ?: return Problem(HandInProblem.FAILED)
        shut()?.let { return Problem(it) }
        return marked(user, cmId, { it is CutOff }) { mark ->
            mark()
            noted(user, cmId, unlessBroken(CutOff()) { HandIn(writer, user, cmId).finishDraft(agreed) }, records.filesOf(user, cmId))
        }
    }

    /** Only reads. Once SIKOLA has answered, the mark of the earlier send goes. */
    suspend fun check(cmId: Long, sent: List<StoredFile>, gone: List<String>): HandInAnswer {
        val user = ownerOf(cmId) ?: return CutOff(sent, gone)
        val answer = looking({ if (it == HandInProblem.SIGN_IN) Problem(it) else CutOff(sent, gone) }, { it is CutOff }) {
            val there = filesTogether(records.filesOf(user, cmId).filter { it.name !in gone }, sent.kept().orEmpty())
            noted(user, cmId, HandIn(writer, user, cmId).verdict(sent, gone), there)
        }
        if (answer !is CutOff && answer != Problem(HandInProblem.SIGN_IN)) forgetInterrupted(cmId)
        return answer
    }

    suspend fun withdraw(cmId: Long): WithdrawAnswer {
        val user = ownerOf(cmId) ?: return WithdrawAnswer.FAILED
        if (!mayChange(user, cmId)) return WithdrawAnswer.CLOSED
        shut()?.let { return withdrawAnswer(it, WithdrawAnswer.FAILED) }
        return marked(user, cmId, { it == WithdrawAnswer.CUT_OFF }, isBack = true) { mark -> noted(user, cmId, Withdraw(writer, user, cmId).run(mark)) }
    }

    /** Only asks whether an earlier try took it back. */
    suspend fun checkWithdrawn(cmId: Long): WithdrawAnswer {
        val user = ownerOf(cmId) ?: return WithdrawAnswer.CUT_OFF
        val answer = looking({ withdrawAnswer(it, WithdrawAnswer.CUT_OFF) }, { it == WithdrawAnswer.CUT_OFF }) { noted(user, cmId, Withdraw(writer, user, cmId).check()) }
        if (answer != WithdrawAnswer.CUT_OFF && answer != WithdrawAnswer.SIGN_IN) forgetInterrupted(cmId)
        return answer
    }

    /** So a check does not say that the lecturer gave it back. */
    private suspend fun noted(user: Long, cmId: Long, answer: WithdrawAnswer): WithdrawAnswer = answer.also {
        if (answer == WithdrawAnswer.WITHDRAWN) {
            quietly { updateWrites(store, user) { it.copy(takenBack = it.takenBack.withNow(cmId)) } }
            quietly { records.takenBack(user, cmId) }
        }
    }

    /** So a check does not say that the group handed it in, and the screens still know [files] later. */
    private suspend fun noted(user: Long, cmId: Long, answer: HandInAnswer, files: List<KeptFile>): HandInAnswer = answer.also {
        when (answer) {
            HandInAnswer.HandedIn -> {
                quietly { updateWrites(store, user) { it.copy(handedIn = it.handedIn.withNow(cmId)) } }
                quietly { records.handedIn(user, cmId, files, clock.nowSeconds()) }
            }
            is HandInAnswer.Draft -> quietly { records.drafted(user, cmId, files, answer.elsewhere, clock.nowSeconds()) }
            else -> Unit
        }
    }

    /** Only a list that can be shown whole. */
    private fun List<StoredFile>.kept(): List<KeptFile>? = mapNotNull { file -> file.size?.let { KeptFile(file.name, it) } }.takeIf { it.size == size }

    private fun Map<String, Long>.withNow(cmId: Long): Map<String, Long> {
        val now = clock.nowSeconds()
        return filterValues { now - it < KEPT_SEC } + ("$cmId" to now)
    }

    suspend fun wasInterrupted(cmId: Long): Boolean {
        val user = currentUser(store) ?: return false
        return readUser(store, user, UserKeys.sikolaWrites).submitting?.cmid == cmId
    }

    suspend fun wasTakingBack(cmId: Long): Boolean {
        val user = currentUser(store) ?: return false
        return readUser(store, user, UserKeys.sikolaWrites).submitting?.let { it.cmid == cmId && it.back == true } == true
    }

    suspend fun forgetInterrupted(cmId: Long) {
        val user = currentUser(store) ?: return
        if (wasInterrupted(cmId)) updateWrites(store, user) { it.copy(submitting = null) }
    }

    /** The active account, when this is one of its own assignments. Any other activity is never opened. */
    private suspend fun ownerOf(cmId: Long): Long? {
        val user = currentUser(store) ?: return null
        return user.takeIf { readUser(store, user, UserKeys.tasks).any { it.cmId == cmId && cmId > 0 && it.module == "assign" } }
    }

    /** Graded, and past its due time, from what Sulo keeps. */
    private suspend fun factsOf(user: Long, cmId: Long): Pair<Boolean, Boolean> {
        val due = readUser(store, user, UserKeys.tasks).firstOrNull { it.cmId == cmId }?.dueAt
        val graded = gradedCmIds(readUser(store, user, UserKeys.changes), readUser(store, user, UserKeys.taskGrades))
        return (cmId in graded) to (due != null && due < clock.nowSeconds())
    }

    private suspend fun mayChange(user: Long, cmId: Long): Boolean = factsOf(user, cmId).let { (isGraded, isLate) -> !isGraded && !isLate }

    private fun withdrawAnswer(problem: HandInProblem, otherwise: WithdrawAnswer) =
        if (problem == HandInProblem.SIGN_IN) WithdrawAnswer.SIGN_IN else otherwise

    /** Null when there is a web session to go on with, made from the token if need be. */
    private suspend fun shut(): HandInProblem? {
        // With the switch off nothing goes to SIKOLA, a sign-in key least of all; the gate says so itself.
        if (webSession == null || !writeAllowed(readRemoteConfig(store), WriteFeature.SUBMIT)) return null
        return when (webSession.open(WebSessionNeed.HAND_IN).kind) {
            WebSessionKind.ALIVE, WebSessionKind.OPENED -> null
            WebSessionKind.SIGN_IN -> HandInProblem.SIGN_IN
            WebSessionKind.LATER -> HandInProblem.FAILED
        }
    }

    /** For what only reads: when SIKOLA turns out to have ended the session, it is done once more with a new one. */
    private suspend fun <T> looking(ifShut: (HandInProblem) -> T, hasFailed: (T) -> Boolean, read: suspend () -> T): T {
        shut()?.let { return ifShut(it) }
        val first = read()
        if (webSession == null || !hasFailed(first) || readSession(store).state != SessionState.EXPIRED) return first
        return shut()?.let(ifShut) ?: read()
    }

    /** The mark is left from the first change on, and stays while nobody knows how it ended. */
    private suspend fun <T> marked(user: Long, cmId: Long, isUnknown: (T) -> Boolean, isBack: Boolean = false, run: suspend (mark: suspend () -> Unit) -> T): T {
        var isLeft = false
        val answer = run {
            isLeft = true
            updateWrites(store, user) { it.copy(submitting = Submitting(cmId, clock.nowSeconds(), true.takeIf { isBack })) }
        }
        if (isLeft && !isUnknown(answer)) quietly { updateWrites(store, user) { it.copy(submitting = null) } }
        return answer
    }
}
