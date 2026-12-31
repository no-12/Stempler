package net.no_12.stempler.ui.screens

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.ui.asScreenState
import net.no_12.stempler.ui.today
import net.no_12.stempler.domain.PeriodReport
import net.no_12.stempler.domain.PeriodUnit
import net.no_12.stempler.domain.WorkBalance
import net.no_12.stempler.util.Dates

/**
 * @property isCurrent whether today lies in the period
 * @property total overtime of all time, null as long as no day is due
 */
data class StatisticsUiState(
    val unit: PeriodUnit, val report: PeriodReport, val isCurrent: Boolean, val total: WorkBalance.Total? = null
)

class StatisticsViewModel(repository: WorkRepository, private val savedState: SavedStateHandle) : ViewModel() {

    private val unit: StateFlow<PeriodUnit> = savedState.getStateFlow(UNIT, PeriodUnit.MONTH)

    /** Any day of the period shown. */
    private val date = MutableStateFlow(Dates.today())

    private data class Period(val unit: PeriodUnit, val date: String, val today: String)

    private val period: Flow<Period> = combine(unit, date, today, ::Period)

    val uiState: StateFlow<StatisticsUiState?> = combine(
        combine(repository.schedule, repository.vacationAccounts(today), ::Pair),
        combine(repository.allSessions, repository.allAbsences, ::Pair),
        combine(repository.allLocations, repository.roadDistances, ::Pair),
        period
    ) { (schedule, vacationAccounts), (sessions, absences), (locations, roadDistances), (unit, date, today) ->
        StatisticsUiState(
            unit,
            PeriodReport.create(
                unit, date, today, schedule, vacationAccounts, sessions, absences, locations, roadDistances
            ),
            isCurrent = unit.rangeAt(date) == unit.rangeAt(today),
            total = WorkBalance.total(sessions, absences, schedule, today)
        )
    }.asScreenState(viewModelScope)

    fun setUnit(unit: PeriodUnit) {
        savedState[UNIT] = unit
    }

    /** @param step 1 for the next period, -1 for the previous one */
    fun move(step: Int) {
        date.value = unit.value.move(date.value, step, Dates.today())
    }

    fun showToday() {
        date.value = Dates.today()
    }

    private companion object {
        const val UNIT = "unit"
    }
}
