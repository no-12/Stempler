package net.no_12.stempler.data.backup

import android.content.Context
import android.database.SQLException
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.no_12.stempler.data.local.DATABASE_VERSION
import net.no_12.stempler.data.local.MIGRATIONS
import net.no_12.stempler.data.local.WorkDatabase
import net.no_12.stempler.data.model.BackupData

/** @property isWrong false if the password is missing */
class PasswordException(val isWrong: Boolean) : Exception()

class BackupFile(private val context: Context) {

    /**
     * If writing fails, the previous content is restored. A file that cannot be read is not touched, because it could
     * not be restored.
     */
    @Throws(IOException::class, InvalidBackupException::class)
    suspend fun write(uri: Uri, dump: String, password: String? = null) = withContext(Dispatchers.IO) {
        val bytes = dump.toByteArray().let { if (password == null) it else BackupCrypto.encrypt(it, password) }
        val previous = try {
            readBytes(uri)
        } catch (e: InvalidBackupException) {
            throw IOException(e)
        }
        var isWritten = false
        try {
            writeBytes(uri, bytes)
            if (!readBytes(uri).contentEquals(bytes)) throw IOException("The file differs from what was written")
            isWritten = true
        } finally {
            if (!isWritten) restore(uri, previous)
        }
    }

    private fun restore(uri: Uri, previous: ByteArray) {
        if (previous.isEmpty()) {
            context.contentResolver.deleteDocument(uri)
            return
        }
        try {
            writeBytes(uri, previous)
        } catch (e: IOException) {
            // Not deleted, the old content may still be intact
        }
    }

    private fun writeBytes(uri: Uri, bytes: ByteArray) = access {
        // "t" truncates a longer file
        val stream = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("No access to $uri")
        stream.use { it.write(bytes) }
    }

    @Throws(IOException::class, InvalidBackupException::class, PasswordException::class)
    suspend fun read(uri: Uri, password: String? = null): BackupData = withContext(Dispatchers.IO) {
        load(SqlDump.parse(decode(readBytes(uri), password)))
    }

    private fun readBytes(uri: Uri): ByteArray = access {
        val stream = context.contentResolver.openInputStream(uri) ?: throw IOException("No access to $uri")
        stream.use { it.readLimited() }
    }

    /** Providers of other apps throw all kinds of exceptions. */
    private inline fun <T> access(action: () -> T): T = try {
        action()
    } catch (e: RuntimeException) {
        throw IOException(e)
    }

    private fun decode(bytes: ByteArray, password: String?): String {
        if (!BackupCrypto.isEncrypted(bytes)) return try {
            bytes.decodeToString(throwOnInvalidSequence = true)
        } catch (e: CharacterCodingException) {
            throw InvalidBackupException(BackupProblem.Unreadable, e)
        }
        if (password == null) throw PasswordException(isWrong = false)
        return try {
            BackupCrypto.decrypt(bytes, password)?.decodeToString(throwOnInvalidSequence = true)
        } catch (e: CharacterCodingException) { // a wrong password that goes unnoticed
            null
        } ?: throw PasswordException(isWrong = true)
    }

    private fun InputStream.readLimited(): ByteArray {
        val bytes = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = read(buffer)
            if (count < 0) return bytes.toByteArray()
            bytes.write(buffer, 0, count)
            if (bytes.size() > MAX_BYTES) throw InvalidBackupException(BackupProblem.TooLarge)
        }
    }

    private suspend fun load(dump: SqlDump): BackupData {
        if (dump.version > DATABASE_VERSION) {
            throw InvalidBackupException(BackupProblem.NewerVersion)
        }
        // Released versions always have a migration
        if (dump.version in 1 until DATABASE_VERSION && MIGRATIONS.none { it.startVersion == dump.version }) {
            throw InvalidBackupException(BackupProblem.TestVersion)
        }
        val file = File.createTempFile("import", ".db", context.cacheDir)
        try {
            SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
                db.beginTransaction()
                dump.statements.forEach(db::execSQL)
                db.setTransactionSuccessful()
                db.endTransaction()
                db.version = dump.version
            }
            val db = WorkDatabase.buildDatabase(context, file.path)
            return try {
                checkRawValues(db)
                db.backupDao().readAll().also { it.check() }
            } finally {
                db.close()
            }
        } catch (e: SQLException) {
            throw InvalidBackupException(BackupProblem.Damaged, e)
        } catch (e: CancellationException) { // is an IllegalStateException as well
            throw e
        } catch (e: IllegalStateException) { // Room: the structure does not match
            throw InvalidBackupException(BackupProblem.WrongStructure, e)
        } finally {
            SQLiteDatabase.deleteDatabase(file)
        }
    }

    companion object {
        private const val MAX_BYTES = 20 * 1024 * 1024

        fun nameOf(name: String, isEncrypted: Boolean): String = if (isEncrypted) "$name.sql.enc" else "$name.sql"
    }
}
