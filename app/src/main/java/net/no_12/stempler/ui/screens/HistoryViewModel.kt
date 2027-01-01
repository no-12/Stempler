package net.no_12.stempler.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import net.no_12.stempler.R
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.UserProfile
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.domain.AbsenceInput
import net.no_12.stempler.domain.VacationAccounts
import net.no_12.stempler.domain.WorkSchedule
import net.no_12.stempler.ui.Notifier
import net.no_12.stempler.ui.asScreenState
import net.no_12.stempler.ui.currentMinute
import net.no_12.stempler.ui.daysText
import net.no_12.stempler.ui.label
import net.no_12.stempler.ui.textOf
import net.no_12.stempler.ui.today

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
            notifier.show(textOf(R.string.session_added))
        }
    }

    fun addAbsences(input: AbsenceInput) {
        viewModelScope.launch {
            val type = input.type.label
            notifier.show(
                when (val days = repository.addAbsences(input)) {
                    0 -> textOf(R.string.absences_none, type)
                    else -> textOf(R.string.absences_added, type, daysText(days))
                }
            )
        }
    }
}
