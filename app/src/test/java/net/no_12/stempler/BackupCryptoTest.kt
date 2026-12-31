package net.no_12.stempler

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import net.no_12.stempler.data.backup.BackupCrypto
import java.util.Base64

class BackupCryptoTest {
    private val password = "Schlüssel für 🔑 Tests"
    private val text = "Grüße vom Sicherungstest 😀\n"

    @Test
    fun `files of openssl can be read`() {
        // openssl enc -aes-256-cbc -pbkdf2 -iter 600000 -md sha256 -salt
        val file = Base64.getDecoder().decode(
            "U2FsdGVkX18MO4ZnXywy/1YnmeNToUcjCdWMCB/KaC9/HKUwEqHkLHqGJro/z9V6mlBczSt86g0r49vhi5HtoA=="
        )
        assertEquals(text, BackupCrypto.decrypt(file, password)?.decodeToString())
    }

    @Test
    fun `only the right password opens a file`() {
        val plain = text.repeat(1000).toByteArray()
        val file = BackupCrypto.encrypt(plain, password)
        assertTrue(BackupCrypto.isEncrypted(file))
        assertFalse(BackupCrypto.isEncrypted(plain))
        assertArrayEquals(plain, BackupCrypto.decrypt(file, password))
        // "ü" typed as "u" and a combining character
        assertArrayEquals(plain, BackupCrypto.decrypt(file, password.replace("ü", "u\u0308")))
        // About one of 256 wrong passwords gives garbage instead of null
        assertFalse(plain.contentEquals(BackupCrypto.decrypt(file, "$password ")))
        assertNotEquals(file.toList(), BackupCrypto.encrypt(plain, password).toList())
        assertNull(BackupCrypto.decrypt(file.copyOf(file.size - 1), password))
        assertNull(BackupCrypto.decrypt(file.copyOf(16), password)?.takeIf { it.isNotEmpty() })
        assertNull(BackupCrypto.decrypt(file.copyOf(12), password))
    }

    @Test
    fun `the replacement for Android 7 derives the same key`() {
        val salt = ByteArray(8) { it.toByte() }
        assertArrayEquals(
            BackupCrypto.platformPbkdf2(password, salt, 1000, 48),
            BackupCrypto.pbkdf2(password, salt, 1000, 48)
        )
    }
}
