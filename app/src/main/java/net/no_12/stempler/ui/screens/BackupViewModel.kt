package net.no_12.stempler.ui.screens

import android.database.SQLException
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.no_12.stempler.data.backup.BackupFile
import net.no_12.stempler.data.backup.AutoBackup
import net.no_12.stempler.data.backup.AutoBackupState
import net.no_12.stempler.data.backup.InvalidBackupException
import net.no_12.stempler.data.backup.PasswordException
import net.no_12.stempler.data.backup.warnings
import net.no_12.stempler.data.model.BackupData
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.location.PlaceSuggester
import net.no_12.stempler.ui.Notifier
import net.no_12.stempler.util.Dates
import net.no_12.stempler.util.TimeUtils
import java.io.IOException

/**
 * A checked backup that waits for the user to confirm.
 *
 * @property replacedSessions how many sessions the app has now
 */
data class PendingImport(val data: BackupData, val summary: String, val warnings: List<String>, val replacedSessions: Int)

/** @property isWrong whether another password was tried before */
data class PasswordRequest(val isWrong: Boolean)

/**
 * @property isBusy while a file is read or written
 * @property passwordRequest set if the chosen file is encrypted
 */
data class BackupUiState(
    val isBusy: Boolean = false,
    val passwordRequest: PasswordRequest? = null,
    val pendingImport: PendingImport? = null,
    val autoBackup: AutoBackupState = AutoBackupState()
)

class BackupViewModel(
    private val repository: WorkRepository,
    private val backupFile: BackupFile,
    private val autoBackup: AutoBackup,
    private val placeSuggester: PlaceSuggester,
    private val notifier: Notifier
) : ViewModel() {

    /** @property password null if the user does not want one */
    private class PasswordChoice(val password: String?)

    private val _uiState = MutableStateFlow(BackupUiState())
    val uiState: StateFlow<BackupUiState> =
        combine(_uiState, autoBackup.state) { state, autoBackup -> state.copy(autoBackup = autoBackup) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, BackupUiState(autoBackup = autoBackup.state.value))

    /** Only kept in memory, until the user has chosen a file or folder. */
    private var passwordChoice: PasswordChoice? = null
    private var encryptedFile: Uri? = null

    fun suggestedFileName(isEncrypted: Boolean): String = BackupFile.nameOf("stempler-${Dates.today()}", isEncrypted)

    /** Has to be called before [export] and [enableAutoBackup]. */
    fun choosePassword(password: String?) {
        passwordChoice = PasswordChoice(password)
    }

    fun export(uri: Uri) = withPasswordChoice { password ->
        whileBusy("Die Datei konnte nicht gespeichert werden.") {
            backupFile.write(uri, repository.exportDump(), password)
            notifier.show(if (password == null) "Daten exportiert" else "Daten verschlüsselt exportiert")
        }
    }

    fun enableAutoBackup(folder: Uri) = withPasswordChoice { password ->
        whileBusy(SETUP_FAILURE) {
            autoBackup.enable(folder, password)
            runAutoBackup()
        }
    }

    fun disableAutoBackup() = whileBusy(SETUP_FAILURE) { autoBackup.disable() }

    fun changeFolder(folder: Uri) = whileBusy(SETUP_FAILURE) {
        autoBackup.changeFolder(folder)
        runAutoBackup()
    }

    fun changePassword(password: String?) = whileBusy(SETUP_FAILURE) {
        autoBackup.changePassword(password)
        runAutoBackup()
    }

    fun changeMaxCopies(count: Int) = whileBusy(SETUP_FAILURE) {
        autoBackup.changeMaxCopies(count)
        runAutoBackup()
    }

    fun backUpNow() = whileBusy(SETUP_FAILURE) { runAutoBackup() }

    private suspend fun runAutoBackup() =
        notifier.show(if (autoBackup.run()) "Daten gesichert" else "Die Sicherung ist fehlgeschlagen.")

    /** Android can end the app while the user chooses a file. Then the choice is lost and must not be taken for "no password". */
    private fun withPasswordChoice(action: (String?) -> Unit) {
        val choice = passwordChoice
        passwordChoice = null
        if (choice == null) {
            viewModelScope.launch { notifier.show("Das wurde unterbrochen. Bitte versuche es noch einmal.") }
        } else {
            action(choice.password)
        }
    }

    /** Only reads and checks the file, see [unlock] and [confirmImport]. */
    fun open(uri: Uri) = read(uri, password = null)

    fun unlock(password: String) {
        encryptedFile?.let { read(it, password) }
    }

    private fun read(uri: Uri, password: String?) = whileBusy("Die Datei konnte nicht gelesen werden.") {
        _uiState.update { it.copy(passwordRequest = null) }
        val data = try {
            backupFile.read(uri, password)
        } catch (e: PasswordException) {
            encryptedFile = uri
            _uiState.update { it.copy(passwordRequest = PasswordRequest(e.isWrong)) }
            return@whileBusy
        }
        val replacedSessions = repository.allSessions.first().size
        // Compares all entries with each other, which takes a while for a large backup
        val pending = withContext(Dispatchers.Default) {
            PendingImport(data, summaryOf(data), data.warnings(System.currentTimeMillis()), replacedSessions)
        }
        _uiState.update { it.copy(pendingImport = pending) }
    }

    fun cancelImport() = _uiState.update { it.copy(pendingImport = null, passwordRequest = null) }

    fun confirmImport() {
        val pending = _uiState.value.pendingImport ?: return
        cancelImport()
        whileBusy("Der Import ist fehlgeschlagen, es wurde nichts geändert.") {
            repository.replaceAll(pending.data)
            placeSuggester.refresh()
            notifier.show("Daten importiert")
        }
    }

    private fun whileBusy(failure: String, action: suspend () -> Unit) {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            try {
                action()
            } catch (e: InvalidBackupException) {
                notifier.show("Import nicht möglich: ${e.message}")
            } catch (e: IOException) {
                notifier.show(failure)
            } catch (e: SecurityException) { // access to the chosen file was withdrawn
                notifier.show(failure)
            } catch (e: SQLException) {
                notifier.show(failure)
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    private fun summaryOf(data: BackupData): String {
        val dates = data.sessions.map { it.date }
        val range = if (dates.isEmpty()) "" else
            " (${TimeUtils.formatShortDate(dates.min())} bis ${TimeUtils.formatShortDate(dates.max())})"
        return "Arbeitszeiten: ${dates.size}$range\nAbwesenheiten: ${data.absences.size}\nArbeitsorte: ${data.locations.size}"
    }

    private companion object {
        const val SETUP_FAILURE = "Die Einstellung konnte nicht gespeichert werden."
    }
}
