package dev.ikrar.sulo.shared.live

import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import dev.ikrar.sulo.core.platform.FileShelf
import dev.ikrar.sulo.core.platform.HttpClient
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.secret.SecretVault
import dev.ikrar.sulo.core.secret.SecureRandomSource
import dev.ikrar.sulo.core.signin.NeosiaClient
import dev.ikrar.sulo.core.time.Clock

/** The web sessions of the three sites as this phone keeps them: encrypted, and never told to anything but the network. */
internal interface SiteSessions {
    suspend fun sesskey(): String?
    suspend fun keepSesskey(sesskey: Secret)

    /** SIKOLA's cookies and the key that belongs to them. */
    suspend fun forgetSikola()

    /** NEOSIA keeps its session in the web view alone. */
    suspend fun forgetNeosia()
    suspend fun forgetSipakamase()

    /** All three. */
    suspend fun forgetAll()
}

/** What Android and iPhone each bring along. */
internal class PhoneParts(
    val http: HttpClient,
    val store: KeyValueStore,
    val vault: SecretVault,
    val files: FileShelf,
    val sessions: SiteSessions,
    val clock: Clock,
    val random: SecureRandomSource,
    /** The academic calendar this version was built with. */
    val calendar: String,
    val neosia: NeosiaClient,
    val versionCode: Int,
    /** The address of a practice server, in an app built to try things out. */
    val practiceSite: String? = null,
    /** Its pages may be wide: then a tablet's skies are fetched as well. */
    val isTablet: Boolean = false,
    /** Where long thinking goes on, away from the screen. */
    val thinking: CoroutineContext = EmptyCoroutineContext,
)
