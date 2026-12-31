package net.no_12.stempler.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.ui.Notifier

/** Corrects recorded sessions, which is possible in several tabs. */
class SessionEditViewModel(
    private val repository: WorkRepository,
    private val notifier: Notifier
) : ViewModel() {

    fun updateSession(before: WorkSession, after: WorkSession) {
        viewModelScope.launch {
            repository.updateSession(before, after)
            notifier.show("Eintrag aktualisiert")
        }
    }

    fun deleteSession(id: Long) {
        viewModelScope.launch {
            repository.deleteSession(id)
            notifier.show("Eintrag gelöscht")
        }
    }
}
