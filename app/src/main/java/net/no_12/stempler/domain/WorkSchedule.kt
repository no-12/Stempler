package net.no_12.stempler.domain

import net.no_12.stempler.data.model.RoundingMode
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.util.Dates
import net.no_12.stempler.util.TimeUtils
import java.time.YearMonth

/** All [WorkPeriod]s; answers which settings applied on a certain day ("yyyy-MM-dd"). */
data class WorkSchedule(private val unsorted: List<WorkPeriod> = listOf(WorkPeriod())) {

    init {
        require(unsorted.isNotEmpty()) { "At least one period is needed" }
    }

    /** Oldest first. */
    val periods: List<WorkPeriod> = unsorted.sortedBy { it.validFrom.orEmpty() }

    private val workDays = periods.associateWith { TimeUtils.parseWorkDaysCsv(it.regularWorkDaysCsv) }

    /** The period [day] lies in, or null before the start of the first one. */
    fun periodAt(day: String): WorkPeriod? = periods.lastOrNull { it.validFrom.orEmpty() <= day }

    /** Like [periodAt], but days before the start use the first period, e.g. for rounding. */
    fun settingsAt(day: String): WorkPeriod = periodAt(day) ?: periods.first()

    fun roundingAt(day: String): RoundingMode = settingsAt(day).roundingMode

    /** The rounding modes used in the given time, usually only one. */
    fun roundingModes(from: String, to: String): Set<RoundingMode> = settingsIn(from, to).map { it.roundingMode }.toSet()

    /** Whether a primary workplace is set for any part of the given time. */
    fun hasPrimaryWorkplace(from: String, to: String): Boolean = settingsIn(from, to).any { it.primaryWorkplaceId != null }

    private fun settingsIn(from: String, to: String): List<WorkPeriod> =
        listOf(settingsAt(from)) + periods.filter { it.validFrom.orEmpty() in from..to }

    fun holidayAt(day: String): String? =
        WorkBalance.publicHolidays(Dates.yearOf(day), settingsAt(day).federalState)[day]

    /** Regular work day, even if it is a public holiday. */
    fun isRegularWorkDay(day: String): Boolean =
        periodAt(day)?.let { Dates.dayOfWeek(day) in workDays.getValue(it) } ?: false

    /** Regular work day that is no public holiday; only these have target hours and use up vacation. */
    fun isWorkDay(day: String): Boolean = isRegularWorkDay(day) && holidayAt(day) == null

    /**
     * Vacation days of a whole year. Every month adds a twelfth of the yearly allowance that applies
     * on its first day; months before the first period do not count.
     */
    fun vacationEntitlement(year: Int): Double =
        (1..12).sumOf { month ->
            periodAt(Dates.monthRange(YearMonth.of(year, month)).first)?.yearlyVacationAllowance ?: 0
        } / 12.0
}
