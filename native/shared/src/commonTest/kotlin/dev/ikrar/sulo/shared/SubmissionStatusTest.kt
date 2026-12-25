package dev.ikrar.sulo.shared

import kotlin.test.Test
import kotlin.test.assertEquals

class SubmissionStatusTest {
    private val old = PickedFile("lama.pdf", 10)
    private val new = PickedFile("baru.pdf", 20)
    private fun verdict(code: String, vararg there: PickedFile) = verdictOf(SubmissionStatus(code, there.toList()), listOf(new))

    @Test
    fun onlySubmittedWithEveryFileCounts() {
        assertEquals(SendAnswer.SUBMITTED, verdict("submitted", old, new))
        assertEquals(SendAnswer.DRAFT, verdict("draft", old, new))
    }

    @Test
    fun handedInBeforeIsNotEnough() {
        assertEquals(SendAnswer.NOT_SAVED, verdict("submitted", old))
        assertEquals(SendAnswer.NOT_SAVED, verdict("submitted", new.copy(bytes = 7)))
    }

    @Test
    fun anythingElseIsNeverArrived() {
        listOf("new", "reopened", "", "Submitted for grading").forEach { assertEquals(SendAnswer.NOT_SAVED, verdict(it, new), it) }
        assertEquals(SendAnswer.CUT_OFF, verdictOf(null, listOf(new)))
    }

    @Test
    fun finishingADraftGoesByTheCode() {
        assertEquals(SendAnswer.SUBMITTED, verdictOf(SubmissionStatus("submitted", listOf(old)), emptyList()))
        assertEquals(SendAnswer.DRAFT, verdictOf(SubmissionStatus("draft", listOf(old)), emptyList()))
    }
}
