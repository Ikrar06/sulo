package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.write.HandInAnswer
import dev.ikrar.sulo.core.write.HandInProblem
import dev.ikrar.sulo.core.write.Preparation
import dev.ikrar.sulo.shared.FormAnswer
import dev.ikrar.sulo.shared.SendAnswer
import dev.ikrar.sulo.shared.SendResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LiveSubmissionTest {
    @Test
    fun onlySikolasOwnYesIsHandedIn() {
        assertEquals(SendAnswer.SUBMITTED, sendResultOf(HandInAnswer.HandedIn).answer)
        val others = listOf(HandInAnswer.Draft(), HandInAnswer.Draft(elsewhere = true), HandInAnswer.CutOff()) + HandInProblem.entries.map { HandInAnswer.Problem(it) }
        assertTrue(others.none { sendResultOf(it).answer == SendAnswer.SUBMITTED })
    }

    @Test
    fun whatItIsAboutComesAlong() {
        assertEquals(SendResult(SendAnswer.EXISTS, setOf(1)), sendResultOf(HandInAnswer.Problem(HandInProblem.EXISTS, listOf(1))))
        assertEquals("Karyaku.", sendResultOf(HandInAnswer.Draft("Karyaku.")).statement)
        assertEquals(FormAnswer.SignIn, formAnswerOf(Preparation(problem = HandInProblem.SIGN_IN)))
        assertEquals(FormAnswer.Failed, formAnswerOf(Preparation(problem = HandInProblem.FAILED)))
    }
}
