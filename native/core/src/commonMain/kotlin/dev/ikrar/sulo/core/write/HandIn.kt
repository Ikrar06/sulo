package dev.ikrar.sulo.core.write

import dev.ikrar.sulo.core.platform.PickedFile
import dev.ikrar.sulo.core.request.GateOutcome
import dev.ikrar.sulo.core.request.MoodleWriter
import dev.ikrar.sulo.core.request.OutcomeKind
import dev.ikrar.sulo.core.write.HandInAnswer.CutOff
import dev.ikrar.sulo.core.write.HandInAnswer.Draft
import dev.ikrar.sulo.core.write.HandInAnswer.HandedIn
import dev.ikrar.sulo.core.write.HandInAnswer.Problem

/**
 * Handing in one assignment of [user]: the files one after another, the form saved once, a draft handed in where the
 * lecturer uses drafts, and then SIKOLA is asked how it stands. "Handed in" is only ever said when SIKOLA's own
 * status is "submitted" and every file sent is in its list. A file leaves the submission only when the user chose to
 * replace or remove that very one, and at least one file always stays. No write is ever tried again by itself.
 * The same order and rules as packages/core/src/write/hand-in.ts, held to it by native/core/vektor/hand-in.json.
 */
internal class HandIn(private val writer: MoodleWriter, private val user: Long, private val cmId: Long) {
    /** GONE: SIKOLA answered with an error page, as it does once the form is not open to the student any more. */
    private enum class Missing { GONE, UNREACHED }

    private class Edit(val read: EditRead?, val missing: Missing? = null)

    private suspend fun look(page: SubmissionPage): GateOutcome = writer.submitStep(SubmitStep.Read(page, cmId), user)

    private suspend fun readEdit(): Edit {
        val page = look(SubmissionPage.FORM)
        val html = page.html
        if (page.kind == OutcomeKind.PAGE && html != null) return Edit(readEditPage(html, cmId, user))
        val status = page.status ?: 0
        val isGone = page.kind == OutcomeKind.HTTP_ERROR && status in 400..499 && status != 429
        return Edit(null, if (isGone) Missing.GONE else Missing.UNREACHED)
    }

    private suspend fun readStatus(): StatusRead? = look(SubmissionPage.STATUS).pageOrNull()?.let(::readStatusPage)

    /** Reads how it stands and the form, for the confirmation. Writes nothing. */
    suspend fun prepare(): Preparation {
        val status = readStatus()
        val edit = readEdit()
        if (edit.read?.kind == FormReadKind.UNSUPPORTED) return Preparation(problem = HandInProblem.UNSUPPORTED)
        val prepared = edit.read?.prepared
        if (prepared == null) {
            val isSure = edit.missing == null || edit.missing == Missing.GONE && status != null
            val problem = when {
                !isSure -> HandInProblem.FAILED
                status?.code == SubmissionCode.SUBMITTED -> HandInProblem.HANDED_IN
                else -> HandInProblem.CLOSED
            }
            return Preparation(problem = problem)
        }
        val usesDrafts = when {
            status?.code == SubmissionCode.DRAFT && status.canHandIn -> true
            status?.code == SubmissionCode.SUBMITTED || prepared.statement.isNotEmpty() -> false
            else -> null
        }
        val statement = if (usesDrafts != true) prepared.statement else look(SubmissionPage.CONFIRM).pageOrNull()?.let { readConfirmPage(it, cmId) }.orEmpty()
        return Preparation(prepared, usesDrafts = usesDrafts, statement = statement)
    }

    /**
     * Sends what was confirmed. Everything up to the save leaves the submission as it was, so a send that breaks off
     * among the uploads has handed in nothing at all, never half of it. SIKOLA itself refuses the save when the
     * submission changed since [prepared] was read (the form's lastmodified). [beforeSave] runs right before the
     * first thing that changes the submission.
     */
    suspend fun send(order: HandInOrder, prepared: PreparedForm?, onStep: (HandInStep) -> Unit, beforeSave: suspend () -> Unit): HandInAnswer {
        beyondSulo(order.files)?.let { return it }
        onStep(HandInStep.File(1))
        val from = prepared ?: readEdit().let { edit ->
            edit.read?.prepared ?: return Problem(
                when (edit.read?.kind) {
                    FormReadKind.CLOSED -> HandInProblem.CLOSED
                    FormReadKind.UNSUPPORTED -> HandInProblem.UNSUPPORTED
                    else -> HandInProblem.FAILED
                },
            )
        }
        obstacle(order, from)?.let { return it }

        // Only the form's draft so far. SIKOLA has to say that the old file is out, because it leaves out what is
        // beyond its number without a word, the new file included.
        for (name in order.drop) {
            val out = writer.submitStep(SubmitStep.Drop(cmId, dropBody(from.form, name)), user)
            if (out.kind != OutcomeKind.JSON || !wasDropped(out.data)) return Problem(HandInProblem.FAILED)
        }
        val sent = order.files.mapIndexed { i, file ->
            onStep(HandInStep.File(i + 1))
            upload(from.form, file, i) ?: return uploadProblem
        }

        onStep(HandInStep.Saving)
        beforeSave()
        val cutOff = CutOff(sent, order.drop)
        return unlessBroken(cutOff) { save(order, from, sent, cutOff, onStep) }
    }

