package net.no_12.stempler.ui.screens

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.ui.asScreenState
import net.no_12.stempler.ui.currentMinute
import net.no_12.stempler.ui.today
import net.no_12.stempler.domain.PeriodReport
import net.no_12.stempler.domain.PeriodUnit
import net.no_12.stempler.domain.selectableYears
import net.no_12.stempler.util.Dates
import java.time.YearMonth

data class StatisticsUiState(
    val unit: PeriodUnit,
    val report: PeriodReport,
    val isCurrent: Boolean,
    val month: YearMonth,
    val years: IntRange,
    val hasPrevious: Boolean = true,
    val hasNext: Boolean = true
)

class StatisticsViewModel(private val repository: WorkRepository, private val savedState: SavedStateHandle) : ViewModel() {

    private val unit: StateFlow<PeriodUnit> = savedState.getStateFlow(UNIT, PeriodUnit.MONTH)

    private val date = MutableStateFlow(Dates.today())

    private data class Period(val unit: PeriodUnit, val date: String, val today: String, val now: Long)

    private val period: Flow<Period> = combine(unit, date, today, currentMinute, ::Period)

    val uiState: StateFlow<StatisticsUiState?> = combine(
        combine(repository.schedule, repository.vacationAccounts(today), ::Pair),
        combine(repository.allSessions, repository.allAbsences, ::Pair),
        combine(repository.allLocations, repository.roadDistances, ::Pair),
        period
    ) { (schedule, vacationAccounts), (sessions, absences), (locations, roadDistances), (unit, date, today, now) ->
        StatisticsUiState(
            unit,
            // Too slow for the UI thread
            withContext(Dispatchers.Default) {
                PeriodReport.create(
                    unit, date, today, now, schedule, vacationAccounts, sessions, absences, locations, roadDistances
                )
            },
            isCurrent = unit.rangeAt(date, schedule) == unit.rangeAt(today, schedule),
            month = Dates.monthOf(date),
            years = selectableYears(sessions, absences, today, date),
            hasPrevious = unit.canMove(date, -1, schedule),
            hasNext = unit.canMove(date, 1, schedule)
        )
    }.asScreenState(viewModelScope)

    fun setUnit(unit: PeriodUnit) {
        savedState[UNIT] = unit
    }

    fun move(step: Int) {
        viewModelScope.launch {
            date.value = unit.value.move(date.value, step, Dates.today(), repository.schedule.first())
        }
    }

    fun show(month: YearMonth) {
        date.value = unit.value.dateIn(month, Dates.today())
    }

    fun showToday() {
        date.value = Dates.today()
    }

    private companion object {
        const val UNIT = "unit"
    }
}
