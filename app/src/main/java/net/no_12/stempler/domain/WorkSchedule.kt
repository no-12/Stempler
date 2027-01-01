package net.no_12.stempler.domain

import net.no_12.stempler.data.model.RoundingMode
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.util.Dates
import net.no_12.stempler.util.TimeUtils
import java.time.YearMonth

data class WorkSchedule(private val unsorted: List<WorkPeriod> = listOf(WorkPeriod())) {

    init {
        require(unsorted.isNotEmpty()) { "At least one period is needed" }
    }

    val periods: List<WorkPeriod> = unsorted.sortedBy { it.validFrom.orEmpty() }

    private val workDays = periods.associateWith { TimeUtils.parseWorkDaysCsv(it.regularWorkDaysCsv) }

    fun periodAt(day: String): WorkPeriod? = periods.lastOrNull { it.validFrom.orEmpty() <= day }

    /** Days before the first period use its settings. */
    fun settingsAt(day: String): WorkPeriod = periodAt(day) ?: periods.first()

    fun roundingAt(day: String): RoundingMode = settingsAt(day).roundingMode

    fun roundingModes(from: String, to: String): Set<RoundingMode> = settingsIn(from, to).map { it.roundingMode }.toSet()

    fun hasPrimaryWorkplace(from: String, to: String): Boolean = settingsIn(from, to).any { it.primaryWorkplaceId != null }

    private fun settingsIn(from: String, to: String): List<WorkPeriod> =
        listOf(settingsAt(from)) + periods.filter { it.validFrom.orEmpty() in from..to }

    fun holidayAt(day: String): String? =
        WorkBalance.publicHolidays(Dates.yearOf(day), settingsAt(day).federalState)[day]

    fun isRegularWorkDay(day: String): Boolean =
        periodAt(day)?.let { Dates.dayOfWeek(day) in workDays.getValue(it) } ?: false

    fun isWorkDay(day: String): Boolean = isRegularWorkDay(day) && holidayAt(day) == null

    /** A twelfth of the allowance per month that starts in the range, as it applies on the first day of the month. */
    fun vacationEntitlement(from: String, to: String): Double =
        (1..12).map { Dates.monthRange(YearMonth.of(Dates.yearOf(from), it)).first }
            .filter { it in from..to }
            .sumOf { periodAt(it)?.yearlyVacationAllowance ?: 0 } / 12.0

    fun employerChanges(from: String, to: String): List<String> =
        periods.drop(1).filter { it.isNewEmployer }.mapNotNull { it.validFrom }.filter { it in from..to }
}
