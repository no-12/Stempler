package net.no_12.stempler.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.ui.Notifier
import net.no_12.stempler.ui.components.EntryActions
import net.no_12.stempler.ui.components.EntrySelection

class EntryEditViewModel(
    private val repository: WorkRepository,
    private val notifier: Notifier
) : ViewModel() {

    val actions = EntryActions(::updateSession, ::deleteSession, ::updateAbsence, ::deleteAbsence)

    private fun updateSession(before: WorkSession, after: WorkSession) {
        viewModelScope.launch {
            repository.updateSession(before, after)
            notifier.show("Eintrag aktualisiert")
        }
    }

    private fun updateAbsence(absence: Absence) {
        viewModelScope.launch {
            repository.updateAbsence(absence)
            notifier.show("Abwesenheit aktualisiert")
        }
    }

    private fun deleteSession(id: Long) = delete(EntrySelection(sessionIds = setOf(id)), "Eintrag gelöscht")

    private fun deleteAbsence(id: Long) = delete(EntrySelection(absenceIds = setOf(id)), "Abwesenheit gelöscht")

    fun deleteEntries(selection: EntrySelection) = delete(selection, "Gelöscht: ${selection.label}")

    private fun delete(selection: EntrySelection, message: String) {
        viewModelScope.launch {
            val deleted = repository.deleteEntries(selection.sessionIds, selection.absenceIds)
            notifier.show(message, undo = { repository.restoreEntries(deleted) })
        }
    }
}
