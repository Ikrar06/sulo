package dev.ikrar.sulo.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EntryFlowTest {
    private fun EntryFlow.then(vararg does: (EntryFlow) -> EntryFlow) = does.fold(this) { at, step -> step(at) }

    private val signedIn = EntryFlow(EntryStep.ACCOUNTS).prepare()

    @Test
    fun aNewStudentSeesEveryStepInOrder() {
        val seen = generateSequence(EntryFlow.start(EntryMode.FIRST)) {
            when (it.step) {
                EntryStep.FINISHED -> null
                EntryStep.ACCOUNTS -> it.prepare()
                EntryStep.PREPARING -> it.read(true, 6)
                else -> it.next()
            }
        }.map { it.step }.toList()
        assertEquals(EntryStep.entries.toList(), seen)
    }

    @Test
    fun nobodyGetsPastTheSignInWithoutOne() {
        val at = EntryFlow(EntryStep.ACCOUNTS)
        assertEquals(at, at.next())
        assertEquals(at, at.skip())
        assertEquals(EntryStep.ACCOUNTS, EntryFlow(EntryStep.REMINDED).skip().step)
    }

    @Test
    fun backNeverLeadsToTheSignInAgain() {
        val asked = signedIn.read(true, 6)
        assertEquals(EntryStep.COURSES, asked.step)
        assertNull(asked.back())
        assertNull(signedIn.back())
        assertEquals(EntryStep.COURSES, asked.next().back()?.step)
        assertEquals(EntryStep.YOURS, EntryFlow(EntryStep.ACCOUNTS).back()?.step)
        assertNull(EntryFlow.start(EntryMode.AGAIN).back())
        assertNull(EntryFlow(EntryStep.READY).back())
    }

    @Test
    fun coursesCannotBeSkippedButAreLeftOutWhenThereAreNone() {
        val asked = signedIn.read(true, 6)
        assertEquals(asked, asked.skip())
        val none = signedIn.read(true, 0)
        assertEquals(EntryStep.NICKNAME, none.step)
        assertNull(none.back())
        assertEquals(3, none.asks.size)
    }

    @Test
    fun aFailedReadingWaitsForTheStudent() {
        val failed = signedIn.read(false, 0)
        assertEquals(EntryStep.PREPARING to FirstReading.FAILED, failed.step to failed.reading)
        assertEquals(FirstReading.RUNNING, failed.prepare().reading)
        assertEquals(EntryStep.NICKNAME, failed.withoutData().step)
        assertEquals(signedIn, signedIn.withoutData())
    }

    @Test
    fun anotherAccountIsOnlyAskedWhatIsItsOwn() {
        val end = EntryFlow.start(EntryMode.SWITCHED).read(true, 4).then({ it.next() }, { it.next() })
        assertEquals(EntryStep.FINISHED, end.step)
    }

    @Test
    fun aClosedAppGoesOnWhereItMakesSense() {
        fun at(step: EntryStep?, signedIn: Boolean, courses: Int = 6, mode: EntryMode = EntryMode.FIRST) =
            EntryFlow.resume(step?.let { SavedEntry(it, mode) }, signedIn, courses).run { this.step to this.mode }
        assertEquals(EntryStep.OPENING to EntryMode.FIRST, at(null, false))
        assertEquals(EntryStep.FINISHED to EntryMode.FIRST, at(null, true))
        assertEquals(EntryStep.ACCOUNTS to EntryMode.FIRST, at(EntryStep.REMINDED, false))
        assertEquals(EntryStep.PREPARING to EntryMode.FIRST, at(EntryStep.ACCOUNTS, true))
        assertEquals(EntryStep.PREPARING to EntryMode.FIRST, at(EntryStep.NICKNAME, true, courses = 0))
        assertEquals(EntryStep.LETTERS to EntryMode.FIRST, at(EntryStep.LETTERS, true))
        assertEquals(EntryStep.ACCOUNTS to EntryMode.AGAIN, at(EntryStep.FINISHED, false))
        assertEquals(EntryStep.ACCOUNTS to EntryMode.AGAIN, at(EntryStep.COURSES, false, mode = EntryMode.SWITCHED))
    }
}
