package com.example.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.WorkSession
import com.example.data.repository.WorkRepository
import com.example.ui.Notifier
import kotlinx.coroutines.launch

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
