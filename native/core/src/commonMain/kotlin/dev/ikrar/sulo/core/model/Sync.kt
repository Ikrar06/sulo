package dev.ikrar.sulo.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

public enum class SyncTrigger(public val source: RequestSource) {
    BACKGROUND(RequestSource.BACKGROUND),
    STARTUP(RequestSource.STARTUP),
    IDLE(RequestSource.IDLE),

    /** "Perbarui", and opening the app with old data: a whole sync. */
    MANUAL(RequestSource.MANUAL),
    ONBOARDING(RequestSource.ONBOARDING),

    /** A new session key came in. Only looks which account it is while another one waits for an answer. */
    SESSKEY(RequestSource.SESSKEY),
    RELOGIN(RequestSource.RELOGIN),

    /** The browser's periodic light check. */
    WATCH(RequestSource.WATCH),

    /** The light check when the app is opened. */
    POPUP(RequestSource.POPUP),
}

@Serializable
public enum class SyncResult {
    @SerialName("ok") OK,

    /** Nothing was sent; [SyncOutcome.reason] says why. */
    @SerialName("skipped") SKIPPED,

    /** Another account is signed in to SIKOLA. Its data was not written. */
    @SerialName("account_mismatch") ACCOUNT_MISMATCH,

    /** The earlier account is back; the next sync is an ordinary one. */
    @SerialName("account_restored") ACCOUNT_RESTORED,
    @SerialName("session_expired") SESSION_EXPIRED,
    @SerialName("invalid_sesskey") INVALID_SESSKEY,
    @SerialName("offline") OFFLINE,
    @SerialName("server_error") SERVER_ERROR,

    /** An answer had another shape. What was read before stays. */
    @SerialName("parser_broken") PARSER_BROKEN,

    /** SIKOLA wants something done there first: a policy to accept, a profile to fill in, a password to change. */
    @SerialName("sikola_action_needed") SIKOLA_ACTION_NEEDED,
}

/** Why a sync sent nothing. The first ones are the gate's own refusals. */
@Serializable
public enum class SkipReason {
    BUDGET_EXHAUSTED, BACKING_OFF, SESSION_EXPIRED, NO_SESSKEY, DISABLED_REMOTELY, UPDATE_REQUIRED, NOT_ALLOWLISTED, DOMAIN_DENIED,
    QUIET_HOURS, IDLE,

    /** The data is still new: "Sudah terbaru". */
    FRESH,

    /** Another sync runs in another process. */
    BUSY,
    ACCOUNT_MISMATCH, NOT_NEEDED,

    /** Light checks stop here, so the rest of the day's requests are for what the user does. */
    WATCH_STOPPED,
}

/** How a sync ended. Only the fields that belong to [status] are set. */
@Serializable
public data class SyncOutcome(
    val status: SyncResult,
    val at: Long? = null,
    val tasks: Int? = null,
    val courseListFetched: Boolean? = null,
    val reason: SkipReason? = null,
    /** ACCOUNT_MISMATCH: the account now signed in. */
    val userId: Long? = null,
    /** PARSER_BROKEN: function names and codes. */
    val where: String? = null,
    val code: String? = null,
)

/** The last try, kept apart from the accounts: who is signed in is not known before the first success. */
@Serializable
public data class SyncStatus(val lastAttemptAt: Long?, val lastOutcome: SyncOutcome?)

@Serializable
public data class SyncMeta(val lastSyncAt: Long?, val lastCourseListAt: Long?)

@Serializable
public data class OnboardingState(
    val completedAt: Long?,
    /** Courses in progress when the user last confirmed their list. */
    val confirmedInProgress: List<Long>,
    /** Courses in progress that came after: the app offers to look again. */
    val reviewSuggested: List<Long>,
    val skippedSteps: List<String>? = null,
)

/** The reads of one course's grade report. */
@Serializable
public data class GradeRead(
    val fetchedAt: Long?,
    val requestAt: Long,
    /** The report is not one Sulo knows: this course's tasks read their own pages instead. */
    val unreadable: Boolean? = null,
)

/** When grades were last read without a tap. */
@Serializable
public data class GradeSweepNote(val at: Long?)
