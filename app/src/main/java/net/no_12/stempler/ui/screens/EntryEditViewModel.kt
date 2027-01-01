package net.no_12.stempler.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import net.no_12.stempler.R
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.ui.Notifier
import net.no_12.stempler.ui.UiText
import net.no_12.stempler.ui.components.EntryActions
import net.no_12.stempler.ui.components.EntrySelection
import net.no_12.stempler.ui.textOf

class EntryEditViewModel(
    private val repository: WorkRepository,
    private val notifier: Notifier
) : ViewModel() {

    val actions = EntryActions(::updateSession, ::deleteSession, ::updateAbsence, ::deleteAbsence)

    private fun updateSession(before: WorkSession, after: WorkSession) {
        viewModelScope.launch {
            repository.updateSession(before, after)
            notifier.show(textOf(R.string.entry_updated))
        }
    }

    private fun updateAbsence(absence: Absence) {
        viewModelScope.launch {
            repository.updateAbsence(absence)
            notifier.show(textOf(R.string.absence_updated))
        }
    }

    private fun deleteSession(id: Long) = delete(EntrySelection(sessionIds = setOf(id)), textOf(R.string.entry_deleted))

    private fun deleteAbsence(id: Long) = delete(EntrySelection(absenceIds = setOf(id)), textOf(R.string.absence_deleted))

    fun deleteEntries(selection: EntrySelection) = delete(selection, textOf(R.string.entries_deleted, selection.label))

    private fun delete(selection: EntrySelection, message: UiText) {
        viewModelScope.launch {
            val deleted = repository.deleteEntries(selection.sessionIds, selection.absenceIds)
            notifier.show(message, undo = { repository.restoreEntries(deleted) })
        }
    }
}
