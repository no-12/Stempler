package net.no_12.stempler.data.backup

import android.database.SQLException
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.util.localDateTime
import java.io.IOException
import java.security.MessageDigest
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Keeps the last [AutoBackupState.maxCopies] different states, at most one per day. */
class AutoBackup(
    private val repository: WorkRepository,
    private val settings: AutoBackupSettings,
    private val folderAccess: BackupFolder,
    private val files: BackupFile,
    private val secrets: SecretStore,
    private val setScheduled: (Boolean) -> Unit,
    private val now: () -> Long = System::currentTimeMillis
) {
    private class Failure(message: String) : Exception(message)

    val state: StateFlow<AutoBackupState> = settings.state

    private val mutex = Mutex()

    @Throws(IOException::class, SecurityException::class)
    suspend fun enable(folder: Uri, password: String?) = changeSettings {
        val protectedPassword = password?.let(secrets::protect)
        useFolder(folder)
        settings.update { it.copy(isEnabled = true, protectedPassword = protectedPassword, contentHash = null, enabledAt = now()) }
        setScheduled(true)
    }

    suspend fun disable() = changeSettings {
        setScheduled(false)
        settings.update { it.copy(isEnabled = false, protectedPassword = null, lastSuccess = null, failure = null) }
        settings.state.value.folder?.let { folderAccess.releaseAccess(Uri.parse(it)) }
    }

    @Throws(IOException::class, SecurityException::class)
    suspend fun changeFolder(folder: Uri) = changeSettings { useFolder(folder) }

    @Throws(IOException::class)
    suspend fun changePassword(password: String?) = changeSettings {
        val protectedPassword = password?.let(secrets::protect)
        settings.update { it.copy(protectedPassword = protectedPassword, contentHash = null) }
    }

    @Throws(IOException::class)
    suspend fun changeMaxCopies(count: Int) = changeSettings {
        require(count in MAX_COPIES_RANGE)
        settings.update { it.copy(maxCopies = count) }
    }

    private suspend fun changeSettings(change: () -> Unit) = mutex.withLock { withContext(Dispatchers.IO) { change() } }

    private fun useFolder(folder: Uri) {
        folderAccess.keepAccess(folder)
        val old = settings.state.value.folder
        if (old == folder.toString()) return
        try {
            settings.update { it.copy(folder = folder.toString(), copies = emptyList(), contentHash = null, lastSuccess = null) }
        } catch (e: IOException) { // the old folder stays in use
            folderAccess.releaseAccess(folder)
            throw e
        }
        old?.let { folderAccess.releaseAccess(Uri.parse(it)) }
    }

    /** Some devices do not start background work reliably. */
    suspend fun runIfDue() {
        if (!settings.state.value.isEnabled) return
        setScheduled(true)
        if (settings.state.value.isDue(now())) run()
    }

    suspend fun run(): Boolean = mutex.withLock {
        withContext(Dispatchers.IO) {
            val before = settings.state.value
            if (!before.isEnabled || before.folder == null) return@withContext false
            val failure = try {
                writeCopy(before, Uri.parse(before.folder))
                null
            } catch (e: Failure) {
                e.message
            } catch (e: IOException) {
                WRITE_FAILURE
            } catch (e: SQLException) {
                "Die Daten konnten nicht gelesen werden."
            }
            try {
                settings.update { if (failure == null) it.copy(lastSuccess = now(), failure = null) else it.copy(failure = failure) }
                failure == null
            } catch (e: IOException) {
                false
            }
        }
    }

    private suspend fun writeCopy(state: AutoBackupState, folder: Uri) {
        val content = folderAccess.list(folder) ?: throw Failure("Der Ordner ist nicht erreichbar. Bitte wähle ihn neu.")
        val dump = repository.exportDump()
        val hash = hashOf(dump)
        val existing = state.copies.filterNot { content.isMissing(Uri.parse(it.uri)) }
        if (hash == state.contentHash && existing.isNotEmpty() && existing.firstOrNull() == state.copies.firstOrNull()) {
            deleteSurplus(existing)
            return
        }

        val password = try {
            state.protectedPassword?.let(secrets::reveal)
        } catch (e: IOException) {
            // Never fall back to a readable copy
            throw Failure("Das Passwort ist nicht mehr lesbar. Bitte lege es neu fest.")
        }
        val time = localDateTime(now())
        val date = time.toLocalDate().toString()
        // If the name is taken, Android appends a number after the extension
        val name = "stempler-auto-${FILE_TIME.format(time)}"
        val copies = try {
            // An interrupted run would leave a file that nobody deletes
            withContext(NonCancellable) {
                val document = folderAccess.create(folder, BackupFile.nameOf(name, isEncrypted = password != null))
                deletedOnFailure(document) {
                    files.write(document, dump, password)
                    val copies = listOf(BackupCopy(document.toString(), date)) + existing
                    settings.update { it.copy(copies = copies, contentHash = hash) }
                    copies
                }
            }
        } catch (e: IOException) {
            throw Failure(WRITE_FAILURE)
        } catch (e: InvalidBackupException) {
            throw Failure("Die Datei ist zu groß.")
        }

        deleteSurplus(copies)
    }

    private fun deleteSurplus(copies: List<BackupCopy>) {
        val (sameDay, otherDays) = copies.drop(1).partition { it.date == copies.first().date }
        val deleted = (sameDay + otherDays.drop(settings.state.value.maxCopies - 1)).filter { folderAccess.delete(Uri.parse(it.uri)) }
        try {
            settings.update { it.copy(copies = copies - deleted.toSet()) }
        } catch (e: IOException) {
            // Next time they are found to be deleted
        }
    }

    private inline fun <T> deletedOnFailure(document: Uri, action: () -> T): T = try {
        action()
    } catch (e: IOException) {
        folderAccess.delete(document)
        throw e
    }

    /** Skips the header because it contains the date. */
    private fun hashOf(dump: String): String = MessageDigest.getInstance("SHA-256")
        .digest(dump.substring(dump.indexOf("PRAGMA user_version")).toByteArray())
        .joinToString("") { "%02x".format(it) }

    companion object {
        private val FILE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss", Locale.ROOT)
        val MAX_COPIES_RANGE = 1..365
        private const val WRITE_FAILURE = "Die Datei konnte nicht geschrieben werden. Ist genug Speicher frei?"
    }
}
