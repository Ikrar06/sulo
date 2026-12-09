package dev.ikrar.sulo.session

import org.json.JSONArray
import org.json.JSONObject

/** Pure rules for requests to SIKOLA (no android.* here; unit-tested). */
object SikolaRequest {
    /** The same five read-only functions as the extension (packages/core/src/moodle/calls.ts). */
    val ALLOWED = setOf(
        "core_session_time_remaining",
        "core_calendar_get_action_events_by_timesort",
        "core_courseformat_get_state",
        "message_popup_get_popup_notifications",
        "core_course_get_enrolled_courses_by_timeline_classification",
    )

    /**
     * nosessionupdate: false only for a sync the user started (opening the
     * app, pull to refresh, "Perbarui"), which is real activity. Everything
     * else leaves the session alone. Never a request just to keep it alive.
     */
    fun noSessionUpdate(userInitiated: Boolean): Boolean = !userInitiated

    /**
     * The background watching check (M8c.3, owner's decision of 18 Nov
     * 2026): only while the user has "Pantau tugas baru" on and the remote
     * config allows it (the worker runs only then), it keeps the session
     * active on purpose, so it sends nosessionupdate=false like a sync the
     * user started. No other request does.
     */
    fun watchBatchUrl(sesskey: String, functions: List<String>): String = batchUrl(sesskey, functions, userInitiated = true)

    /** What JavaScript puts where the calendar form's sesskey goes (core NATIVE_SESSKEY); replaced here, never the other way. */
    const val SESSKEY_MARKER = "SESSKEYNATIVE"

    /**
     * A write body (owner decision 9 Dec 2026; core moodle/write-calls.ts writeOfBody, shared
     * write-vectors.json): one call, exactly core's keys, an allowed write with valid arguments,
     * and the calendar form's sesskey only as the marker. The function name, or null.
     */
    fun allowedWrite(body: String): String? = runCatching {
        val array = JSONArray(body)
        if (array.length() != 1) return null
        val item = array.getJSONObject(0)
        if (item.keys().asSequence().toSet() != setOf("index", "methodname", "args")) return null
        if (!isInt(item.get("index")) || (item.get("index") as Number).toLong() != 0L) return null
        val name = item.get("methodname") as? String ?: return null
        val args = item.get("args") as? JSONObject ?: return null
        val keys = args.keys().asSequence().toSet()
        val ok = when (name) {
            "core_message_mark_notification_read" -> keys == setOf("notificationid", "timeread") && positive(args.get("notificationid")) && isInt(args.get("timeread")) && (args.get("timeread") as Number).toLong() >= 0
            "core_completion_update_activity_completion_status_manually" -> keys == setOf("cmid", "completed") && positive(args.get("cmid")) && args.get("completed") is Boolean
            "core_calendar_submit_create_update_form" -> keys == setOf("formdata") && calendarForm(args.get("formdata"))
            "core_calendar_delete_calendar_events" -> keys == setOf("events") && (args.get("events") as? JSONArray)?.let { events ->
                events.length() == 1 && (events.get(0) as? JSONObject)?.let { e -> e.keys().asSequence().toSet() == setOf("eventid", "repeat") && positive(e.get("eventid")) && e.get("repeat") == false } == true
            } == true
            else -> false
        }
        if (ok) name else null
    }.getOrNull()

    /** The calendar form with the real sesskey in place of the marker; the body is checked by allowedWrite first. */
    fun withSesskey(body: String, sesskey: String): String {
        val array = JSONArray(body)
        val item = array.getJSONObject(0)
        if (item.getString("methodname") != "core_calendar_submit_create_update_form") return body
        val args = item.getJSONObject("args")
        val form = args.getString("formdata").split("&").joinToString("&") { if (it == "sesskey=$SESSKEY_MARKER") "sesskey=${java.net.URLEncoder.encode(sesskey, "UTF-8")}" else it }
        args.put("formdata", form)
        return array.toString()
    }

    private fun isInt(v: Any?): Boolean = v is Int || v is Long
    private fun positive(v: Any?): Boolean = isInt(v) && (v as Number).toLong() > 0

    private fun calendarForm(v: Any?): Boolean {
        val raw = v as? String ?: return false
        if (raw.length > 4000) return false
        val pairs = raw.split("&").filter { it.isNotEmpty() }.map { p ->
            val at = p.indexOf('=')
            val k = if (at < 0) p else p.substring(0, at)
            val value = if (at < 0) "" else p.substring(at + 1)
            java.net.URLDecoder.decode(k, "UTF-8") to java.net.URLDecoder.decode(value, "UTF-8")
        }
        fun all(k: String) = pairs.filter { it.first == k }.map { it.second }
        return all("eventtype").firstOrNull() == "user" && all("id").firstOrNull() == "0" &&
            all("courseid").isEmpty() && all("groupid").isEmpty() && all("categoryid").isEmpty() &&
            all("sesskey") == listOf(SESSKEY_MARKER)
    }

    /** The function names of a batch body, or null when it is not a valid, allowlisted batch. */
    fun allowedFunctions(body: String): List<String>? = runCatching {
        val array = JSONArray(body)
        if (array.length() == 0) return null
        (0 until array.length()).map { i ->
            val name = array.getJSONObject(i).getString("methodname")
            if (name !in ALLOWED) return null
            name
        }
    }.getOrNull()

    fun batchUrl(sesskey: String, functions: List<String>, userInitiated: Boolean): String {
        val info = functions.joinToString(",")
        val tail = if (noSessionUpdate(userInitiated)) "&nosessionupdate=true" else ""
        return "${Sikola.ORIGIN}/lib/ajax/service.php?sesskey=$sesskey&info=$info$tail"
    }

    /**
     * Moodle's "please log in again": the session is over. Read the way core
     * reads it (packages/core/src/moodle/client.ts interpretBatch): only a
     * top-level error, or an error on core_session_time_remaining itself.
     * An error on another call is that call's own: requireloginerror on one
     * course's get_state means that course can't be opened (hidden, enrolment
     * ended), not that the user is signed out. Moodle stops the batch at the
     * first error, so the calls after it simply have no answer.
     */
    fun loginRequired(body: String, functions: List<String>): Boolean = sessionCodes(body, functions).any { it in LOGIN_CODES }

    fun invalidSesskey(body: String, functions: List<String>): Boolean = "invalidsesskey" in sessionCodes(body, functions)

    /** core_session_time_remaining answered without an error: SIKOLA knows this session. */
    fun sessionAnswered(body: String, functions: List<String>): Boolean = runCatching {
        val at = functions.indexOf("core_session_time_remaining")
        val text = body.trim()
        at >= 0 && text.startsWith("[") && JSONArray(text).optJSONObject(at)?.let { it.has("data") && !it.optBoolean("error", false) } == true
    }.getOrDefault(false)

    private val LOGIN_CODES = setOf("servicerequireslogin", "requireloginerror")

    /** The error codes that speak for the whole session: top-level, or core_session_time_remaining's own. */
    fun sessionCodes(body: String, functions: List<String>): List<String> {
        val text = body.trim()
        return runCatching {
            when {
                text.startsWith("{") -> listOfNotNull(JSONObject(text).optString("errorcode").ifEmpty { null })
                text.startsWith("[") -> {
                    val at = functions.indexOf("core_session_time_remaining")
                    val item = if (at >= 0) JSONArray(text).optJSONObject(at) else null
                    listOfNotNull(item?.takeIf { it.optBoolean("error", false) }?.optJSONObject("exception")?.optString("errorcode")?.ifEmpty { null })
                }
                else -> emptyList()
            }
        }.getOrDefault(emptyList())
    }
}