    /** What Sulo itself does not carry, known before SIKOLA is asked anything. */
    private fun beyondSulo(files: List<PickedFile>): Problem? = when {
        files.size > HAND_IN_MAX_FILES -> Problem(HandInProblem.TOO_MANY)
        files.any { !isFileName(it.name) } -> Problem(HandInProblem.BAD_NAME, files.placesOf { !isFileName(it.name) })
        files.any { it.size > SUBMIT_MAX_BYTES } -> Problem(HandInProblem.OVER_SULO, files.placesOf { it.size > SUBMIT_MAX_BYTES })
        else -> null
    }

    /** SIKOLA leaves out files beyond its number without a word, so what does not fit never goes. */
    private fun obstacle(order: HandInOrder, from: PreparedForm): Problem? {
        val (files, drop) = order
        val there = from.files.orEmpty().map { it.name }
        // Each of them once, by the name SIKOLA lists; and never the last file with nothing in its place.
        if (drop.distinct().size != drop.size || !there.containsAll(drop)) return Problem(HandInProblem.GONE)
        val form = from.form.copy(fileCount = from.form.fileCount - drop.size)
        val isNothing = files.isEmpty() && drop.isEmpty() || form.fileCount + files.size < 1
        if (isNothing || from.statement.isNotEmpty() && from.statement != order.agreed) return Problem(HandInProblem.FAILED)
        if (files.isNotEmpty() && form.fileCount >= form.maxFiles) return Problem(HandInProblem.FULL)
        if (files.size > form.maxFiles - form.fileCount) return Problem(HandInProblem.TOO_MANY)
        val checks = files.map { checkFile(form, it.name, it.size) }
        checks.firstOrNull { it != FileCheck.OK }?.let { bad -> return Problem(bad.problem, checks.placesOf { it == bad }) }
        val taken = files.placesOf { it.name in there && it.name !in drop }
        return if (taken.isEmpty()) null else Problem(HandInProblem.EXISTS, taken)
    }

    private var uploadProblem = Problem(HandInProblem.FAILED)

    /** The file as SIKOLA has it now, or null with [uploadProblem] set. */
    private suspend fun upload(form: SubmissionForm, file: PickedFile, place: Int): StoredFile? {
        val up = writer.submitStep(SubmitStep.Upload(uploadFields(form, file.name), file), user)
        val answer = if (up.kind == OutcomeKind.JSON) readUploadAnswer(up.data) else null
        // SIKOLA drops some signs from a name, so what it calls the file is what to look for afterwards.
        if (answer?.kind == UploadAnswerKind.OK) return StoredFile(answer.detail.orEmpty(), file.size)
        uploadProblem = when {
            up.kind == OutcomeKind.FILE_UNREADABLE -> Problem(HandInProblem.UNREADABLE, listOf(place))
            answer?.kind == UploadAnswerKind.EXISTS -> Problem(HandInProblem.EXISTS, listOf(place))
            else -> Problem(HandInProblem.FAILED)
        }
        return null
    }

