package dev.ikrar.sulo.core.secret

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What the vault holds, one entry per site. */
public enum class SecretSlot(public val key: String) {
    /** The token of SIKOLA's app service with its private token and the account they belong to. */
    SIKOLA_TOKEN("sikola-token"),
}

/**
 * Keystore on Android, Keychain on iPhone: encrypted, for this device only, never in a backup. The core asks right
 * before it uses a secret and keeps none itself. An entry that can no longer be decrypted is null.
 */
public interface SecretVault {
    public suspend fun read(slot: SecretSlot): Secret?
    public suspend fun write(slot: SecretSlot, secret: Secret)
    public suspend fun remove(slots: List<SecretSlot>)
}

/** Random bytes for what must not be guessed. The platform's cryptographic source, never kotlin.random. */
public fun interface SecureRandomSource {
    public fun bytes(count: Int): ByteArray
}

/**
 * The only one that changes the vault; one per app. Deleting starts a new generation, and whatever was begun in an
 * earlier one can no longer store anything: an answer that arrives after "Hapus semua data" brings nothing back.
 */
public class SecretKeeper(private val vault: SecretVault) {
    private val turn = Mutex()
    private var generation = 0L
    private var closings = 0

    internal suspend fun generation(): Long = turn.withLock { generation }

    /** A vault that cannot be opened is one without secrets: the user signs in again. */
    internal suspend fun read(slot: SecretSlot): Secret? = try {
        vault.read(slot)
    } catch (_: Exception) {
        null
    }

    /** Runs [task] only if nothing was deleted since [since] and nothing is being deleted, and holds a deletion back until it is done. Null: not run. */
    internal suspend fun <T : Any> ifKept(since: Long, task: suspend (SecretVault) -> T): T? =
        turn.withLock { if (closings == 0 && generation == since) task(vault) else null }

    /**
     * Another account, signing out and "Hapus semua data" all end here. The secrets go first, then [task] deletes the
     * rest. Until that is done nothing can be stored, and what was begun meanwhile can store nothing afterwards either.
     */
    public suspend fun <T> forgetAll(task: suspend () -> T): T {
        turn.withLock { closings += 1 }
        try {
            try {
                clear()
            } catch (failure: Throwable) {
                // The rest is deleted all the same; the failure is still told.
                try {
                    task()
                } catch (also: Throwable) {
                    failure.addSuppressed(also)
                }
                throw failure
            }
            return task()
        } finally {
            withContext(NonCancellable) {
                try {
                    clear()
                } finally {
                    turn.withLock { closings -= 1 }
                }
            }
        }
    }

    private suspend fun clear(): Unit = turn.withLock {
        generation += 1
        vault.remove(SecretSlot.entries)
    }
}
