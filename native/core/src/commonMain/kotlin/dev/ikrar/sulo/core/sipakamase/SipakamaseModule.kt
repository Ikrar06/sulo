package dev.ikrar.sulo.core.sipakamase

import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.radar.dropNews
import dev.ikrar.sulo.core.secret.SecretKeeper
import dev.ikrar.sulo.core.signin.SignInSite
import dev.ikrar.sulo.core.signin.forgetSignIn
import dev.ikrar.sulo.core.prefs.MkpkLoad
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.time.Clock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

internal const val SIPAKAMASE_MODULE_KEY = "global:sipakamase"
private const val INVITE_KEY = "global:sipakamaseInvite"
private const val INVITE_PAUSE_SEC = 30 * 86_400L

@Serializable
private data class ModuleState(val enabled: Boolean, val changedAt: Long?)

/** Off until the student agreed and connected SIPAKAMASE. */
public suspend fun isSipakamaseOn(store: KeyValueStore): Boolean = store.readJson<ModuleState>(SIPAKAMASE_MODULE_KEY)?.enabled == true

public class SipakamaseModule(private val store: KeyValueStore, private val clock: Clock, private val turn: StoreTurn) {
    /** After the consent, before the sign-in screen opens. */
    public suspend fun connect(): Unit = turn.run {
        val now = clock.nowSeconds()
        store.writeJson(SIPAKAMASE_MODULE_KEY, ModuleState(enabled = true, changedAt = now))
        writeConnection(store, Connection(ConnectionState.NEEDS_LOGIN, now, ConnectionEvent.CONNECT))
    }

    /** "Putuskan", and a new SIKOLA account. Deletes everything, the password too; the app forgets the cookie itself. */
    public suspend fun disconnect(secrets: SecretKeeper) {
        try {
            forgetSignIn(secrets, SignInSite.SIPAKAMASE)
        } finally {
            forgetData()
        }
    }

    private suspend fun forgetData(): Unit = turn.run {
        val keys = store.keys(SIPAKAMASE_DATA_PREFIX)
        if (keys.isNotEmpty()) store.remove(keys)
        dropNews(store, SIPAKAMASE_NEWS)
        store.writeJson(SIPAKAMASE_MODULE_KEY, ModuleState(enabled = false, changedAt = clock.nowSeconds()))
    }
}

@Serializable
private data class InviteState(@SerialName("dismissedAt") val at: Long?)

public suspend fun readSipakamaseInvite(store: KeyValueStore): Long? = store.readJson<InviteState>(INVITE_KEY)?.at

/** "Nanti saja" */
public suspend fun dismissSipakamaseInvite(store: KeyValueStore, now: Long): Unit = store.writeJson(INVITE_KEY, InviteState(now))

/** The card shows NEOSIA's numbers, so it needs NEOSIA. */
public fun showsMkpkCard(isNeosiaOn: Boolean, hasMkpk: Boolean, load: MkpkLoad?): Boolean = isNeosiaOn && hasMkpk && load != MkpkLoad.NONE

/** Only where the MKPK card shows, and after NEOSIA's own checklist is done, never beside it. */
public fun showsSipakamaseInvite(isOn: Boolean, showsCard: Boolean, isNeosiaReady: Boolean, dismissedAt: Long?, now: Long): Boolean =
    !isOn && showsCard && isNeosiaReady && (dismissedAt == null || now - dismissedAt >= INVITE_PAUSE_SEC)
