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

/** Reads and writes dumps in places the user has chosen. */
class BackupFile(private val context: Context) {

    @Throws(IOException::class)
    suspend fun write(uri: Uri, dump: String) = withContext(Dispatchers.IO) {
        // "t" cuts off the rest of a longer file that is overwritten
        val stream = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("No access to $uri")
        stream.use { it.write(dump.toByteArray()) }
    }

    /** Reads and checks a dump without changing any data of the app. */
    @Throws(IOException::class, InvalidBackupException::class)
    suspend fun read(uri: Uri): BackupData {
        val text = withContext(Dispatchers.IO) {
            val stream = context.contentResolver.openInputStream(uri) ?: throw IOException("No access to $uri")
            stream.use { it.readLimited() }.decodeToString()
        }
        return load(SqlDump.parse(text))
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
    private suspend fun load(dump: SqlDump): BackupData = withContext(Dispatchers.IO) {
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
            try {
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

    private companion object {
        /** Several thousand years of work. */
        const val MAX_BYTES = 20 * 1024 * 1024
    }
}
