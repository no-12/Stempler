package net.no_12.stempler

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import net.no_12.stempler.data.StoredTexts
import net.no_12.stempler.data.backup.AutoBackup
import net.no_12.stempler.data.backup.AutoBackupSettings
import net.no_12.stempler.data.backup.BackupFile
import net.no_12.stempler.data.backup.BackupFolder
import net.no_12.stempler.data.backup.BackupWorker
import net.no_12.stempler.data.backup.KeystoreSecretStore
import net.no_12.stempler.data.local.WorkDatabase
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.location.LocationHelper
import net.no_12.stempler.location.PlaceSuggester
import net.no_12.stempler.nfc.NfcScanComponent
import net.no_12.stempler.ui.ClockIn
import net.no_12.stempler.ui.MainViewModel
import net.no_12.stempler.ui.Notifier
import net.no_12.stempler.ui.TagReader
import net.no_12.stempler.ui.WorkNotification
import net.no_12.stempler.ui.screens.BackupViewModel
import net.no_12.stempler.ui.screens.EntryEditViewModel
import net.no_12.stempler.ui.screens.HistoryViewModel
import net.no_12.stempler.ui.screens.SettingsViewModel
import net.no_12.stempler.ui.screens.StatisticsViewModel
import net.no_12.stempler.ui.screens.TimeTrackingViewModel
import net.no_12.stempler.ui.theme.AppearanceSettings

class AppContainer(context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val repository = WorkRepository(WorkDatabase.getDatabase(context), StoredTexts(context.resources))
    private val notifier = Notifier(context)
    private val placeSuggester = PlaceSuggester(LocationHelper(context), repository, scope)
    private val clockIn = ClockIn(repository, placeSuggester, scope)
    private val tagReader = TagReader(context)
    private val appearanceSettings = AppearanceSettings(context)
    private val workNotification = WorkNotification(context, repository, appearanceSettings.appearance).also { it.start(scope) }

    private val backupFile = BackupFile(context)
    val autoBackup = AutoBackup(
        repository, AutoBackupSettings(context), BackupFolder(context), backupFile, KeystoreSecretStore(),
        setScheduled = { BackupWorker.setScheduled(context, it) }
    )

    val viewModelFactory: ViewModelProvider.Factory = viewModelFactory {
        initializer {
            MainViewModel(
                repository, placeSuggester, clockIn, tagReader, notifier, appearanceSettings.appearance,
                backUp = autoBackup::runIfDue,
                refreshNotification = workNotification::refresh,
                setTagScanEnabled = { NfcScanComponent.setEnabled(context, enabled = it) }
            )
        }
        initializer { TimeTrackingViewModel(repository, placeSuggester, clockIn, autoBackup.state, notifier) }
        initializer { HistoryViewModel(repository, notifier) }
        initializer { EntryEditViewModel(repository, notifier) }
        initializer { BackupViewModel(repository, backupFile, autoBackup, placeSuggester, notifier) }
        initializer { StatisticsViewModel(repository, createSavedStateHandle()) }
        initializer { SettingsViewModel(repository, placeSuggester, tagReader, notifier, appearanceSettings) }
    }

    fun handleNotification(intent: Intent, onDone: () -> Unit) {
        scope.launch {
            try {
                workNotification.handle(intent)
            } finally {
                onDone()
            }
        }
    }
}
