package dev.ikrar.sulo.core.write

import dev.ikrar.sulo.core.net.asciiLowercase
import dev.ikrar.sulo.core.net.isPlainNumber

/** SIKOLA's own submission form for one assignment, reduced to what is needed to change its files. */
public data class SubmissionForm(
    val cmId: Long,
    val lastModified: Long,
    /** The draft area the form was opened with; it holds the files already handed in. */
    val draftItemId: Long,
    val fileCount: Long,
    val maxFiles: Long,
    /** Null when SIKOLA sets no limit of its own. */
    val maxBytes: Long?,
    /** Such as ".pdf"; empty when any kind is fine. */
    val accepted: List<String>,
    val uploadRepoId: Long,
    val contextId: Long,
    val clientId: String,
)

internal enum class FormReadKind {
    FORM,

    /** No form on the page: closed, past its last date, or not open to this student. */
    CLOSED,

    /** A form with a part Sulo does not know. Saving it could empty that part, so SIKOLA's page is used instead. */
    UNSUPPORTED,
}

/** [field] names the unknown part, for UNSUPPORTED. */
internal data class FormRead(val kind: FormReadKind, val form: SubmissionForm? = null, val field: String? = null)

private val KNOWN_FIELDS = setOf(
    "lastmodified", "id", "userid", "action", "sesskey", "_qf__mod_assign_submission_form",
    "mform_isexpanded_id_submissionheader", "files_filemanager", "submitbutton", "cancel",
)
private const val MANAGER_INIT = "M.form_filemanager.init"
private const val MANAGER_MAX = 20_000

internal fun positiveId(text: String?): Long? = text?.takeIf { isPlainNumber(it, 12) }?.toLong()?.takeIf { it > 0 }

/** Reads only the form's own fields and the file manager's options; never the submission or anyone's comments. */
internal fun parseSubmissionForm(html: String, cmId: Long): FormRead {
    val inputs = formInputs(html) ?: return FormRead(FormReadKind.CLOSED)
    inputs.firstOrNull { it.first !in KNOWN_FIELDS }?.let { return unsupported(it.first) }
    fun value(name: String): String? = inputs.firstOrNull { it.first == name }?.second
    if (positiveId(value("id")) != cmId || value("action") != "savesubmission") return FormRead(FormReadKind.CLOSED)
    val lastModified = value("lastmodified")?.let { if (it.isEmpty()) 0 else it.takeIf { digits -> isPlainNumber(digits, 15) }?.toLong() }
    val draft = positiveId(value("files_filemanager"))
    val options = managerOptions(html)
    if (draft == null || lastModified == null || options == null) return unsupported("files_filemanager")
    if (options.itemId != draft) return unsupported("filemanager")
    val form = SubmissionForm(
        cmId = cmId,
        lastModified = lastModified,
        draftItemId = draft,
        fileCount = options.fileCount,
        maxFiles = (options.maxFiles ?: return unsupported("filemanager")).let { if (it < 0) Long.MAX_VALUE else it },
        maxBytes = options.maxBytes?.takeIf { it > 0 },
        accepted = options.accepted ?: return unsupported("accepted_types"),
        uploadRepoId = options.uploadRepoId ?: return unsupported("filemanager"),
        contextId = options.contextId ?: return unsupported("filemanager"),
        clientId = options.clientId ?: return unsupported("filemanager"),
    )
    return FormRead(FormReadKind.FORM, form)
}

private fun unsupported(field: String) = FormRead(FormReadKind.UNSUPPORTED, field = field)

