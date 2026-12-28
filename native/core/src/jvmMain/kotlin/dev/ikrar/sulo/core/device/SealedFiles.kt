package dev.ikrar.sulo.core.device

import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.secret.SecretSlot
import dev.ikrar.sulo.core.secret.SecretVault
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The key everything secret is sealed with. On the phone it lives in the Keystore and cannot leave it. */
public interface SealKey {
    /** Null when it is gone for good. Throws when the Keystore only cannot answer now. */
    public fun existing(): SecretKey?

    public fun existingOrNew(): SecretKey
}

private const val TRANSFORMATION = "AES/GCM/NoPadding"
private const val VERSION = "v1"
private const val TAG_BITS = 128
private const val ENDING = ".sealed"

/** The Keystore may not answer just after the phone started. */
private val PAUSES_MS = listOf(150L, 600L)

/**
 * One encrypted file for each secret, in a folder that no backup may include. One per app. What can never be read again
 * is as good as not there: the student signs in again. A Keystore that only fails now throws an IOException, so that it
 * counts as trouble on the way and never as a session that is over.
 */
public class SealedFiles(private val folder: File, private val key: SealKey, private val pause: (Long) -> Unit = Thread::sleep) {
    @Synchronized
    public fun read(name: String): String? {
        val file = fileOf(name)
        if (!file.exists()) return null
        val text = file.readText()
        return patiently { open(name, text) }
    }

    /** Null deletes it. */
    @Synchronized
    public fun write(name: String, value: String?) {
        val file = fileOf(name)
        if (value == null) {
            if (!file.delete() && file.exists()) throw IOException("cannot delete")
            return
        }
        val sealed = patiently { seal(name, value) }
        writeWhole(file) { it.write(sealed.toByteArray()) }
    }

    private fun seal(name: String, value: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key.existingOrNew())
        // Bound to its name, so that one file cannot stand in for another.
        cipher.updateAAD(name.toByteArray())
        val sealed = cipher.doFinal(value.toByteArray())
        return listOf(VERSION, encode(cipher.iv), encode(sealed)).joinToString(":")
    }

    private fun open(name: String, text: String): String? {
        val parts = text.split(':')
        if (parts.size != 3 || parts[0] != VERSION) return null
        val key = key.existing() ?: return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, decode(parts[1])))
            cipher.updateAAD(name.toByteArray())
            String(cipher.doFinal(decode(parts[2])))
        } catch (_: AEADBadTagException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun <T> patiently(task: () -> T): T {
        for (wait in PAUSES_MS) {
            try {
                return task()
            } catch (failure: Exception) {
                if (!isKeystoreTrouble(failure)) throw failure
                pause(wait)
            }
        }
        return try {
            task()
        } catch (failure: Exception) {
            // Only the kind of failure: a message may quote what was being sealed.
            throw if (isKeystoreTrouble(failure)) IOException("keystore: ${failure.javaClass.simpleName}") else failure
        }
    }

    /** Android wraps its Keystore's trouble in either of these. */
    private fun isKeystoreTrouble(failure: Exception) = failure is GeneralSecurityException || failure is java.security.ProviderException

    private fun fileOf(name: String): File {
        require(NAME.matches(name)) { "not a name" }
        return File(folder, name + ENDING)
    }

    private fun encode(bytes: ByteArray) = Base64.getEncoder().encodeToString(bytes)
    private fun decode(text: String): ByteArray = Base64.getDecoder().decode(text)

    private companion object {
        val NAME = Regex("[a-z0-9.-]+")
    }
}

/** The core's secrets among the sealed files. */
public class SealedVault(private val files: SealedFiles) : SecretVault {
    override suspend fun read(slot: SecretSlot): Secret? = withContext(Dispatchers.IO) { files.read(slot.key)?.let(::Secret) }
    override suspend fun write(slot: SecretSlot, secret: Secret): Unit = withContext(Dispatchers.IO) { files.write(slot.key, secret.reveal()) }

    /** Tries all of them before it says that one could not be deleted. */
    override suspend fun remove(slots: List<SecretSlot>): Unit = withContext(Dispatchers.IO) {
        slots.map { slot -> runCatching { files.write(slot.key, null) } }.forEach { it.getOrThrow() }
    }
}

/** The cookies of the three sites among the sealed files. */
public class SealedCookies(private val files: SealedFiles) : CookieVault {
    override fun read(host: String): String? = files.read("cookies-$host")
    override fun write(host: String, cookies: String?): Unit = files.write("cookies-$host", cookies)
}
