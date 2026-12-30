package com.example.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.Absence
import com.example.data.model.RoadDistance
import com.example.data.model.WorkLocation
import com.example.data.model.WorkSession
import com.example.data.repository.WorkRepository
import com.example.ui.asScreenState
import com.example.ui.today
import com.example.util.VacationAccounts
import com.example.util.WorkBalance
import com.example.util.WorkSchedule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine

/** @property date any day of the period shown */
data class StatisticsUiState(
    val today: String,
    val date: String,
    val schedule: WorkSchedule,
    val vacationAccounts: VacationAccounts,
    val sessions: List<WorkSession> = emptyList(),
    val absences: List<Absence> = emptyList(),
    val locations: List<WorkLocation> = emptyList(),
    val roadDistances: List<RoadDistance> = emptyList()
)

class StatisticsViewModel(repository: WorkRepository) : ViewModel() {

    private val date = MutableStateFlow(WorkBalance.today())

    val uiState: StateFlow<StatisticsUiState?> = combine(
        combine(today, date, repository.schedule, repository.vacationAccounts(today)) { today, date, schedule, accounts ->
            StatisticsUiState(today, date, schedule, accounts)
        },
        repository.allSessions,
        repository.allAbsences,
        repository.allLocations,
        repository.roadDistances
    ) { state, sessions, absences, locations, roadDistances ->
        state.copy(sessions = sessions, absences = absences, locations = locations, roadDistances = roadDistances)
    }.asScreenState(viewModelScope)

    fun setDate(date: String) {
        this.date.value = date
    }
}
