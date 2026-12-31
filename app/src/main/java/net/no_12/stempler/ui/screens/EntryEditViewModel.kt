package net.no_12.stempler.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.ui.Notifier
import net.no_12.stempler.ui.components.EntrySelection

/** Corrects and deletes recorded entries, which is possible in several tabs. */
class EntryEditViewModel(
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

    fun deleteAbsence(id: Long) {
        viewModelScope.launch {
            repository.deleteAbsence(id)
            notifier.show("Abwesenheit gelöscht")
        }
    }

    fun deleteEntries(selection: EntrySelection) {
        viewModelScope.launch {
            repository.deleteEntries(selection.sessionIds, selection.absenceIds)
            notifier.show("Gelöscht: ${selection.label}")
        }
    }
}
