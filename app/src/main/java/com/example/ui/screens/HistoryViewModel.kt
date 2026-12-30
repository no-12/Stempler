package com.example.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.Absence
import com.example.data.model.RoadDistance
import com.example.data.model.UserProfile
import com.example.data.model.WorkLocation
import com.example.data.model.WorkSession
import com.example.data.repository.WorkRepository
import com.example.ui.Notifier
import com.example.ui.asScreenState
import com.example.ui.today
import com.example.domain.WorkSchedule
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class HistoryUiState(
    val today: String,
    val sessions: List<WorkSession> = emptyList(),
    val absences: List<Absence> = emptyList(),
    val profile: UserProfile = UserProfile(),
    val schedule: WorkSchedule = WorkSchedule(),
    val locations: List<WorkLocation> = emptyList(),
    val roadDistances: List<RoadDistance> = emptyList()
)

class HistoryViewModel(
    private val repository: WorkRepository,
    private val notifier: Notifier
) : ViewModel() {

    val uiState: StateFlow<HistoryUiState?> = combine(
        combine(
            today, repository.allSessions, repository.allAbsences, repository.profile, repository.schedule
        ) { today, sessions, absences, profile, schedule ->
            HistoryUiState(today, sessions, absences, profile, schedule)
        },
        repository.allLocations,
        repository.roadDistances
    ) { state, locations, roadDistances ->
        state.copy(locations = locations, roadDistances = roadDistances)
    }.asScreenState(viewModelScope)

    fun addSession(session: WorkSession) {
        viewModelScope.launch {
            repository.insertManualSession(session)
            notifier.show("Arbeitszeit manuell nachgetragen")
        }
    }

    fun addAbsence(absence: Absence) {
        viewModelScope.launch {
            repository.insertAbsence(absence)
            notifier.show("${absence.type.displayName} hinzugefügt")
        }
    }

    fun deleteAbsence(absence: Absence) {
        viewModelScope.launch {
            repository.deleteAbsence(absence)
            notifier.show("Abwesenheit gelöscht")
        }
    }
}
