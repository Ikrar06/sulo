package dev.ikrar.sulo.shared

import kotlinx.coroutines.delay

/** Nothing typed here goes anywhere, and the password is not kept. */
internal class SampleAutoDoor(private val connected: () -> Set<Account>) : AutoDoor {
    private var kept = mapOf<Account, AutoAccount>()

    override suspend fun accounts(): Map<Account, AutoAccount> {
        val here = connected()
        kept = kept.filterKeys { it in here }
        return Account.entries.associateWith { (kept[it] ?: AutoAccount()).copy(isAllowed = it in here) }
    }

    override suspend fun turnOn(account: Account, username: String, password: String): AutoAnswer {
        delay(ANSWERS_AFTER_MS)
        val answer = when (password) {
            "salah" -> AutoAnswer.REFUSED
            "putus" -> AutoAnswer.AWAY
            "aneh" -> AutoAnswer.ODD
            else -> AutoAnswer.ON
        }
        if (answer == AutoAnswer.ON) kept = kept + (account to AutoAccount(AutoStands.ON, username))
        // Taken now and refused the next time, as after the password was changed there.
        if (password == "basi") kept = kept + (account to AutoAccount(AutoStands.REFUSED, username))
        return answer
    }

    override suspend fun turnOnWithNeosia(): AutoAnswer {
        delay(ANSWERS_AFTER_MS)
        val neosia = kept[Account.NEOSIA]?.takeIf { it.stands == AutoStands.ON } ?: return AutoAnswer.ODD
        kept = kept + (Account.SIPAKAMASE to neosia.copy(usesNeosia = true))
        return AutoAnswer.ON
    }

    override suspend fun turnOff(account: Account) {
        val left = kept - account
        kept = if (account == Account.NEOSIA && left[Account.SIPAKAMASE]?.usesNeosia == true) left - Account.SIPAKAMASE else left
    }

    private companion object {
        const val ANSWERS_AFTER_MS = 1_400L
    }
}
