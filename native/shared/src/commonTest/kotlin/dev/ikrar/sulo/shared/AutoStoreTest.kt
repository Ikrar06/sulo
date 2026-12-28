package dev.ikrar.sulo.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val SECRET = "JEBAKAN-sandi"

@OptIn(ExperimentalCoroutinesApi::class)
class AutoStoreTest {
    private class Door : AutoDoor {
        var kept = Account.entries.associateWith { AutoAccount() }
        var answer: CompletableDeferred<AutoAnswer>? = null
        var next = AutoAnswer.ON
        val asked = mutableListOf<String>()
        var failsToErase = emptySet<Account>()

        override suspend fun accounts() = kept

        override suspend fun turnOn(account: Account, username: String, password: String): AutoAnswer {
            asked += "$account $username ${password == SECRET}"
            val said = answer?.await() ?: next
            if (said == AutoAnswer.ON) kept = kept + (account to AutoAccount(AutoStands.ON, username))
            if (said == AutoAnswer.REFUSED && kept.getValue(account).stands != AutoStands.OFF) kept = kept + (account to AutoAccount(AutoStands.REFUSED, username))
            return said
        }

        override suspend fun turnOnWithNeosia(): AutoAnswer {
            asked += "with NEOSIA"
            if (next == AutoAnswer.ON) kept = kept + (Account.SIPAKAMASE to AutoAccount(AutoStands.ON, "ikrar", usesNeosia = true))
            return next
        }

        override suspend fun turnOff(account: Account) {
            if (account in failsToErase) error("locked")
            asked += "off $account"
            kept = kept + (account to AutoAccount())
        }
    }

    private val door = Door()
    private val told = mutableListOf<Account>()

    private fun TestScope.store(): AutoStore = AutoStore(door, backgroundScope) { told += it }.also {
        it.look()
        runCurrent()
    }

    private fun TestScope.formOf(account: Account): AutoStore = store().also { it.open(account) }

    @Test
    fun theOfferLeadsToTheFormAndOnlyThenIsAnythingSent() = runTest {
        val store = store()
        var isDone = false
        store.offer { isDone = true }
        assertEquals(AutoStep.OFFER, store.current().step)
        store.open(Account.NEOSIA)
        assertEquals(AutoStep.FORM, store.current().step)
        assertTrue(door.asked.isEmpty())
        store.save(" ikrar ", SECRET)
        assertEquals(AutoStep.TRYING, store.current().step)
        runCurrent()
        assertEquals(listOf("NEOSIA ikrar true"), door.asked)
        assertEquals(AutoStep.ON, store.current().step)
        assertEquals(listOf(Account.NEOSIA), told)
        assertTrue(store.current().row(Account.NEOSIA).on)
        assertEquals("Sebagai ikrar", store.current().row(Account.NEOSIA).line)
        assertFalse(isDone)
        store.close()
        assertTrue(isDone)
    }

    @Test
    fun laterLeavesEverythingOff() = runTest {
        val store = store()
        var isDone = false
        store.offer { isDone = true }
        store.close()
        runCurrent()
        assertTrue(isDone && door.asked.isEmpty())
        assertFalse(store.current().row(Account.NEOSIA).on)
    }

    @Test
    fun switchedOffFromAfarNothingIsOffered() = runTest {
        door.kept = Account.entries.associateWith { AutoAccount(isAllowed = false) }
        val store = store()
        var isDone = false
        store.offer { isDone = true }
        store.open(Account.NEOSIA)
        assertTrue(isDone)
        assertEquals(AutoStep.NONE, store.current().step)
        assertFalse(store.current().isThere)
        assertFalse(store.signInAgain(Account.SIKOLA))
    }

    @Test
    fun switchedOffFromAfarWhatIsKeptCanStillBeDeleted() = runTest {
        door.kept = Account.entries.associateWith { AutoAccount(isAllowed = false) } +
            (Account.SIKOLA to AutoAccount(AutoStands.UNCLEAR, "ikrar", isAllowed = false))
        val store = store()
        assertTrue(store.current().isThere)
        assertEquals(listOf(Account.SIKOLA), store.current().rows.filter { it.isShown }.map { it.account })
        assertFalse(store.current().row(Account.SIKOLA).canChange)
        store.open(Account.SIKOLA)
        assertEquals(AutoStep.NONE, store.current().step)
        store.turnOff(Account.SIKOLA)
        runCurrent()
        assertEquals(AutoStands.OFF, store.current().row(Account.SIKOLA).stands)
    }

    @Test
    fun signingOutLeavesNothingTypedOrTried() = runTest {
        door.answer = CompletableDeferred()
        val store = store()
        var isNext = false
        store.offer { isNext = true }
        store.open(Account.NEOSIA)
        store.save("ikrar", SECRET)
        runCurrent()
        assertEquals(AutoStep.TRYING, store.current().step)
        store.forget()
        door.answer?.complete(AutoAnswer.ON)
        runCurrent()
        val now = store.current()
        assertEquals(AutoStep.NONE, now.step)
        assertEquals("", now.username)
        assertFalse(isNext || now.isThere)
        assertTrue(told.isEmpty())
        store.again()
        runCurrent()
        assertEquals(1, door.asked.size)
    }

