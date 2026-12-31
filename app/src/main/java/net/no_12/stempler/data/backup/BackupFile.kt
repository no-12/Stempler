package net.no_12.stempler.data.backup

import android.content.Context
import android.database.SQLException
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.no_12.stempler.data.local.DATABASE_VERSION
import net.no_12.stempler.data.local.WorkDatabase
import net.no_12.stempler.data.model.BackupData
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

/** @property isWrong false if there was none although the file is encrypted */
class PasswordException(val isWrong: Boolean) : Exception()

/** Reads and writes dumps in places the user has chosen. */
class BackupFile(private val context: Context) {

    /**
     * Writes a dump and checks that it can be read back. If that fails, the previous content is restored
     * or, if there was none, the file is deleted. A file whose content cannot be read, and therefore not be
     * restored either, is not touched at all. Not interrupted once it has started.
     *
     * @param password null to leave it readable
     */
    @Throws(IOException::class, InvalidBackupException::class)
    suspend fun write(uri: Uri, dump: String, password: String? = null) = withContext(Dispatchers.IO) {
        val bytes = dump.toByteArray().let { if (password == null) it else BackupCrypto.encrypt(it, password) }
        val previous = try {
            readBytes(uri)
        } catch (e: InvalidBackupException) { // much larger than any backup, so it is something else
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
            // Not deleted: if the file could not even be opened for writing, its content is still intact
        }
    }

    private fun writeBytes(uri: Uri, bytes: ByteArray) = access {
        // "t" cuts off the rest of a longer file that is overwritten
        val stream = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("No access to $uri")
        stream.use { it.write(bytes) }
    }

    /**
     * Reads and checks a dump without changing any data of the app.
     *
     * @param password only needed if the file is encrypted
     */
    @Throws(IOException::class, InvalidBackupException::class, PasswordException::class)
    suspend fun read(uri: Uri, password: String? = null): BackupData = withContext(Dispatchers.IO) {
        load(SqlDump.parse(decode(readBytes(uri), password)))
    }

    private fun readBytes(uri: Uri): ByteArray = access {
        val stream = context.contentResolver.openInputStream(uri) ?: throw IOException("No access to $uri")
        stream.use { it.readLimited() }
    }

    /** The file belongs to another app, which reports failures in its own way. */
    private inline fun <T> access(action: () -> T): T = try {
        action()
    } catch (e: RuntimeException) {
        throw IOException(e)
    }

    private fun decode(bytes: ByteArray, password: String?): String {
        if (!BackupCrypto.isEncrypted(bytes)) return try {
            bytes.decodeToString(throwOnInvalidSequence = true)
        } catch (e: CharacterCodingException) { // otherwise umlauts would silently get lost
            throw InvalidBackupException("Die Datei ist nicht lesbar. Wurde sie bearbeitet, speichere sie als UTF-8.", e)
        }
        if (password == null) throw PasswordException(isWrong = false)
        return try {
            BackupCrypto.decrypt(bytes, password)?.decodeToString(throwOnInvalidSequence = true)
        } catch (e: CharacterCodingException) { // rarely a wrong password goes unnoticed, then the text is garbage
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
            if (bytes.size() > MAX_BYTES) throw InvalidBackupException("Die Datei ist zu groß für eine Sicherung.")
        }
    }

    /** Runs the dump in a separate database. Opening it with Room updates and checks its structure. */
    private suspend fun load(dump: SqlDump): BackupData {
        if (dump.version > DATABASE_VERSION) {
            throw InvalidBackupException("Die Sicherung stammt aus einer neueren Version der App.")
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
            throw InvalidBackupException("Die Sicherung ist beschädigt.", e)
        } catch (e: CancellationException) { // is an IllegalStateException as well
            throw e
        } catch (e: IllegalStateException) { // Room: the structure does not match
            throw InvalidBackupException("Der Aufbau der Sicherung passt nicht zur App.", e)
        } finally {
            SQLiteDatabase.deleteDatabase(file)
        }
    }

    companion object {
        /** Several thousand years of work. */
        private const val MAX_BYTES = 20 * 1024 * 1024

        fun nameOf(name: String, isEncrypted: Boolean): String = if (isEncrypted) "$name.sql.enc" else "$name.sql"
    }
}
