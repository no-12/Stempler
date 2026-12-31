package net.no_12.stempler.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import net.no_12.stempler.data.model.Absence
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

    fun updateAbsence(absence: Absence) {
        viewModelScope.launch {
            repository.updateAbsence(absence)
            notifier.show("Abwesenheit aktualisiert")
        }
    }

    fun deleteSession(id: Long) = delete(EntrySelection(sessionIds = setOf(id)), "Eintrag gelöscht")

    fun deleteAbsence(id: Long) = delete(EntrySelection(absenceIds = setOf(id)), "Abwesenheit gelöscht")

    fun deleteEntries(selection: EntrySelection) = delete(selection, "Gelöscht: ${selection.label}")

    private fun delete(selection: EntrySelection, message: String) {
        viewModelScope.launch {
            val deleted = repository.deleteEntries(selection.sessionIds, selection.absenceIds)
            notifier.show(message, undo = { repository.restoreEntries(deleted) })
        }
    }
}
