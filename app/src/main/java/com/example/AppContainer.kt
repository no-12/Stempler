package com.example

import android.content.Context
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.WorkDatabase
import com.example.data.repository.WorkRepository
import com.example.location.LocationHelper
import com.example.location.PlaceSuggester
import com.example.ui.MainViewModel
import com.example.ui.Notifier
import com.example.ui.TagReader
import com.example.ui.screens.HistoryViewModel
import com.example.ui.screens.ProfileViewModel
import com.example.data.backup.BackupFile
import com.example.ui.screens.BackupViewModel
import com.example.ui.screens.SessionEditViewModel
import com.example.ui.screens.StatisticsViewModel
import com.example.ui.screens.TimeTrackingViewModel
import com.example.ui.theme.ThemeSetting
import com.example.util.NfcScanComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Creates everything that is shared by several parts of the app, once per process. */
class AppContainer(context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val repository = WorkRepository(WorkDatabase.getDatabase(context))
    private val notifier = Notifier(context)
    private val placeSuggester = PlaceSuggester(LocationHelper(context), repository, scope)
    private val tagReader = TagReader(context)
    private val themeSetting = ThemeSetting(context)

    val viewModelFactory: ViewModelProvider.Factory = viewModelFactory {
        initializer {
            MainViewModel(
                repository, placeSuggester, tagReader, notifier, themeSetting.mode,
                setTagScanEnabled = { NfcScanComponent.setEnabled(context, enabled = it) }
            )
        }
        initializer { TimeTrackingViewModel(repository, placeSuggester, notifier) }
        initializer { HistoryViewModel(repository, notifier) }
        initializer { SessionEditViewModel(repository, notifier) }
        initializer { BackupViewModel(repository, BackupFile(context), placeSuggester, notifier) }
        initializer { StatisticsViewModel(repository, createSavedStateHandle()) }
        initializer { ProfileViewModel(repository, placeSuggester, tagReader, notifier, themeSetting) }
    }
}
