package dev.ikrar.sulo.core.write

import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.PickedFile
import dev.ikrar.sulo.core.request.GateOutcome
import dev.ikrar.sulo.core.request.MoodleWriter
import dev.ikrar.sulo.core.request.OutcomeKind
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.tasks.gradedCmIds
import dev.ikrar.sulo.core.time.Clock

public enum class PrepareKind { READY, CLOSED, UNSUPPORTED, FAILED }

/** The assignment's form, read for the confirmation. */
public data class PrepareResult(
    val kind: PrepareKind,
    val form: SubmissionForm? = null,
    /** SIKOLA already graded it: one more file turns its status back to "not graded". */
    val isGraded: Boolean = false,
    /** Past its due time: SIKOLA is likely to mark the file late. */
    val isLate: Boolean = false,
    /** For FAILED, a code and never a word from the page. */
    val why: String? = null,
)

public enum class HandInKind {
    /** Saved, and SIKOLA now counts one more file. */
    SUBMITTED,

    /** A file with this name is already there; nothing was saved. */
    EXISTS,

    /** The assignment does not take this file; [HandInResult.check] says why. */
    REFUSED_FILE,

    /** SIKOLA showed the form again, or does not count the file: the student has to look in SIKOLA. */
    NOT_SAVED,
    CLOSED,
    UNSUPPORTED,
    FAILED,
}

public data class HandInResult(val kind: HandInKind, val check: FileCheck? = null, val why: String? = null)

private fun GateOutcome.why(): String = refusal?.let { "${kind.key}:$it" } ?: kind.key

/**
 * Handing in one file the student picked and confirmed, through SIKOLA's own form. The file is added beside what is
 * there. It never removes a file, never submits for grading, and never sends anything twice.
 */
internal class HandIn(private val writer: MoodleWriter, private val store: KeyValueStore, private val clock: Clock) {
    suspend fun prepare(cmId: Long): PrepareResult {
        val user = ownerOf(cmId) ?: return PrepareResult(PrepareKind.FAILED, why = NOT_A_TASK)
        val read = readForm(user, cmId)
        if (read.kind != PrepareKind.READY) return read
        val due = readUser(store, user, UserKeys.tasks).firstOrNull { it.cmId == cmId }?.dueAt
        val graded = gradedCmIds(readUser(store, user, UserKeys.changes), readUser(store, user, UserKeys.taskGrades))
        return read.copy(isGraded = cmId in graded, isLate = due != null && due < clock.nowSeconds())
    }

    suspend fun submit(cmId: Long, file: PickedFile): HandInResult {
        val user = ownerOf(cmId) ?: return HandInResult(HandInKind.FAILED, why = NOT_A_TASK)
        updateWrites(store, user) { it.copy(submitting = Submitting(cmId, clock.nowSeconds())) }
        try {
            return send(user, cmId, file)
        } finally {
            updateWrites(store, user) { it.copy(submitting = null) }
        }
    }

    suspend fun wasInterrupted(cmId: Long): Boolean {
        val user = currentUser(store) ?: return false
        return readUser(store, user, UserKeys.sikolaWrites).submitting?.cmid == cmId
    }

    suspend fun forgetInterrupted(cmId: Long) {
        val user = currentUser(store) ?: return
        updateWrites(store, user) { if (it.submitting?.cmid == cmId) it.copy(submitting = null) else it }
    }

    /** The active account, when this is one of its own assignments. Any other activity is never opened. */
    private suspend fun ownerOf(cmId: Long): Long? {
        val user = currentUser(store) ?: return null
        return user.takeIf { readUser(store, user, UserKeys.tasks).any { it.cmId == cmId && cmId > 0 && it.module == "assign" } }
    }

    private suspend fun readForm(user: Long, cmId: Long): PrepareResult {
        val page = writer.readSubmissionForm(cmId, user)
        val html = page.html
        if (page.kind != OutcomeKind.PAGE || html == null) return PrepareResult(PrepareKind.FAILED, why = page.why())
        val read = parseSubmissionForm(html, cmId)
        return when (read.kind) {
            FormReadKind.FORM -> PrepareResult(PrepareKind.READY, read.form)
            FormReadKind.CLOSED -> PrepareResult(PrepareKind.CLOSED)
            FormReadKind.UNSUPPORTED -> PrepareResult(PrepareKind.UNSUPPORTED)
        }
    }

    private suspend fun send(user: Long, cmId: Long, file: PickedFile): HandInResult {
        // Read again, so nothing older than this moment is saved.
        val fresh = readForm(user, cmId)
        val form = fresh.form ?: return notReady(fresh)
        val check = checkFile(form, file.name, file.size)
        if (check != FileCheck.OK) return HandInResult(HandInKind.REFUSED_FILE, check)

        val uploaded = writer.uploadSubmission(uploadFields(form, file.name), file, user)
        if (uploaded.kind != OutcomeKind.JSON) return failed(uploaded)
        val answer = readUploadAnswer(uploaded.data)
        if (answer.kind == UploadAnswerKind.EXISTS) return HandInResult(HandInKind.EXISTS)
        if (answer.kind == UploadAnswerKind.ERROR) return HandInResult(HandInKind.FAILED, why = "upload:${answer.detail}")

        val saved = writer.saveSubmission(cmId, saveBody(form), user)
        if (saved.kind == OutcomeKind.FORM_AGAIN) return HandInResult(HandInKind.NOT_SAVED)
        if (saved.kind != OutcomeKind.REDIRECTED) return failed(saved)

        val after = readForm(user, cmId)
        val isThere = after.form?.fileCount == form.fileCount + 1
        return HandInResult(if (isThere) HandInKind.SUBMITTED else HandInKind.NOT_SAVED)
    }

    private fun failed(outcome: GateOutcome) = HandInResult(HandInKind.FAILED, why = outcome.why())

    private fun notReady(read: PrepareResult): HandInResult = when (read.kind) {
        PrepareKind.CLOSED -> HandInResult(HandInKind.CLOSED)
        PrepareKind.UNSUPPORTED -> HandInResult(HandInKind.UNSUPPORTED)
        else -> HandInResult(HandInKind.FAILED, why = read.why)
    }

    private companion object {
        const val NOT_A_TASK = "not_a_task"
    }
}
