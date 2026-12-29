package dev.ikrar.sulo.core.device

import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.secret.SecretSlot
import dev.ikrar.sulo.core.secret.SecretVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Texts that only this device can read, by name. What can never be read again is null; trouble that may pass throws, so
 * that it never counts as a session that is over.
 */
public interface SealedTexts {
    public fun read(name: String): String?

    /** Null deletes it. */
    public fun write(name: String, value: String?)
}

/** The core's secrets among the sealed files. */
public class SealedVault(private val files: SealedTexts) : SecretVault {
    override suspend fun read(slot: SecretSlot): Secret? = withContext(Dispatchers.Default) { files.read(slot.key)?.let(::Secret) }
    override suspend fun write(slot: SecretSlot, secret: Secret): Unit = withContext(Dispatchers.Default) { files.write(slot.key, secret.reveal()) }

    /** Tries all of them before it says that one could not be deleted. */
    override suspend fun remove(slots: List<SecretSlot>): Unit = withContext(Dispatchers.Default) {
        slots.map { slot -> runCatching { files.write(slot.key, null) } }.forEach { it.getOrThrow() }
    }
}

/** The cookies of the three sites among the sealed files. */
public class SealedCookies(private val files: SealedTexts) : CookieVault {
    override fun read(host: String): String? = files.read("cookies-$host")
    override fun write(host: String, cookies: String?): Unit = files.write("cookies-$host", cookies)
}
