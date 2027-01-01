package net.no_12.stempler.ui.screens

import android.database.SQLException
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.no_12.stempler.R
import net.no_12.stempler.data.backup.AutoBackup
import net.no_12.stempler.data.backup.AutoBackupState
import net.no_12.stempler.data.backup.BackupFile
import net.no_12.stempler.data.backup.InvalidBackupException
import net.no_12.stempler.data.backup.PasswordException
import net.no_12.stempler.data.backup.warnings
import net.no_12.stempler.data.model.BackupData
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.location.PlaceSuggester
import net.no_12.stempler.ui.Notifier
import net.no_12.stempler.ui.UiText
import net.no_12.stempler.ui.summaryOf
import net.no_12.stempler.ui.text
import net.no_12.stempler.ui.textOf
import net.no_12.stempler.util.Dates

data class PendingImport(val data: BackupData, val summary: UiText, val warnings: List<UiText>, val replacedSessions: Int)

data class PasswordRequest(val isWrong: Boolean)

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

    private class PasswordChoice(val password: String?)

    private val _uiState = MutableStateFlow(BackupUiState())
    val uiState: StateFlow<BackupUiState> =
        combine(_uiState, autoBackup.state) { state, autoBackup -> state.copy(autoBackup = autoBackup) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, BackupUiState(autoBackup = autoBackup.state.value))

    private var passwordChoice: PasswordChoice? = null
    private var encryptedFile: Uri? = null

    fun suggestedFileName(isEncrypted: Boolean): String = BackupFile.nameOf("stempler-${Dates.today()}", isEncrypted)

    fun choosePassword(password: String?) {
        passwordChoice = PasswordChoice(password)
    }

    fun export(uri: Uri) = withPasswordChoice { password ->
        whileBusy(textOf(R.string.file_not_saved)) {
            backupFile.write(uri, repository.exportDump(), password)
            notifier.show(if (password == null) textOf(R.string.exported) else textOf(R.string.exported_encrypted))
        }
    }

    fun enableAutoBackup(folder: Uri) = withPasswordChoice { password ->
        whileBusy(textOf(R.string.setting_not_saved)) {
            autoBackup.enable(folder, password)
            runAutoBackup()
        }
    }

    fun disableAutoBackup() = whileBusy(textOf(R.string.setting_not_saved)) { autoBackup.disable() }

    fun changeFolder(folder: Uri) = whileBusy(textOf(R.string.setting_not_saved)) {
        autoBackup.changeFolder(folder)
        runAutoBackup()
    }

    fun changePassword(password: String?) = whileBusy(textOf(R.string.setting_not_saved)) {
        autoBackup.changePassword(password)
        runAutoBackup()
    }

    fun changeMaxCopies(count: Int) = whileBusy(textOf(R.string.setting_not_saved)) {
        autoBackup.changeMaxCopies(count)
        runAutoBackup()
    }

    fun backUpNow() = whileBusy(textOf(R.string.setting_not_saved)) { runAutoBackup() }

    private suspend fun runAutoBackup() =
        notifier.show(if (autoBackup.run()) textOf(R.string.backed_up) else textOf(R.string.backup_run_failed))

    /** Android can end the app while the user chooses a file. The lost choice must not count as "no password". */
    private fun withPasswordChoice(action: (String?) -> Unit) {
        val choice = passwordChoice
        passwordChoice = null
        if (choice == null) {
            viewModelScope.launch { notifier.show(textOf(R.string.interrupted)) }
        } else {
            action(choice.password)
        }
    }

    fun open(uri: Uri) = read(uri, password = null)

    fun unlock(password: String) {
        encryptedFile?.let { read(it, password) }
    }

    private fun read(uri: Uri, password: String?) = whileBusy(textOf(R.string.file_not_read)) {
        _uiState.update { it.copy(passwordRequest = null) }
        val data = try {
            backupFile.read(uri, password)
        } catch (e: PasswordException) {
            encryptedFile = uri
            _uiState.update { it.copy(passwordRequest = PasswordRequest(e.isWrong)) }
            return@whileBusy
        }
        val replacedSessions = repository.allSessions.first().size
        val pending = withContext(Dispatchers.Default) {
            PendingImport(data, summaryOf(data), data.warnings(System.currentTimeMillis()).map { it.text }, replacedSessions)
        }
        _uiState.update { it.copy(pendingImport = pending) }
    }

    fun cancelImport() = _uiState.update { it.copy(pendingImport = null, passwordRequest = null) }

    fun confirmImport() {
        val pending = _uiState.value.pendingImport ?: return
        cancelImport()
        whileBusy(textOf(R.string.import_failed)) {
            repository.replaceAll(pending.data)
            placeSuggester.refresh()
            notifier.show(textOf(R.string.imported))
        }
    }

    private fun whileBusy(failure: UiText, action: suspend () -> Unit) {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            try {
                action()
            } catch (e: InvalidBackupException) {
                notifier.show(textOf(R.string.import_impossible, e.problem.text))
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
}
