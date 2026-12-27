package dev.ikrar.sulo.core.write

import dev.ikrar.sulo.core.platform.PickedFile

/** The most files in one go: SIKOLA's own usual limit. */
public const val HAND_IN_MAX_FILES: Int = 20

/** A file as SIKOLA holds it. [size] null: SIKOLA does not say. */
public data class StoredFile(val name: String, val size: Long?)

public enum class HandInProblem {
    // The chosen files. Nothing was sent, or nothing past an upload.
    UNREADABLE,
    EMPTY,
    BAD_NAME,

    /** Larger than Sulo sends at all ([SUBMIT_MAX_BYTES]). */
    OVER_SULO,
    TOO_BIG,
    WRONG_TYPE,

    /** No room for even one more file. */
    FULL,
    TOO_MANY,

    /** A file of that name is there already. */
    EXISTS,

    /** The file to replace or remove is not in the submission (any more). */
    GONE,

    // The assignment.
    CLOSED,

    /** Its form asks for more than Sulo knows: SIKOLA's page instead. */
    UNSUPPORTED,

    /** Handed in already, and SIKOLA lets nothing be changed any more. */
    HANDED_IN,

    // How it ended.

    /** The session is over and the token makes no new one: the sign-in page. Nothing was sent. */
    SIGN_IN,

    /** Nothing was handed in: trying again is safe. */
    FAILED,

    /** SIKOLA does not have (all of) it. */
    NOT_SAVED,

    /** Saved, but SIKOLA does not show whether it counts as handed in. */
    UNCONFIRMED,
}

/** A form read for the confirmation; sending goes on with it. */
public data class PreparedForm(
    val form: SubmissionForm,
    /** Null when the page does not list them. */
    val files: List<StoredFile>?,
    internal val statement: String,
)

public data class Preparation(
    /** Null when [problem] stands in the way. */
    val prepared: PreparedForm? = null,
    val problem: HandInProblem? = null,
    /** Whether saving leaves a draft: null while SIKOLA does not show it (nothing was saved there yet). */
    val usesDrafts: Boolean? = null,
    /** What has to be agreed to, in SIKOLA's words, as far as it shows it by now. */
    val statement: String = "",
    /** SIKOLA already graded it: one more file turns its status back to "not graded". */
    val isGraded: Boolean = false,
    val isLate: Boolean = false,
) {
    /** What is handed in is changed or taken back only before the deadline and before a grade (owner's decision, 27 Dec 2026). */
    public val mayChange: Boolean get() = !isGraded && !isLate
}

/** What the user confirmed. */
public data class HandInOrder(
    /** May be empty where a file is removed. */
    val files: List<PickedFile>,
    /** Files of the submission that go, by the name SIKOLA lists: replaced by [files], or removed. */
    val drop: List<String> = emptyList(),
    /** Only a draft was asked for. */
    val keepsDraft: Boolean = false,
    /** The statement the user ticked, word for word; empty when none was shown. */
    val agreed: String = "",
)

public sealed interface HandInStep {
    /** [at] counts from 1. */
    public data class File(val at: Int) : HandInStep
    public data object Saving : HandInStep
    public data object MakingSure : HandInStep
}

public sealed interface HandInAnswer {
    /** SIKOLA's own status says "submitted", and every file sent is in its list. */
    public data object HandedIn : HandInAnswer

    /** All of it is on SIKOLA as a draft. [statement]: to be agreed to first. [elsewhere]: Sulo cannot hand it in. */
    public data class Draft(val statement: String = "", val elsewhere: Boolean = false) : HandInAnswer

    /** [which]: the files it is about, by their places. */
    public data class Problem(val problem: HandInProblem, val which: List<Int> = emptyList()) : HandInAnswer

    /** Nobody saw the end of it. What to look for on SIKOLA: [sent] has to be there, [gone] must not. */
    public data class CutOff(val sent: List<StoredFile> = emptyList(), val gone: List<String> = emptyList()) : HandInAnswer
}

public enum class WithdrawAnswer {
    WITHDRAWN,

    /** It may be a group's, or one of several attempts. */
    GROUP,
    GRADED,

    /** SIKOLA does not offer it (any more), or it is past the deadline. */
    CLOSED,

    /** The session is over and the token makes no new one. Nothing was sent. */
    SIGN_IN,

    /** It is still handed in, as far as anyone knows. */
    FAILED,

    /** Nobody saw the end of it. */
    CUT_OFF,
}
