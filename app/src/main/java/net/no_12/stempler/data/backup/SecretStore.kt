package net.no_12.stempler.data.backup

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Protects a secret that has to be stored on the device. Both functions fail with an [IOException]. */
interface SecretStore {
    fun protect(secret: String): String
    fun reveal(protected: String): String
}

/** The key never leaves the secure storage of Android, so the result is useless on any other device. */
class KeystoreSecretStore : SecretStore {

    override fun protect(secret: String): String = guarded {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key() ?: createKey()) }
        Base64.encodeToString(cipher.iv + cipher.doFinal(secret.toByteArray()), Base64.NO_WRAP)
    }

    override fun reveal(protected: String): String = guarded {
        val bytes = Base64.decode(protected, Base64.NO_WRAP)
        val key = key() ?: throw IOException("The key is gone")
        val cipher = Cipher.getInstance(TRANSFORMATION)
            .apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, bytes, 0, IV_LENGTH)) }
        cipher.doFinal(bytes, IV_LENGTH, bytes.size - IV_LENGTH).decodeToString()
    }

    private fun key(): SecretKey? =
        KeyStore.getInstance(PROVIDER).apply { load(null) }.getKey(ALIAS, null) as? SecretKey

    private fun createKey(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).run {
        init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        generateKey()
    }

    private fun <T> guarded(action: () -> T): T = try {
        action()
    } catch (e: GeneralSecurityException) {
        throw IOException(e)
    } catch (e: ProviderException) { // the secure storage itself failed
        throw IOException(e)
    } catch (e: IllegalArgumentException) { // damaged
        throw IOException(e)
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "backup_password"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LENGTH = 12
        const val TAG_BITS = 128
    }
}
