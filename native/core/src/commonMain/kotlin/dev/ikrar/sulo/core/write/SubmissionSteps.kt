package dev.ikrar.sulo.core.write

import dev.ikrar.sulo.core.json.asNumber
import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.net.asciiLowercase
import dev.ikrar.sulo.core.net.formBody
import dev.ikrar.sulo.core.net.parseForm
import dev.ikrar.sulo.core.net.valueOf
import dev.ikrar.sulo.core.platform.FormField
import dev.ikrar.sulo.core.platform.PickedFile
import dev.ikrar.sulo.core.request.ASSIGN_PAGE
import kotlinx.serialization.json.JsonElement

/** The largest file Sulo sends, whatever the assignment allows. */
public const val SUBMIT_MAX_BYTES: Long = 50L * 1024 * 1024

internal const val UPLOAD_PATH: String = "/repository/repository_ajax.php?action=upload"

/** Only ever the draft area of the student's own form. */
internal const val DROP_PATH: String = "/repository/draftfiles_ajax.php?action=delete"
internal const val UPLOAD_FILE_FIELD: String = "repo_upload_file"

/** The statement a lecturer can ask for: sent only when the student ticked it in Sulo, under its own words. */
internal const val STATEMENT_FIELD: String = "submissionstatement"
internal const val CONFIRM_MARK: String = "_qf__mod_assign_confirm_submission_form"

/** An assignment's own pages, only looked at: the form, how the submission stands, and the question before a draft is handed in. */
public enum class SubmissionPage(internal val key: String, private val query: String) {
    FORM("form", "&action=editsubmission"),
    STATUS("status", ""),
    CONFIRM("confirm", "&action=submit"),
    ;

    internal fun path(cmId: Long): String = "$ASSIGN_PAGE?id=$cmId$query"
}

/** One request of a hand-in. The gate lets it through only when it is exactly what the functions here build ([isAllowed]). */
public sealed interface SubmitStep {
    public data class Read(val page: SubmissionPage, val cmId: Long) : SubmitStep
    public data class Upload(val fields: List<FormField>, val file: PickedFile) : SubmitStep
    public data class Save(val cmId: Long, val body: String, val isAgreed: Boolean = false) : SubmitStep

    /** A saved draft handed in for grading. */
    public data class HandIn(val cmId: Long, val body: String, val isAgreed: Boolean = false) : SubmitStep

    /** A file the student chose to replace or remove leaves the form's draft. */
    public data class Drop(val cmId: Long, val body: String) : SubmitStep

    /** All of the student's own submission is taken back. */
    public data class Withdraw(val cmId: Long, val body: String) : SubmitStep
}

/** What the save button carries. SIKOLA only looks whether it is there. */
private const val SAVE_LABEL = "Simpan perubahan"
private const val FILE_NAME_MAX = 200

public enum class FileCheck { OK, TOO_BIG, WRONG_TYPE, TOO_MANY, EMPTY }

/** Whether a picked file fits the assignment, before anything is sent. */
public fun checkFile(form: SubmissionForm, name: String, size: Long): FileCheck {
    if (size <= 0) return FileCheck.EMPTY
    if (form.fileCount >= form.maxFiles) return FileCheck.TOO_MANY
    if (form.maxBytes != null && size > form.maxBytes) return FileCheck.TOO_BIG
    if (form.accepted.isNotEmpty() && extensionOf(name) !in form.accepted) return FileCheck.WRONG_TYPE
    return FileCheck.OK
}

private fun extensionOf(name: String): String? {
    val dot = name.lastIndexOf('.')
    val letters = if (dot < 0) "" else name.substring(dot + 1)
    val isPlain = letters.length in 1..10 && letters.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' }
    return if (isPlain) ".$letters".asciiLowercase() else null
}

