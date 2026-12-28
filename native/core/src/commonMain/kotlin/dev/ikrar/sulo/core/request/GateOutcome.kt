package dev.ikrar.sulo.core.request

import dev.ikrar.sulo.core.model.ClientRefusal
import kotlinx.serialization.json.JsonElement

public enum class OutcomeKind(public val key: String) {
    OK("ok"),

    /** Nothing was sent; [GateOutcome.refusal] says why. */
    REFUSED("refused"),

    /** The session is over. */
    LOGIN_REQUIRED("login_required"),

    /** SIKOLA asked to sign in once, but not when asked again: a passing failure, the session stays. */
    SESSION_UNCONFIRMED("session_unconfirmed"),
    INVALID_SESSKEY("invalid_sesskey"),
    NETWORK_ERROR("network_error"),
    TIMEOUT("timeout"),
    HTTP_ERROR("http_error"),
    BAD_RESPONSE("bad_response"),

    // The token only.

    /** The token is over for sure and is gone from the vault. */
    TOKEN_ENDED("token_ended"),

    /** SIKOLA refused the token once, but not when asked again. It stays. */
    TOKEN_UNCONFIRMED("token_unconfirmed"),

    /** SIKOLA keeps refusing every token: its app service is off. The token stays, because it works again later. */
    SERVICE_OFF("service_off"),

    // Writes only.

    /** Another account is signed in to SIKOLA, or one waits for the user's answer: nothing was written. */
    ACCOUNT_MISMATCH("account_mismatch"),

    /** SIKOLA refused the write with [GateOutcome.errorcode]; nothing changed. */
    WRITE_ERROR("write_error"),

    /** One of the assignment's own pages. */
    PAGE("page"),

    /** The answer of the file manager. */
    JSON("json"),

    /** SIKOLA moved on after the save. Whether the file is there is seen by reading the form again. */
    REDIRECTED("redirected"),

    /** SIKOLA showed the form again: it was not saved. */
    FORM_AGAIN("form_again"),

    /** The picked file could not be opened: nothing was sent. */
    FILE_UNREADABLE("file_unreadable"),

    // Downloads only.
    STOPPED("stopped"),
    FILE_NOT_KEPT("file_not_kept"),
}

/** The answer to one call of a batch: its data, or Moodle's error code. */
public class CallResult internal constructor(internal val data: JsonElement?, public val errorcode: String?) {
    public val isOk: Boolean get() = errorcode == null
}

/** How a request ended. Only the fields that belong to [kind] are set. */
public class GateOutcome internal constructor(
    public val kind: OutcomeKind,
    /** OK for a batch: one result per call, in order. */
    public val results: List<CallResult> = emptyList(),
    /** OK for a page, and PAGE. */
    public val html: String? = null,
    public val refusal: ClientRefusal? = null,
    /** HTTP_ERROR. */
    public val status: Int? = null,
    /** Which answers led here, in codes only; never anything SIKOLA said about the user. */
    public val detail: String? = null,
    /** OK for a write, and JSON. */
    internal val data: JsonElement? = null,
    public val errorcode: String? = null,
    /** OK for a batch with the token: SIKOLA's own time when it answered. The phone's clock may be wrong. */
    internal val servedAt: Long? = null,
) {
    /** One line for the technical log. */
    internal val logLine: String
        get() = when {
            errorcode != null -> "${kind.key} $errorcode"
            refusal != null -> "${kind.key}:$refusal"
            status != null && status in 100..599 -> "${kind.key} $status"
            else -> kind.key
        }
}

internal fun refused(reason: ClientRefusal) = GateOutcome(OutcomeKind.REFUSED, refusal = reason)
internal fun loginRequired(why: String) = GateOutcome(OutcomeKind.LOGIN_REQUIRED, detail = why)
internal fun badResponse(detail: String) = GateOutcome(OutcomeKind.BAD_RESPONSE, detail = detail)
internal fun httpError(status: Int) = GateOutcome(OutcomeKind.HTTP_ERROR, status = status)
