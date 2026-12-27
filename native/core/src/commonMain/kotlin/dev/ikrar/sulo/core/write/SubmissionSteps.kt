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
import kotlinx.serialization.json.JsonElement

/** The largest file Sulo sends, whatever the assignment allows. */
public const val SUBMIT_MAX_BYTES: Long = 50L * 1024 * 1024

internal const val UPLOAD_PATH: String = "/repository/repository_ajax.php?action=upload"
internal const val UPLOAD_FILE_FIELD: String = "repo_upload_file"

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
internal fun saveBody(form: SubmissionForm, label: String = SAVE_LABEL): String = formBody(
    listOf(
        FormField("lastmodified", "${form.lastModified}"),
        FormField("id", "${form.cmId}"),
        FormField("action", "savesubmission"),
        FormField("sesskey", SESSKEY_FORM_MARKER),
        FormField("_qf__mod_assign_submission_form", "1"),
        FormField("mform_isexpanded_id_submissionheader", "1"),
        FormField("files_filemanager", "${form.draftItemId}"),
        FormField("submitbutton", label),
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

private fun isFileName(name: String): Boolean =
    name.length in 1..FILE_NAME_MAX && name.none { it < ' ' || it in "\\/:*?\"<>|" }

/** Whether a save is exactly what [saveBody] builds for this assignment. */
internal fun isSubmissionSave(cmId: Long, body: String): Boolean {
    val fields = parseForm(body)
    if (fields.map { it.name } != SAVE_KEYS) return false
    return fields.valueOf("action") == "savesubmission" && fields.valueOf("id") == "$cmId" &&
        fields.valueOf("sesskey") == SESSKEY_FORM_MARKER && fields.valueOf("_qf__mod_assign_submission_form") == "1" &&
        positiveId(fields.valueOf("files_filemanager")) != null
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