/** The fields SIKOLA's own file picker sends beside the file. */
internal fun uploadFields(form: SubmissionForm, fileName: String): List<FormField> = listOf(
    FormField("title", fileName),
    FormField("author", ""),
    FormField("license", "allrightsreserved"),
    FormField("itemid", "${form.draftItemId}"),
    FormField("repo_id", "${form.uploadRepoId}"),
    FormField("p", ""),
    FormField("page", ""),
    FormField("env", "filemanager"),
    FormField("sesskey", SESSKEY_FORM_MARKER),
    FormField("client_id", form.clientId),
    FormField("maxbytes", "${form.maxBytes ?: -1}"),
    FormField("areamaxbytes", "-1"),
    FormField("ctx_id", "${form.contextId}"),
    FormField("savepath", "/"),
)

/** The form as the page holds it, with the draft that now has the new file. */
internal fun saveBody(form: SubmissionForm, label: String = SAVE_LABEL, isAgreed: Boolean = false): String = formBody(
    listOfNotNull(
        FormField("lastmodified", "${form.lastModified}"),
        FormField("id", "${form.cmId}"),
        FormField("action", "savesubmission"),
        FormField("sesskey", SESSKEY_FORM_MARKER),
        FormField("_qf__mod_assign_submission_form", "1"),
        FormField("mform_isexpanded_id_submissionheader", "1"),
        FormField("files_filemanager", "${form.draftItemId}"),
        if (isAgreed) FormField(STATEMENT_FIELD, "1") else null,
        FormField("submitbutton", label),
    ),
)

/** "Submit assignment", confirmed: the fields of SIKOLA's own question. */
internal fun handInBody(cmId: Long, isAgreed: Boolean): String = formBody(
    listOfNotNull(
        FormField("id", "$cmId"),
        FormField("action", "confirmsubmit"),
        FormField("sesskey", SESSKEY_FORM_MARKER),
        FormField(CONFIRM_MARK, "1"),
        if (isAgreed) FormField(STATEMENT_FIELD, "1") else null,
        FormField("submitbutton", SAVE_LABEL),
    ),
)

/**
 * One file taken out of the form's draft area, as SIKOLA's own file manager does it. What is handed in stays as it is
 * until the form is saved.
 */
internal fun dropBody(form: SubmissionForm, fileName: String): String = formBody(
    listOf(
        FormField("sesskey", SESSKEY_FORM_MARKER),
        FormField("client_id", form.clientId),
        FormField("filepath", "/"),
        FormField("itemid", "${form.draftItemId}"),
        FormField("filename", fileName),
    ),
)

/** SIKOLA names the folder it took the file out of; plain `false` means that nothing was taken out. */
internal fun wasDropped(answer: JsonElement?): Boolean = answer.asObject()?.get("filepath").asText() == "/"

/** "Remove submission", confirmed: the fields of the button on SIKOLA's own question. */
internal fun withdrawBody(cmId: Long, user: Long): String = formBody(
    listOf(
        FormField("id", "$cmId"),
        FormField("action", "removesubmission"),
        FormField("sesskey", SESSKEY_FORM_MARKER),
        FormField("userid", "$user"),
    ),
)

private val UPLOAD_KEYS = listOf(
    "title", "author", "license", "itemid", "repo_id", "p", "page", "env", "sesskey", "client_id", "maxbytes",
    "areamaxbytes", "ctx_id", "savepath",
)
private val SAVE_KEYS = listOf(
    "lastmodified", "id", "action", "sesskey", "_qf__mod_assign_submission_form", "mform_isexpanded_id_submissionheader",
    "files_filemanager", "submitbutton",
)

/** Whether an upload is exactly what [uploadFields] builds, with the session key only as the marker. */
internal fun isSubmissionUpload(fields: List<FormField>, file: PickedFile): Boolean {
    if (fields.map { it.name } != UPLOAD_KEYS) return false
    val fixed = fields.valueOf("sesskey") == SESSKEY_FORM_MARKER && fields.valueOf("env") == "filemanager" &&
        fields.valueOf("savepath") == "/" && fields.valueOf("title") == file.name
    val ids = listOf("itemid", "repo_id", "ctx_id").all { positiveId(fields.valueOf(it)) != null }
    return fixed && ids && isFileName(file.name) && file.size in 1..SUBMIT_MAX_BYTES
}