private val FORM_START = Regex("""<form\b[^>]*\bclass="[^"]*\bmform\b[^"]*"[^>]*>""", RegexOption.IGNORE_CASE)
private val INPUT_TAG = Regex("""<(input|textarea|select)\b[^>]*>""", RegexOption.IGNORE_CASE)
private val NAME = Regex("""\bname="([^"]*)"""", RegexOption.IGNORE_CASE)
private val VALUE = Regex("""\bvalue="([^"]*)"""", RegexOption.IGNORE_CASE)

/** The named fields of the submission form in order, or null when the page has no such form. */
private fun formInputs(html: String): List<Pair<String, String>>? {
    val start = FORM_START.find(html)?.range?.first ?: return null
    val end = html.indexOf("</form>", start)
    val form = if (end < 0) html.substring(start) else html.substring(start, end)
    if ("name=\"_qf__mod_assign_submission_form\"" !in form) return null
    return namedInputs(form)
}

/** Every named field in a piece of a page, in order. */
internal fun namedInputs(form: String): List<Pair<String, String>> = INPUT_TAG.findAll(form).mapNotNull { tag ->
    val name = NAME.find(tag.value)?.groupValues?.get(1)?.ifEmpty { null } ?: return@mapNotNull null
    name to VALUE.find(tag.value)?.groupValues?.get(1).orEmpty()
}.toList()

private class ManagerOptions(
    val itemId: Long?,
    val maxFiles: Long?,
    val maxBytes: Long?,
    val fileCount: Long,
    val contextId: Long?,
    val clientId: String?,
    val accepted: List<String>?,
    val uploadRepoId: Long?,
)

private val ITEM_ID = Regex(""""itemid":([0-9]+)""")
private val MAX_FILES = Regex(""""maxfiles":"?(-?[0-9]+)""")
private val MAX_BYTES = Regex(""""maxbytes":"?(-?[0-9]+)""")
private val FILE_COUNT = Regex(""""filecount":([0-9]+)""")
private val CONTEXT_ID = Regex(""""context":\{"id":([0-9]+)""")
private val CTX_ID = Regex(""""ctx_id":([0-9]+)""")
private val CLIENT_ID = Regex(""""client_id":"([0-9a-f]{6,40})"""")
private val ACCEPTED = Regex(""""accepted_types":\[([^\]]*)\]""")
private val EXTENSION = Regex(""""(\.[A-Za-z0-9]{1,10})"""")
private val UPLOAD_REPOSITORY = Regex(""""([0-9]+)":\{"id":"?[0-9]+"?,"name":"[^"]*","type":"upload"""")

private val QUOTED = Regex(""""[^"]*"""")

private fun endingsIn(list: String): List<String> = EXTENSION.findAll(list).map { it.groupValues[1].asciiLowercase() }.toList()

/**
 * The endings the assignment takes. The manager's own list comes first and may name whole groups ("document",
 * "image/png"); its file picker's list, further on, has every ending of them. SIKOLA only looks at the kind when the
 * form is saved, so a list nobody can read is null and never "any kind".
 */
private fun acceptedIn(options: String): List<String>? {
    val lists = ACCEPTED.findAll(options).map { it.groupValues[1] }.toList()
    val named = QUOTED.findAll(lists.firstOrNull().orEmpty()).map { it.value }.toList()
    val endings = endingsIn(lists.firstOrNull().orEmpty())
    if ("\"*\"" in named) return emptyList()
    if (endings.size == named.size) return endings
    val spelled = lists.drop(1).flatMap(::endingsIn)
    return if (spelled.isEmpty()) null else (endings + spelled).distinct()
}

/** The file manager's options, from the call that starts it. */
private fun managerOptions(html: String): ManagerOptions? {
    val at = html.indexOf(MANAGER_INIT)
    if (at < 0) return null
    val text = html.substring(at, minOf(html.length, at + MANAGER_MAX))
    fun first(pattern: Regex): String? = pattern.find(text)?.groupValues?.get(1)
    return ManagerOptions(
        itemId = first(ITEM_ID)?.toLongOrNull(),
        maxFiles = first(MAX_FILES)?.toLongOrNull(),
        maxBytes = first(MAX_BYTES)?.toLongOrNull(),
        fileCount = first(FILE_COUNT)?.toLongOrNull() ?: 0,
        contextId = (first(CONTEXT_ID) ?: first(CTX_ID))?.toLongOrNull(),
        clientId = first(CLIENT_ID),
        accepted = acceptedIn(text),
        uploadRepoId = first(UPLOAD_REPOSITORY)?.toLongOrNull(),
    )
}
