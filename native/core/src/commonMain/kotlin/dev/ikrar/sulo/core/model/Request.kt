package dev.ikrar.sulo.core.model

import kotlinx.serialization.Serializable

public enum class SessionState { UNKNOWN, OK, EXPIRED, OFFLINE }

@Serializable
public data class SessionInfo(
    val state: SessionState,
    val userId: Long?,
    val checkedAt: Long,
    /** When the session entered EXPIRED (one notification per event); null otherwise. */
    val expiredAt: Long? = null,
)

/** What caused a request to SIKOLA. [key] is the name in the stored per-source count. */
public enum class RequestSource(public val key: String) {
    BACKGROUND("background"),
    STARTUP("startup"),
    IDLE("idle"),
    POPUP("popup"),
    WATCH("watch"),
    MANUAL("manual"),

    /** Handing in an assignment, every request of it: no quota (request/Budget.kt). */
    SUBMIT("submit"),
    ONBOARDING("onboarding"),
    CONNECTION_TEST("connection-test"),
    SESSKEY_FALLBACK("sesskey-fallback"),
    RECORDER("recorder"),
    DEV_PROBE("dev-probe"),
    SESSKEY("sesskey"),
    ATTENDANCE("attendance"),
    ASSIGN("assign"),
    RELOGIN("relogin"),

    /** "Simpan dan masuk" and "Coba lagi" of "Masuk otomatis"; what Sulo does by itself is [RELOGIN]. */
    SIGN_IN("sign-in"),

    /** A file the student tapped. */
    MATERIAL("material"),
}

@Serializable
public data class BudgetState(
    /** Local date, YYYY-MM-DD. The budget starts again when it changes. */
    val date: String,
    val used: Int,
    /** Requests per [RequestSource.key] today. */
    val bySource: Map<String, Int>? = null,
    val withCourseList: Int? = null,
    /** Moodle function calls today, all batches together. */
    val calls: Int? = null,
    /** Send times inside the loop guard's window. */
    val recent: List<Long>? = null,
    /** The loop guard tripped: every request waits until then. */
    val pausedUntil: Long? = null,
)

@Serializable
public data class BackoffState(
    /** Consecutive failures on the hour ladder. */
    val failures: Int,
    val nextAllowedAt: Long,
    /** Consecutive network errors, still on the minute ladder while there are few. */
    val network: Int? = null,
)

/** Why the gate sent nothing. */
public enum class ClientRefusal {
    BUDGET_EXHAUSTED,
    BACKING_OFF,
    SESSION_EXPIRED,
    NO_SESSKEY,

    /** No token of this account is stored. */
    NO_TOKEN,
    DISABLED_REMOTELY,
    UPDATE_REQUIRED,
    NOT_ALLOWLISTED,
    DOMAIN_DENIED,
}
