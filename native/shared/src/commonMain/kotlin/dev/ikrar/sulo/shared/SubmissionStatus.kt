package dev.ikrar.sulo.shared

/** What SIKOLA says when it is asked again after a send: its status code and the files it holds. */
public data class SubmissionStatus(
    /** The code, never the words beside it: those change with the student's language. */
    val code: String,
    val files: List<PickedFile>,
) {
    public companion object {
        /** Shown on SIKOLA as "Submitted for grading". */
        public const val SUBMITTED: String = "submitted"

        /** "Draft (not submitted)" */
        public const val DRAFT: String = "draft"
    }
}

/**
 * Whether what was just sent has really been handed in; the only way to "Terkumpul". The code alone is not enough: an
 * assignment that was handed in before is still called that when the new files did not arrive. So every one of [sent] has
 * to be there too, under the name SIKOLA gave it and with the same size. Null: SIKOLA could not be asked.
 */
public fun verdictOf(status: SubmissionStatus?, sent: List<PickedFile>): SendAnswer = when {
    status == null -> SendAnswer.CUT_OFF
    !sent.all { it in status.files } -> SendAnswer.NOT_SAVED
    status.code == SubmissionStatus.SUBMITTED -> SendAnswer.SUBMITTED
    status.code == SubmissionStatus.DRAFT -> SendAnswer.DRAFT
    else -> SendAnswer.NOT_SAVED
}
