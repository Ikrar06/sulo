package dev.ikrar.sulo.core.secret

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

/** Disconnecting, another account, signing out and "Hapus semua data" all end here. */
public suspend fun forgetSecrets(vault: SecretVault): Unit = vault.remove(SecretSlot.entries)
