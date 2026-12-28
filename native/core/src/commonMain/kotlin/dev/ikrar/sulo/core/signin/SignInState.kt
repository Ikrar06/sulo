package dev.ikrar.sulo.core.signin

import dev.ikrar.sulo.core.json.asBoolean
import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.json.parseJson
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.secret.SecretKeeper
import dev.ikrar.sulo.core.secret.SecretSlot
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// "Masuk otomatis" (owner's decision, 25 Dec 2026): off until the student switches it on, for each site by itself.

public enum class SignInSite(
    /** Its name in the notes and in the remote config. */
    public val id: String,
    internal val slot: SecretSlot,
) {
    NEOSIA("neosia", SecretSlot.NEOSIA_ACCOUNT),
    SIPAKAMASE("sipakamase", SecretSlot.SIPAKAMASE_ACCOUNT),
    SIKOLA("sikola", SecretSlot.SIKOLA_ACCOUNT),
}

public enum class SignInState {
    OFF,
    ON,

    /** The site refused the password. It was deleted, and the student has to type it again. */
    REFUSED,

    /** The site answered something Sulo does not know. The password stays, but only a tap tries again. */
    UNCLEAR,

    /** SIPAKAMASE uses NEOSIA's account, which has no password now. */
    WAITS_FOR_NEOSIA,
}

/** What the vault keeps for a site. Without a password it only remembers the name, to fill it in again. */
internal class StoredAccount(val username: String, val password: Secret?, /** SIPAKAMASE only: whatever NEOSIA's entry says. */ val isNeosias: Boolean = false) {
    fun packed(): Secret = Secret(
        JsonObject(
            buildMap {
                put("name", JsonPrimitive(username))
                password?.let { put("password", JsonPrimitive(it.reveal())) }
                if (isNeosias) put("neosia", JsonPrimitive(true))
            },
        ).toString(),
    )

    companion object {
        val NEOSIAS = StoredAccount("", null, isNeosias = true)

        fun unpack(entry: Secret?): StoredAccount? {
            val fields = entry?.let { parseJson(it.reveal()) }.asObject() ?: return null
            val name = fields["name"].asText() ?: return null
            return StoredAccount(name, fields["password"].asText()?.let(::Secret), fields["neosia"].asBoolean() == true)
        }
    }
}

internal const val SIGN_IN_NOTES_KEY = "global:signIn"

/** What may be known outside the vault: times and counts, never a name. */
@Serializable
internal data class SignInNote(
    val signedInAt: Long? = null,
    val isUnclear: Boolean = false,
    /** Until then Sulo does not sign in by itself. */
    val retryAt: Long? = null,
    /** NEOSIA: its data stayed closed right after a sign-in, so nothing is read until [retryAt] either. */
    val isDataClosed: Boolean = false,
    /** The local day of [count], the sign-ins Sulo did by itself. */
    val day: String = "",
    val count: Int = 0,
) {
    fun isWaiting(now: Long): Boolean = retryAt != null && now < retryAt
    fun countOn(today: String): Int = if (day == today) count else 0
}

internal suspend fun readSignInNote(store: KeyValueStore, site: SignInSite): SignInNote =
    store.readJson<Map<String, SignInNote>>(SIGN_IN_NOTES_KEY)?.get(site.id) ?: SignInNote()

internal suspend fun changeSignInNote(store: KeyValueStore, site: SignInSite, change: (SignInNote) -> SignInNote) {
    val all = store.readJson<Map<String, SignInNote>>(SIGN_IN_NOTES_KEY).orEmpty()
    store.writeJson(SIGN_IN_NOTES_KEY, all + (site.id to change(all[site.id] ?: SignInNote())))
}

internal suspend fun storedAccount(secrets: SecretKeeper, site: SignInSite): StoredAccount? = StoredAccount.unpack(secrets.read(site.slot))

/** The vault decides, so a vault that was emptied for any reason means OFF. */
internal suspend fun readSignInState(secrets: SecretKeeper, store: KeyValueStore, site: SignInSite): SignInState {
    val account = storedAccount(secrets, site) ?: return SignInState.OFF
    val hasPassword = if (account.isNeosias) storedAccount(secrets, SignInSite.NEOSIA)?.password != null else account.password != null
    return when {
        !hasPassword && account.isNeosias -> SignInState.WAITS_FOR_NEOSIA
        !hasPassword -> SignInState.REFUSED
        readSignInNote(store, site).isUnclear -> SignInState.UNCLEAR
        else -> SignInState.ON
    }
}

/** Deletes what "Masuk otomatis" keeps for [site]. SIPAKAMASE goes with NEOSIA when it uses that account. */
internal suspend fun forgetSignIn(secrets: SecretKeeper, site: SignInSite) {
    val isShared = site == SignInSite.NEOSIA && storedAccount(secrets, SignInSite.SIPAKAMASE)?.isNeosias == true
    secrets.forget(
        listOfNotNull(site.slot, SecretSlot.NEOSIA_TOKEN.takeIf { site == SignInSite.NEOSIA }, SecretSlot.SIPAKAMASE_ACCOUNT.takeIf { isShared }),
    )
}