internal fun isFileName(name: String): Boolean =
    name.length in 1..FILE_NAME_MAX && name.none { it < ' ' || it in "\\/:*?\"<>|" }

private val HAND_IN_KEYS = listOf("id", "action", "sesskey", CONFIRM_MARK, "submitbutton")
private val DROP_KEYS = listOf("sesskey", "client_id", "filepath", "itemid", "filename")
private val WITHDRAW_KEYS = listOf("id", "action", "sesskey", "userid")
private val CLIENT_ID_TEXT = Regex("[0-9a-f]{6,40}")

/** Whether a step may leave for [user]. */
internal fun isAllowed(step: SubmitStep, user: Long): Boolean = when (step) {
    is SubmitStep.Read -> step.cmId > 0
    is SubmitStep.Upload -> isSubmissionUpload(step.fields, step.file)
    is SubmitStep.Save -> isSubmissionSave(step.cmId, step.body, step.isAgreed)
    is SubmitStep.HandIn -> {
        val fields = parseForm(step.body)
        fields.isFor(step.cmId, "confirmsubmit", HAND_IN_KEYS, step.isAgreed) && fields.valueOf(CONFIRM_MARK) == "1"
    }
    is SubmitStep.Drop -> step.cmId > 0 && isDraftDrop(parseForm(step.body))
    is SubmitStep.Withdraw -> {
        val fields = parseForm(step.body)
        fields.isFor(step.cmId, "removesubmission", WITHDRAW_KEYS) && positiveId(fields.valueOf("userid")) == user
    }
}

/** Whether a save is exactly what [saveBody] builds for this assignment. */
internal fun isSubmissionSave(cmId: Long, body: String, isAgreed: Boolean = false): Boolean {
    val fields = parseForm(body)
    return fields.isFor(cmId, "savesubmission", SAVE_KEYS, isAgreed) && fields.valueOf("_qf__mod_assign_submission_form") == "1" &&
        positiveId(fields.valueOf("files_filemanager")) != null
}

/** Exactly these fields in this order; the statement goes along exactly when the step says the student agreed to it. */
private fun List<FormField>.isFor(cmId: Long, action: String, keys: List<String>, isAgreed: Boolean = false): Boolean {
    val wanted = if (isAgreed) keys.dropLast(1) + STATEMENT_FIELD + keys.last() else keys
    return cmId > 0 && map { it.name } == wanted && valueOf("id") == "$cmId" && valueOf("action") == action &&
        valueOf("sesskey") == SESSKEY_FORM_MARKER && (!isAgreed || valueOf(STATEMENT_FIELD) == "1")
}

private fun isDraftDrop(fields: List<FormField>): Boolean {
    val name = fields.valueOf("filename").orEmpty()
    // "." is the folder itself, with everything in it.
    return fields.map { it.name } == DROP_KEYS && isFileName(name) && name.any { it != '.' } &&
        fields.valueOf("sesskey") == SESSKEY_FORM_MARKER && fields.valueOf("filepath") == "/" &&
        CLIENT_ID_TEXT.matches(fields.valueOf("client_id").orEmpty()) && positiveId(fields.valueOf("itemid")) != null
}

internal enum class UploadAnswerKind { OK, EXISTS, ERROR }

/** [detail] is the stored name for OK and SIKOLA's code for ERROR. */
internal data class UploadAnswer(val kind: UploadAnswerKind, val detail: String? = null)

internal fun readUploadAnswer(answer: JsonElement?): UploadAnswer {
    val fields = answer.asObject() ?: return UploadAnswer(UploadAnswerKind.ERROR, "bad_response")
    if (fields["event"].asText() == "fileexists") return UploadAnswer(UploadAnswerKind.EXISTS)
    if (fields["error"].asText() != null) return UploadAnswer(UploadAnswerKind.ERROR, fields["errorcode"].asText() ?: "upload_error")
    val file = fields["file"].asText()
    val hasId = fields["id"].asNumber() != null || fields["id"].asText() != null
    return if (file != null && hasId) UploadAnswer(UploadAnswerKind.OK, file) else UploadAnswer(UploadAnswerKind.ERROR, "bad_response")
}
