package dev.ikrar.sulo.core.write

import dev.ikrar.sulo.core.html.decodeEntities
import dev.ikrar.sulo.core.json.asArray
import dev.ikrar.sulo.core.json.asNumber
import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.json.parseJson
import dev.ikrar.sulo.core.text.collapseSpace
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

// What handing in reads of an assignment's own pages (Moodle 4.4, mod_assign): the form with the files in it, how the
// submission stands, and the question before a draft is handed in. A status is told by its code in the markup, never
// by its words.

/** [prepared] is set for FORM. */
internal class EditRead(val kind: FormReadKind, val prepared: PreparedForm? = null)

private const val INIT = "M.form_filemanager.init"
private val STATEMENT_BOX = Regex("""<input\b[^>]*\bname="$STATEMENT_FIELD"[^>]*>""", RegexOption.IGNORE_CASE)
private val AFTER_STATEMENT = Regex("""form-control-feedback|<(input|textarea|select|button)\b|</form>""", RegexOption.IGNORE_CASE)
private val BLOCK_TAG = Regex("""</?(p|div|br|li|ul|ol|h[0-9])\b[^>]*>""", RegexOption.IGNORE_CASE)
private val ANY_TAG = Regex("""<[^>]*>""")
private val INPUT = Regex("""<input\b[^>]*>""", RegexOption.IGNORE_CASE)

/** The submission form of this very account; another one's is no form of ours. */
internal fun readEditPage(html: String, cmId: Long, user: Long): EditRead {
    val (files, rest) = takeFiles(html)
    // A box nobody can read is never ticked for the student.
    val statement = statementIn(rest) ?: return EditRead(FormReadKind.UNSUPPORTED)
    val read = parseSubmissionForm(STATEMENT_BOX.replaceFirst(rest, ""), cmId)
    val form = read.form ?: return EditRead(read.kind)
    if (!hasInput(rest, "userid", "$user")) return EditRead(FormReadKind.UNSUPPORTED)
    return EditRead(FormReadKind.FORM, PreparedForm(form, files, statement))
}

