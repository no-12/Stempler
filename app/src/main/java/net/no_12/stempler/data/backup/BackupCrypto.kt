package net.no_12.stempler.data.backup

import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.NoSuchAlgorithmException
import java.security.SecureRandom
import java.text.Normalizer
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlin.experimental.xor

/**
 * Encrypts backups in the format of the openssl command line tool, so that they can be opened without the app:
 *
 *     openssl enc -d -aes-256-cbc -pbkdf2 -iter 600000 -md sha256 -in backup.sql.enc -out backup.sql
 *
 * The format has no checksum. A wrong password and a damaged file therefore look the same.
 */
object BackupCrypto {
    const val MIN_PASSWORD_LENGTH = 12

    private const val ITERATIONS = 600_000
    private const val SALT_LENGTH = 8
    private const val KEY_LENGTH = 32
    private const val IV_LENGTH = 16
    private val MAGIC = "Salted__".toByteArray()

    fun isEncrypted(bytes: ByteArray): Boolean =
        bytes.size >= MAGIC.size && MAGIC.indices.all { bytes[it] == MAGIC[it] }

    fun encrypt(plain: ByteArray, password: String): ByteArray {
        val salt = ByteArray(SALT_LENGTH).also(SecureRandom()::nextBytes)
        return MAGIC + salt + cipher(Cipher.ENCRYPT_MODE, password, salt).doFinal(plain)
    }

    /** Returns null if the password is wrong or the file is damaged. */
    fun decrypt(encrypted: ByteArray, password: String): ByteArray? {
        val start = MAGIC.size + SALT_LENGTH
        if (!isEncrypted(encrypted) || encrypted.size < start) return null
        return try {
            cipher(Cipher.DECRYPT_MODE, password, encrypted.copyOfRange(MAGIC.size, start))
                .doFinal(encrypted, start, encrypted.size - start)
        } catch (e: GeneralSecurityException) {
            null
        }
    }

    private fun cipher(mode: Int, password: String, salt: ByteArray): Cipher {
        // The same letter can be typed as different characters, e.g. "ä" as one or as two
        val normalized = Normalizer.normalize(password, Normalizer.Form.NFC)
        val length = KEY_LENGTH + IV_LENGTH
        val derived = platformPbkdf2(normalized, salt, ITERATIONS, length) ?: pbkdf2(normalized, salt, ITERATIONS, length)
        return Cipher.getInstance("AES/CBC/PKCS5Padding").apply {
            init(
                mode,
                SecretKeySpec(derived, 0, KEY_LENGTH, "AES"),
                IvParameterSpec(derived, KEY_LENGTH, IV_LENGTH)
            )
        }
    }

    /** Null before Android 8, which only knows this function with SHA-1. */
    internal fun platformPbkdf2(password: String, salt: ByteArray, iterations: Int, length: Int): ByteArray? = try {
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(password.toCharArray(), salt, iterations, length * 8)).encoded
    } catch (e: NoSuchAlgorithmException) {
        null
    }

    /** PBKDF2 with HMAC-SHA-256 (RFC 8018), much slower than the one of the platform. */
    internal fun pbkdf2(password: String, salt: ByteArray, iterations: Int, length: Int): ByteArray {
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(password.toByteArray(), "HmacSHA256")) }
        val result = ByteBuffer.allocate((length + mac.macLength - 1) / mac.macLength * mac.macLength)
        var block = 1
        while (result.hasRemaining()) {
            var hash = mac.doFinal(salt + ByteBuffer.allocate(4).putInt(block++).array())
            val sum = hash.copyOf()
            repeat(iterations - 1) {
                hash = mac.doFinal(hash)
                for (i in sum.indices) sum[i] = sum[i] xor hash[i]
            }
            result.put(sum)
        }
        return result.array().copyOf(length)
    }
}
