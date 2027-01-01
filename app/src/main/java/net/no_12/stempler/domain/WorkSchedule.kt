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

    /** Null before the first period and after the end of one: no target and no vacation. */
    fun periodAt(day: String): WorkPeriod? = latestAt(day)?.takeIf { it.validUntil == null || day <= it.validUntil }

    /** Days without a period use the settings of the one before, or of the first one. */
    fun settingsAt(day: String): WorkPeriod = latestAt(day) ?: periods.first()

    private fun latestAt(day: String): WorkPeriod? = periods.lastOrNull { it.validFrom.orEmpty() <= day }

    /** Null if the next period starts before the end. */
    fun endOf(period: WorkPeriod): String? = period.validUntil?.takeIf { periodAt(it) == period }

    /** Without a start or end it reaches far beyond all entries. */
    fun rangeOf(period: WorkPeriod): Pair<String, String> {
        val next = periods.getOrNull(periods.indexOf(period) + 1)?.validFrom
        return (period.validFrom ?: FIRST_DAY) to (endOf(period) ?: next?.let { Dates.plusDays(it, -1) } ?: LAST_DAY)
    }

    fun periodsIn(from: String, to: String): List<WorkPeriod> =
        periods.filter { period -> rangeOf(period).let { (first, last) -> first <= to && last >= from } }

    /** All periods with the employer of [day]. Several if e.g. the hours changed. */
    fun employmentAt(day: String): List<WorkPeriod> {
        val index = periods.indexOf(settingsAt(day))
        val start = (index downTo 1).firstOrNull { periods[it].isNewEmployer } ?: 0
        val end = (index + 1..periods.lastIndex).firstOrNull { periods[it].isNewEmployer } ?: periods.size
        return periods.subList(start, end)
    }

    fun rangeOf(periods: List<WorkPeriod>): Pair<String, String> = rangeOf(periods.first()).first to rangeOf(periods.last()).second

    fun rangeLabel(period: WorkPeriod): String = rangeLabel(listOf(period))

    fun rangeLabel(periods: List<WorkPeriod>): String {
        val from = periods.first().validFrom?.let(TimeUtils::formatShortDate)
        val until = rangeOf(periods).second.takeIf { it != LAST_DAY }?.let(TimeUtils::formatShortDate)
        return when {
            from != null && until != null -> "$from – $until"
            from != null -> "Ab $from"
            until != null -> "Bis $until"
            else -> "Von Anfang an"
        }
    }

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

    private companion object {
        const val FIRST_DAY = "1900-01-01"
        const val LAST_DAY = "2100-12-31"
    }
}