private fun hasInput(html: String, name: String, value: String): Boolean {
    val named = Regex("""\bname="$name"""", RegexOption.IGNORE_CASE)
    val valued = Regex("""\bvalue="$value"""", RegexOption.IGNORE_CASE)
    return INPUT.findAll(html).any { named.containsMatchIn(it.value) && valued.containsMatchIn(it.value) }
}

/**
 * The file manager's list of files, and the page without it: the list comes first in the manager's options and grows
 * with every file, while [parseSubmissionForm] only looks at the options' beginning.
 */
private fun takeFiles(html: String): Pair<List<StoredFile>?, String> {
    val none = null to html
    val at = html.indexOf(INIT)
    val start = if (at < 0) -1 else html.indexOf('{', at)
    val end = if (start < 0) -1 else objectEnd(html, start)
    if (end < 0) return none
    val options = parseJson(html.substring(start, end)).asObject() ?: return none
    val list = options["list"].asArray() ?: return none
    val rest = JsonObject(options + ("list" to JsonArray(emptyList())))
    return list.mapNotNull(::storedFile) to html.substring(0, start) + rest + html.substring(end)
}

private fun storedFile(item: JsonElement): StoredFile? {
    val file = item.asObject() ?: return null
    val name = file["filename"].asText()
    if (name == null || file["type"].asText() == "folder") return null
    val size = file["size"].asNumber() ?: file["size"].asText()?.toDoubleOrNull()
    return StoredFile(name, size?.toLong())
}

/** Where the JSON object starting at [start] ends (exclusive), minding strings; -1 when it never does. */
private fun objectEnd(text: String, start: Int): Int {
    var depth = 0
    var quoted = false
    var i = start
    while (i < text.length) {
        val char = text[i]
        when {
            quoted && char == '\\' -> i += 1
            char == '"' -> quoted = !quoted
            quoted -> Unit
            char == '{' -> depth += 1
            char == '}' -> {
                depth -= 1
                if (depth == 0) return i + 1
            }
        }
        i += 1
    }
    return -1
}

/** The words beside the statement's box: empty without a box, null when there is a box but no words to show. */
private fun statementIn(form: String): String? {
    val box = STATEMENT_BOX.find(form) ?: return ""
    val after = form.substring(box.range.last + 1)
    val beside = AFTER_STATEMENT.find(after)?.let { after.substring(0, it.range.first) } ?: after
    // Cut inside the tag that carries the class: what is left of it is not text.
    val open = beside.lastIndexOf('<')
    val whole = if (open >= 0 && beside.indexOf('>', open) < 0) beside.substring(0, open) else beside
    return decodeEntities(ANY_TAG.replace(BLOCK_TAG.replace(whole, " "), "")).collapseSpace().ifEmpty { null }
}

/** ASSIGN_SUBMISSION_STATUS_*; NONE while there is no submission. */
internal enum class SubmissionCode { SUBMITTED, DRAFT, REOPENED, NONE }

internal data class StatusRead(
    val code: SubmissionCode,
    /** SIKOLA offers "Submit assignment": the lecturer uses drafts, and this one can be handed in. */
    val canHandIn: Boolean,
    /** SIKOLA offers "Remove submission". */
    val canWithdraw: Boolean,
    val isGraded: Boolean,
    /** Surely the student's own: a group's name would stand above the status. */
    val isAlone: Boolean,
) {
    val isGone: Boolean get() = code == SubmissionCode.NONE || code == SubmissionCode.REOPENED
}

private val STATUS_TABLE = Regex("""class="[^"]*\bsubmissionstatustable\b""")
private val STATUS = Regex("""class="[^"]*\bsubmissionstatus(submitted|draft|reopened)\b""")
private val GRADED = Regex("""class="[^"]*\bsubmissiongraded\b""")
private val ROW_NAME = Regex("""<th\b[^>]*>([\s\S]*?)</th>""", RegexOption.IGNORE_CASE)

/** SIKOLA's name for the row that counts the attempts. It looks like a group's row in everything but this. */
private val ATTEMPT_ROWS = setOf("Attempt number", "Jumlah upaya")
private val HAND_IN_LINK = Regex("""/mod/assign/view\.php\?id=[0-9]+&(amp;)?action=submit["&]""")
private val WITHDRAW_LINK = Regex("""[?&;]action=removesubmissionconfirm\b""")

/** Nothing above the status, or only the count of attempts. Any other row, or a language not known here, is not sure. */
private fun isAlone(aboveStatus: String): Boolean {
    val names = ROW_NAME.findAll(aboveStatus).map { decodeEntities(ANY_TAG.replace(it.groupValues[1], "")).collapseSpace() }.toList()
    return names.size == 1 || names.size == 2 && names[0] in ATTEMPT_ROWS
}

/** How the submission stands, from the assignment's own page; null when the page does not show it. */
internal fun readStatusPage(html: String): StatusRead? {
    val table = STATUS_TABLE.find(html)?.let { html.substring(it.range.first) } ?: return null
    val status = STATUS.find(table)
    return StatusRead(
        code = status?.let { SubmissionCode.valueOf(it.groupValues[1].uppercase()) } ?: SubmissionCode.NONE,
        canHandIn = hasInput(html, "action", "submit") || HAND_IN_LINK.containsMatchIn(html),
        canWithdraw = hasInput(html, "action", "removesubmissionconfirm") || WITHDRAW_LINK.containsMatchIn(html),
        isGraded = GRADED.containsMatchIn(table),
        isAlone = status != null && isAlone(table.substring(0, status.range.first)),
    )
}

private val ANY_FORM = Regex("""<form\b[\s\S]*?</form>""", RegexOption.IGNORE_CASE)
private val CONFIRM_FIELDS = setOf("id", "action", "sesskey", CONFIRM_MARK, STATEMENT_FIELD, "submitbutton", "cancel")

/**
 * The statement in SIKOLA's question before a draft is handed in, empty without one. Null when SIKOLA does not ask
 * it, or asks for more than Sulo knows.
 */
internal fun readConfirmPage(html: String, cmId: Long): String? {
    val form = ANY_FORM.findAll(html).map { it.value }.firstOrNull { "name=\"$CONFIRM_MARK\"" in it } ?: return null
    val fields = namedInputs(form).toMap()
    if (fields.keys.any { it !in CONFIRM_FIELDS } || fields["id"] != "$cmId" || fields["action"] != "confirmsubmit") return null
    return statementIn(form)
}
