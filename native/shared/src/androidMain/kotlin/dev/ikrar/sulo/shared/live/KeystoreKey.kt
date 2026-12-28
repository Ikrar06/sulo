package dev.ikrar.sulo.shared.live

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import dev.ikrar.sulo.core.device.SealKey
import java.security.KeyStore
import java.security.UnrecoverableKeyException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

private const val KEYSTORE = "AndroidKeyStore"
private const val KEY_BITS = 256

/** A key made in the phone's Keystore, which never leaves it and is not part of any backup. */
internal class KeystoreKey(private val alias: String) : SealKey {
    override fun existing(): SecretKey? = try {
        KeyStore.getInstance(KEYSTORE).apply { load(null) }.getKey(alias, null) as? SecretKey
    } catch (_: UnrecoverableKeyException) {
        null
    } catch (_: KeyPermanentlyInvalidatedException) {
        null
    }

    override fun existingOrNew(): SecretKey = existing() ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).run {
        init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .build(),
        )
        generateKey()
    }
}