    @Test
    fun aRefusalKeepsTheNameAndTheSwitchStaysOff() = runTest {
        door.next = AutoAnswer.REFUSED
        val store = formOf(Account.NEOSIA)
        store.save("ikrar", SECRET)
        runCurrent()
        val now = store.current()
        assertEquals(AutoStep.FORM, now.step)
        assertEquals(AutoProblem.REFUSED, now.problem)
        assertEquals("ikrar", now.username)
        assertFalse(now.row(Account.NEOSIA).on)
        assertTrue(told.isEmpty())
    }

    @Test
    fun aLostLineIsTriedAgainWithoutTyping() = runTest {
        door.next = AutoAnswer.AWAY
        val store = formOf(Account.SIKOLA)
        store.save("ikrar", SECRET)
        runCurrent()
        assertEquals(AutoStep.AWAY, store.current().step)
        door.next = AutoAnswer.ON
        store.again()
        runCurrent()
        assertEquals(AutoStep.ON, store.current().step)
        assertEquals(listOf("SIKOLA ikrar true", "SIKOLA ikrar true"), door.asked)
    }

    @Test
    fun afterLaterThePasswordIsGone() = runTest {
        door.next = AutoAnswer.AWAY
        val store = formOf(Account.SIKOLA)
        store.save("ikrar", SECRET)
        runCurrent()
        store.close()
        store.again()
        runCurrent()
        assertEquals(1, door.asked.size)
        assertEquals(AutoStep.NONE, store.current().step)
    }

    @Test
    fun cancelledWhileTryingItIsOffWhateverTheSiteSays() = runTest {
        val answer = CompletableDeferred<AutoAnswer>()
        door.answer = answer
        val store = formOf(Account.NEOSIA)
        store.save("ikrar", SECRET)
        runCurrent()
        store.close()
        answer.complete(AutoAnswer.ON)
        runCurrent()
        assertEquals(AutoStep.NONE, store.current().step)
        assertFalse(store.current().row(Account.NEOSIA).on)
        assertTrue(told.isEmpty())
    }

    @Test
    fun aSecondTryAfterCancellingIsNotUndone() = runTest {
        val first = CompletableDeferred<AutoAnswer>()
        door.answer = first
        val store = formOf(Account.NEOSIA)
        store.save("lama", SECRET)
        runCurrent()
        store.close()
        store.open(Account.NEOSIA)
        store.save("baru", SECRET)
        runCurrent()
        door.answer = null
        first.complete(AutoAnswer.ON)
        runCurrent()
        assertEquals(AutoStep.ON, store.current().step)
        assertEquals("Sebagai baru", store.current().row(Account.NEOSIA).line)
    }

    @Test
    fun sipakamaseAsksWhoseAccountOnlyWhenNeosiaHasOne() = runTest {
        assertEquals(AutoStep.FORM, formOf(Account.SIPAKAMASE).current().step)
        door.kept = door.kept + (Account.NEOSIA to AutoAccount(AutoStands.ON, "ikrar"))
        val store = formOf(Account.SIPAKAMASE)
        assertEquals(AutoStep.WHICH, store.current().step)
        store.which(withNeosia = true)
        runCurrent()
        assertEquals(listOf("with NEOSIA"), door.asked)
        assertEquals("Pakai akun NEOSIA", store.current().row(Account.SIPAKAMASE).line)
        assertTrue(store.current().takesSipakamase)
    }

    @Test
    fun neosiasAccountRefusedThereAsksForItsOwn() = runTest {
        door.kept = door.kept + (Account.NEOSIA to AutoAccount(AutoStands.ON, "ikrar"))
        door.next = AutoAnswer.REFUSED
        val store = formOf(Account.SIPAKAMASE)
        store.which(withNeosia = true)
        runCurrent()
        val now = store.current()
        assertEquals(AutoStep.FORM, now.step)
        assertTrue(now.neosiaRefused)
        assertEquals(AutoProblem.NONE, now.problem)
        assertTrue(now.row(Account.NEOSIA).on)
    }

    @Test
    fun onePasswordThatStaysDoesNotKeepTheOthers() = runTest {
        door.kept = Account.entries.associateWith { AutoAccount(AutoStands.ON, "ikrar") }
        door.failsToErase = setOf(Account.SIPAKAMASE)
        val store = store()
        store.turnOffAll()
        runCurrent()
        val now = store.current()
        assertEquals(listOf(Account.SIPAKAMASE), now.rows.filter { it.on }.map { it.account })
        assertEquals(AutoTexts.NOT_ERASED, now.notice)
    }

    @Test
    fun thePasswordIsNeverInTheState() = runTest {
        door.next = AutoAnswer.AWAY
        val store = formOf(Account.NEOSIA)
        store.save("ikrar", SECRET)
        assertFalse(SECRET in store.current().toString())
        runCurrent()
        assertFalse(SECRET in store.current().toString())
    }
}
