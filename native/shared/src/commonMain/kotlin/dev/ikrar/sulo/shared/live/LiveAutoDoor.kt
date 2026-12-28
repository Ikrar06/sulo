package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.neosia.isNeosiaOn
import dev.ikrar.sulo.core.remote.isAutoSignInAllowed
import dev.ikrar.sulo.core.remote.readRemoteConfig
import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.signin.SignInKind
import dev.ikrar.sulo.core.signin.SignInResult
import dev.ikrar.sulo.core.signin.SignInSite
import dev.ikrar.sulo.core.signin.SignInState
import dev.ikrar.sulo.core.sipakamase.isSipakamaseOn
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.shared.Account
import dev.ikrar.sulo.shared.AutoAccount
import dev.ikrar.sulo.shared.AutoAnswer
import dev.ikrar.sulo.shared.AutoDoor
import dev.ikrar.sulo.shared.AutoStands

/** "Masuk otomatis" with the core behind it. A password is wrapped the moment it comes in. */
internal class LiveAutoDoor(private val core: LiveCore) : AutoDoor {
    override suspend fun accounts(): Map<Account, AutoAccount> {
        val config = readRemoteConfig(core.store)
        val isHere = currentUser(core.store) != null && !core.isAsking() && !core.isWiping()
        val usesNeosia = core.signIn.usesNeosiasAccount()
        return Account.entries.associateWith { account ->
            val site = siteOf(account)
            AutoAccount(
                stands = standsOf(core.signIn.state(site)),
                username = core.signIn.username(site).orEmpty(),
                usesNeosia = account == Account.SIPAKAMASE && usesNeosia,
                isAllowed = isHere && core.signIn.isBuiltFor(site) && isConnected(account) && isAutoSignInAllowed(config, site),
            )
        }
    }

    override suspend fun turnOn(account: Account, username: String, password: String): AutoAnswer =
        answerOf(core.signIn.turnOn(siteOf(account), username, Secret(password)))

    override suspend fun turnOnWithNeosia(): AutoAnswer = answerOf(core.signIn.turnOnWithNeosia())

    /** What borrows NEOSIA's account ends with it. */
    override suspend fun turnOff(account: Account) {
        if (account == Account.NEOSIA && core.signIn.usesNeosiasAccount()) core.signIn.turnOff(SignInSite.SIPAKAMASE)
        core.signIn.turnOff(siteOf(account))
    }

    /** SIKOLA is what everything here hangs on: without it there is no student. */
    private suspend fun isConnected(account: Account): Boolean = when (account) {
        Account.SIKOLA -> true
        Account.NEOSIA -> isNeosiaOn(core.store)
        Account.SIPAKAMASE -> isSipakamaseOn(core.store)
    }

    private fun answerOf(result: SignInResult): AutoAnswer = when (result.kind) {
        SignInKind.SIGNED_IN -> AutoAnswer.ON
        SignInKind.REFUSED -> AutoAnswer.REFUSED
        SignInKind.OTHER_ACCOUNT -> AutoAnswer.OTHER_ACCOUNT
        SignInKind.NOT_REACHED -> AutoAnswer.AWAY
        SignInKind.UNCLEAR, SignInKind.CLOSED -> AutoAnswer.ODD
    }

    private fun standsOf(state: SignInState): AutoStands = when (state) {
        SignInState.OFF -> AutoStands.OFF
        SignInState.ON -> AutoStands.ON
        SignInState.REFUSED -> AutoStands.REFUSED
        SignInState.UNCLEAR -> AutoStands.UNCLEAR
        SignInState.WAITS_FOR_NEOSIA -> AutoStands.WAITS
    }

    private fun siteOf(account: Account): SignInSite = when (account) {
        Account.SIKOLA -> SignInSite.SIKOLA
        Account.NEOSIA -> SignInSite.NEOSIA
        Account.SIPAKAMASE -> SignInSite.SIPAKAMASE
    }
}
