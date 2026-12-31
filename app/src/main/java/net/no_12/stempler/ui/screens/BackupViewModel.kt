package net.no_12.stempler.ui.screens

import android.database.SQLException
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.no_12.stempler.data.backup.BackupFile
import net.no_12.stempler.data.backup.InvalidBackupException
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

/** @property isBusy while a file is read or written */
data class BackupUiState(val isBusy: Boolean = false, val pendingImport: PendingImport? = null)

class BackupViewModel(
    private val repository: WorkRepository,
    private val backupFile: BackupFile,
    private val placeSuggester: PlaceSuggester,
    private val notifier: Notifier
) : ViewModel() {

    private val _uiState = MutableStateFlow(BackupUiState())
    val uiState: StateFlow<BackupUiState> = _uiState.asStateFlow()

    fun suggestedFileName(): String = "stempler-${Dates.today()}.sql"

    fun export(uri: Uri) = whileBusy("Die Datei konnte nicht gespeichert werden.") {
        backupFile.write(uri, repository.exportDump())
        notifier.show("Daten exportiert")
    }

    /** Only reads and checks the file, see [confirmImport]. */
    fun open(uri: Uri) = whileBusy("Die Datei konnte nicht gelesen werden.") {
        val data = backupFile.read(uri)
        val replacedSessions = repository.allSessions.first().size
        // Compares all entries with each other, which takes a while for a large backup
        val pending = withContext(Dispatchers.Default) {
            PendingImport(data, summaryOf(data), data.warnings(System.currentTimeMillis()), replacedSessions)
        }
        _uiState.update { it.copy(pendingImport = pending) }
    }

    fun cancelImport() = _uiState.update { it.copy(pendingImport = null) }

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
}
