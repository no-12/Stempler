package net.no_12.stempler.ui.screens

import net.no_12.stempler.domain.VacationAccounts
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.UserProfile
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.ui.Notifier
import net.no_12.stempler.ui.asScreenState
import net.no_12.stempler.ui.currentMinute
import net.no_12.stempler.ui.today
import net.no_12.stempler.domain.AbsenceInput
import net.no_12.stempler.domain.WorkSchedule

data class HistoryUiState(
    val today: String,
    val sessions: List<WorkSession> = emptyList(),
    val absences: List<Absence> = emptyList(),
    val profile: UserProfile = UserProfile(),
    val schedule: WorkSchedule = WorkSchedule(),
    val locations: List<WorkLocation> = emptyList(),
    val now: Long = System.currentTimeMillis(),
    val vacationAccounts: VacationAccounts = VacationAccounts()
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
        currentMinute,
        repository.vacationAccounts(today)
    ) { state, locations, now, accounts ->
        state.copy(locations = locations, now = now, vacationAccounts = accounts)
    }.asScreenState(viewModelScope)

    fun addSession(session: WorkSession) {
        viewModelScope.launch {
            repository.insertManualSession(session)
            notifier.show("Arbeitszeit manuell nachgetragen")
        }
    }

    fun addAbsences(input: AbsenceInput) {
        viewModelScope.launch {
            val type = input.type.displayName
            notifier.show(
                when (val days = repository.addAbsences(input)) {
                    0 -> "Nichts eingetragen: Dort ist frei oder schon $type eingetragen"
                    1 -> "$type für 1 Tag eingetragen"
                    else -> "$type für $days Tage eingetragen"
                }
            )
        }
    }
}