    private suspend fun save(order: HandInOrder, from: PreparedForm, sent: List<StoredFile>, cutOff: CutOff, onStep: (HandInStep) -> Unit): HandInAnswer {
        val isAgreed = from.statement.isNotEmpty()
        val saved = writer.submitStep(SubmitStep.Save(cmId, saveBody(from.form, isAgreed = isAgreed), isAgreed), user)
        if (saved.wasNeverSent) return Problem(HandInProblem.FAILED)
        onStep(HandInStep.MakingSure)
        // Whatever came back is not believed. A redirect does not say where it went, an answer that got lost may have
        // been a save, and even the form shown again may be: the network can repeat a POST whose connection broke,
        // and SIKOLA refuses the second one.
        val after = verdict(sent, order.drop)
        // Same name and same size as the file it replaces: the list cannot tell them apart, so only SIKOLA's yes to the save does.
        val looksTheSame = sent.any { it.name in order.drop && from.files.orEmpty().contains(it) }
        val wasLost = saved.kind == OutcomeKind.NETWORK_ERROR || saved.kind == OutcomeKind.TIMEOUT
        return when {
            after == HandedIn && saved.kind != OutcomeKind.REDIRECTED && looksTheSame -> Problem(HandInProblem.UNCONFIRMED)
            // The look came at once: SIKOLA may still be busy saving, so "not there" is not final yet.
            wasLost && after == Problem(HandInProblem.NOT_SAVED) -> cutOff
            after is Draft && !after.elsewhere && !order.keepsDraft -> finishDraft(order.agreed)
            else -> after
        }
    }

    /**
     * How it stands now, held to the same two conditions however the send ended. [sent] is empty where the files are
     * known to be there. Only reads.
     */
    suspend fun verdict(sent: List<StoredFile>, gone: List<String>): HandInAnswer {
        val cutOff = CutOff(sent, gone)
        var wasSeen = true
        if (sent.isNotEmpty() || gone.isNotEmpty()) {
            val edit = readEdit()
            val there = edit.read?.prepared?.files
            when {
                there != null -> {
                    // A new file may have the name of the one it took the place of.
                    val isStillThere = there.any { file -> file.name in gone && sent.none { it.name == file.name } }
                    if (isStillThere || !there.containsAll(sent)) return Problem(HandInProblem.NOT_SAVED)
                }
                edit.missing == Missing.UNREACHED -> return cutOff
                else -> wasSeen = false
            }
        }
        val status = readStatus() ?: return cutOff
        return when {
            // The form went away in the meantime, so the files in it cannot be counted.
            !wasSeen -> Problem(HandInProblem.UNCONFIRMED)
            status.code == SubmissionCode.SUBMITTED -> HandedIn
            status.code == SubmissionCode.DRAFT -> Draft(elsewhere = !status.canHandIn)
            else -> Problem(HandInProblem.NOT_SAVED)
        }
    }

    /** "Submit assignment" for the draft that is there. Its answer is not believed; the status read after it is. */
    suspend fun finishDraft(agreed: String): HandInAnswer {
        val asked = look(SubmissionPage.CONFIRM).pageOrNull() ?: return Draft()
        val statement = readConfirmPage(asked, cmId) ?: return Draft(elsewhere = true)
        // Never ticked for the student: not without them, and not for other words than those they saw.
        if (statement.isNotEmpty() && statement != agreed) return Draft(statement)
        val isAgreed = statement.isNotEmpty()
        val done = writer.submitStep(SubmitStep.HandIn(cmId, handInBody(cmId, isAgreed), isAgreed), user)
        if (done.wasNeverSent) return Draft(statement)
        val after = verdict(emptyList(), emptyList())
        // SIKOLA took it and still calls it a draft (a group that has to hand in together): pressing again changes nothing.
        return if (after is Draft) Draft(statement, elsewhere = done.kind == OutcomeKind.REDIRECTED) else after
    }
}

private val FileCheck.problem: HandInProblem
    get() = when (this) {
        FileCheck.TOO_BIG -> HandInProblem.TOO_BIG
        FileCheck.WRONG_TYPE -> HandInProblem.WRONG_TYPE
        FileCheck.TOO_MANY -> HandInProblem.FULL
        FileCheck.EMPTY -> HandInProblem.EMPTY
        FileCheck.OK -> HandInProblem.FAILED
    }

private fun <T> List<T>.placesOf(test: (T) -> Boolean): List<Int> = indices.filter { test(this[it]) }

internal fun GateOutcome.pageOrNull(): String? = html.takeIf { kind == OutcomeKind.PAGE }

/** Stopped by the gate before the write itself went out: nothing has changed on SIKOLA. */
internal val GateOutcome.wasNeverSent: Boolean
    get() = kind == OutcomeKind.REFUSED || kind == OutcomeKind.ACCOUNT_MISMATCH || kind == OutcomeKind.LOGIN_REQUIRED || kind == OutcomeKind.SESSION_UNCONFIRMED

/** From the first request that changes something on, an error of the platform leaves the end unknown, never "nothing happened". */
internal suspend fun <T> unlessBroken(unknown: T, task: suspend () -> T): T = try {
    task()
} catch (_: Exception) {
    unknown
}
