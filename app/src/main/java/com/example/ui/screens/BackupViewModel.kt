package com.example.ui.screens

import android.database.SQLException
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.backup.BackupFile
import com.example.data.backup.InvalidBackupException
import com.example.data.backup.warnings
import com.example.data.model.BackupData
import com.example.data.repository.WorkRepository
import com.example.location.PlaceSuggester
import com.example.ui.Notifier
import com.example.util.TimeUtils
import com.example.domain.WorkBalance
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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

    fun suggestedFileName(): String = "stempler-${WorkBalance.today()}.sql"

    fun export(uri: Uri) = whileBusy("Die Datei konnte nicht gespeichert werden.") {
        backupFile.write(uri, repository.exportDump())
        notifier.show("Daten exportiert")
    }

    /** Only reads and checks the file, see [confirmImport]. */
    fun open(uri: Uri) = whileBusy("Die Datei konnte nicht gelesen werden.") {
        val data = backupFile.read(uri)
        val pending = PendingImport(
            data, summaryOf(data), data.warnings(System.currentTimeMillis()), repository.allSessions.first().size
        )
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
