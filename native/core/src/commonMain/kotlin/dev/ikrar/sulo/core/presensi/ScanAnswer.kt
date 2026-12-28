package dev.ikrar.sulo.core.presensi

import dev.ikrar.sulo.core.net.Address
import dev.ikrar.sulo.core.net.isPlainNumber
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.request.ATTENDANCE_PAGE
import dev.ikrar.sulo.core.request.GateOutcome
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.request.OutcomeKind
import dev.ikrar.sulo.core.request.badResponse
import dev.ikrar.sulo.core.request.httpError
import dev.ikrar.sulo.core.request.loginRequired
import kotlinx.serialization.json.JsonPrimitive

public enum class ScanResult {
    /**
     * SIKOLA took the code and led on to its course. It does so for a meeting that is closed too: only the course's own
     * list, read again, shows whether it is recorded.
     */
    SENT,

    /** SIKOLA already had something recorded for this meeting; not necessarily "hadir". */
    ALREADY,

    /** The code on the screen has changed since. */
    CODE_CHANGED,

    /** The lecturer lets students choose their status themselves. Sulo never chooses one. */
    CHOOSE,

    /** A code of a course this student does not take. */
    NOT_YOURS,
    SIGN_IN,

    /** No connection. */
    OFFLINE,

    /** SIKOLA struggles or Sulo waits for it; nothing was sent. */
    LATER,

    /** Switched off from afar; nothing was sent. */
    OFF,

    /** It may have arrived or not. */
    UNSURE,
}

/** [courseId] for SENT, when the course is one Sulo knows. */
public data class ScanAnswer(val result: ScanResult, val courseId: Long? = null)

internal const val NOT_ENROLLED = "not_enrolled"
internal const val CHOOSE_STATUS = "choose_status"
private const val ALREADY_CODE = "attendance_already_submitted"
private const val WRONG_CODE = "qr_pass_wrong"

/** Moodle's error page links to its manual by the error's code, the same in every language. */
private val ERROR_CODE = Regex("error/(?:mod_)?attendance/([a-z_]{1,60})")
private val STATUS_FIELD = Regex("""<input\b[^>]*\bname="status"""", RegexOption.IGNORE_CASE)

/** Told by the status, the address and the error's code, never by the words on the page. */
internal fun readScanReply(reply: HttpReply): GateOutcome {
    if (reply.isRedirect) return readWayOn(Address.parse(reply.header("location").orEmpty()))
    val code = ERROR_CODE.find(reply.body)?.groupValues?.get(1)
    return when {
        code != null -> GateOutcome(OutcomeKind.WRITE_ERROR, errorcode = code)
        !reply.isSuccess -> httpError(reply.status)
        STATUS_FIELD.containsMatchIn(reply.body) -> GateOutcome(OutcomeKind.WRITE_ERROR, errorcode = CHOOSE_STATUS)
        else -> badResponse("scan answer")
    }
}

private fun readWayOn(target: Address?): GateOutcome {
    if (target == null || target.origin != Limits.SIKOLA_ORIGIN) return badResponse("scan led elsewhere")
    val id = target.parameter("id")
    return when {
        target.path.startsWith("/login/") -> loginRequired("scan_redirect")
        target.path.startsWith("/enrol/") -> GateOutcome(OutcomeKind.WRITE_ERROR, errorcode = NOT_ENROLLED)
        target.path == ATTENDANCE_PAGE && id != null && isPlainNumber(id, Int.MAX_VALUE) -> GateOutcome(OutcomeKind.REDIRECTED, data = JsonPrimitive(id))
        else -> badResponse("scan led elsewhere")
    }
}

internal fun resultOfError(code: String?): ScanResult = when (code) {
    ALREADY_CODE -> ScanResult.ALREADY
    WRONG_CODE -> ScanResult.CODE_CHANGED
    CHOOSE_STATUS -> ScanResult.CHOOSE
    NOT_ENROLLED -> ScanResult.NOT_YOURS
    else -> ScanResult.UNSURE
}

/** SIKOLA says it once, on the first page after the code. In another language it only counts as not said. */
private val RECORDED_WORDS = listOf("Your attendance in this session has been recorded", "Kehadiran Anda di sesi ini telah direkam")

internal fun saysRecorded(html: String): Boolean = RECORDED_WORDS.any { html.contains(it, ignoreCase = true) }
