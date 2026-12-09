package dev.ikrar.sulo.session

import java.net.URLDecoder
import java.net.URLEncoder

/**
 * "Kumpulkan dari Sulo" (owner decision 9 Dec 2026): the three requests of
 * one submission, as pure rules (no android.* here; unit-tested against the
 * shared packages/core/src/write/submit-vectors.json, which core's
 * checkSubmitStep and submissionPageForJs produced). The form page by its
 * cmid; an upload with exactly the file picker's fields; a save with exactly
 * the form's fields. The sesskey arrives only as the marker and is put in
 * here; the page goes to JavaScript as its form and file manager only, with
 * every sesskey replaced by the marker.
 */
object SikolaSubmit {
    const val ASSIGN_PATH = "/mod/assign/view.php"
    const val UPLOAD_PATH = "/repository/repository_ajax.php?action=upload"
    const val MAX_BYTES = 50L * 1024 * 1024
    private val UPLOAD_KEYS = listOf("title", "author", "license", "itemid", "repo_id", "p", "page", "env", "sesskey", "client_id", "maxbytes", "areamaxbytes", "ctx_id", "savepath")
    private val SAVE_KEYS = listOf("lastmodified", "id", "action", "sesskey", "_qf__mod_assign_submission_form", "mform_isexpanded_id_submissionheader", "files_filemanager", "submitbutton")
    private val FILE_NAME = Regex("^[^\\\\/:*?\"<>|\\u0000-\\u001f]{1,200}$")
    private val POSITIVE = Regex("^\\d{1,12}$")
    private val FORM_START = Regex("<form\\b[^>]*\\bclass=\"[^\"]*\\bmform\\b[^\"]*\"[^>]*>", RegexOption.IGNORE_CASE)
    private const val MANAGER_INIT = "M.form_filemanager.init"
    private const val MANAGER_INIT_MAX = 20_000

    private fun positive(s: String?): Long? = s?.takeIf { POSITIVE.matches(it) }?.toLong()?.takeIf { it > 0 }

    /** The student's own submission form for one assignment. */
    fun formUrl(cmid: Long): String? = if (cmid in 1..999_999_999_999) "${Sikola.ORIGIN}$ASSIGN_PATH?id=$cmid&action=editsubmission" else null

    /** Whether an upload is exactly what core builds (checkSubmitStep). `fileName` must also be the title. */
    fun uploadAllowed(fields: List<Pair<String, String>>, fileName: String, size: Long): Boolean {
        if (fields.map { it.first } != UPLOAD_KEYS) return false
        val f = fields.toMap()
        if (f["sesskey"] != SikolaRequest.SESSKEY_MARKER || f["env"] != "filemanager" || f["savepath"] != "/" || f["title"] != fileName) return false
        if (positive(f["itemid"]) == null || positive(f["repo_id"]) == null || positive(f["ctx_id"]) == null) return false
        return FILE_NAME.matches(fileName) && size in 1..MAX_BYTES
    }

    /** The upload's fields with the real sesskey; checked by uploadAllowed first. */
    fun uploadWithSesskey(fields: List<Pair<String, String>>, sesskey: String): List<Pair<String, String>> =
        fields.map { (k, v) -> if (k == "sesskey" && v == SikolaRequest.SESSKEY_MARKER) k to sesskey else k to v }

    private fun pairs(body: String): List<Pair<String, String>>? = runCatching {
        body.split("&").filter { it.isNotEmpty() }.map { p ->
            val at = p.indexOf('=')
            val k = if (at < 0) p else p.substring(0, at)
            val v = if (at < 0) "" else p.substring(at + 1)
            URLDecoder.decode(k, "UTF-8") to URLDecoder.decode(v, "UTF-8")
        }
    }.getOrNull()

    /** A save body exactly as core builds it (checkSubmitStep): the assignment's cmid, or null. */
    fun saveAllowed(body: String): Long? {
        if (body.length > 4000) return null
        val p = pairs(body) ?: return null
        if (p.map { it.first } != SAVE_KEYS) return null
        val f = p.toMap()
        val id = positive(f["id"]) ?: return null
        if (f["id"] != id.toString()) return null
        val ok = f["action"] == "savesubmission" && f["sesskey"] == SikolaRequest.SESSKEY_MARKER &&
            f["_qf__mod_assign_submission_form"] == "1" && positive(f["files_filemanager"]) != null
        return if (ok) id else null
    }

    /** The save body with the real sesskey; checked by saveAllowed first. */
    fun saveWithSesskey(body: String, sesskey: String): String =
        body.split("&").joinToString("&") { if (it == "sesskey=${SikolaRequest.SESSKEY_MARKER}") "sesskey=${URLEncoder.encode(sesskey, "UTF-8")}" else it }

    /**
     * What JavaScript may see of the submission page: the form and the file
     * manager's init call, every secret replaced by the marker; "" without
     * the form. The same text as core's submissionPageForJs.
     */
    fun formForJs(html: String, secrets: Collection<String>): String {
        val start = FORM_START.find(html)?.range?.first ?: return ""
        val end = html.indexOf("</form>", start)
        if (end < 0) return ""
        val form = html.substring(start, end) + "</form>"
        val at = html.indexOf(MANAGER_INIT)
        val close = if (at < 0) -1 else html.indexOf("});", at)
        val init = if (close < 0 || close - at > MANAGER_INIT_MAX) "" else html.substring(at, close + 3)
        var out = "<html><body>\n$form\n${if (init.isEmpty()) "" else "<script>$init</script>\n"}</body></html>"
        for (secret in secrets) if (secret.length >= 8) out = out.replace(secret, SikolaRequest.SESSKEY_MARKER)
        return out
    }
}
