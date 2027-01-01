package net.no_12.stempler.domain

import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.data.model.LeftoverExpiry
import net.no_12.stempler.data.model.VacationAdjustment
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.util.Dates

/**
 * In days.
 *
 * @property fromPeriods earned according to the working time periods
 * @property extra entered by the user, may be negative
 * @property openLeftover not taken yet, expires on [leftoverUntil]
 * @property lostAtChange earned this year, but not taken before changing the employer
 * @property openUntilChange the same for a change in the future, on [employerChange]
 * @property isPreliminary the year before is not over
 */
data class VacationAccount(
    val fromPeriods: Double,
    val extra: Double,
    val leftover: Double,
    val leftoverUntil: String?,
    val openLeftover: Double,
    val expired: Double,
    val lostAtChange: Double,
    val openUntilChange: Double,
    val employerChange: String?,
    val isPreliminary: Boolean,
    val taken: Double
) {
    val total: Double get() = fromPeriods + extra + leftover - expired - lostAtChange
    val remaining: Double get() = total - taken
}

/**
 * Leftover days are used up first. Nothing is carried over from before [firstYear] or from one employer to the next.
 * Too much vacation at the previous employer stays deducted in that year. Extra days count only in years of their period.
 */
class VacationAccounts(
    private val schedule: WorkSchedule = WorkSchedule(),
    private val adjustments: List<VacationAdjustment> = emptyList(),
    private val absences: List<Absence> = emptyList(),
    private val firstYear: Int? = null,
    private val today: String = Dates.today()
) {
    private val currentYear = Dates.yearOf(today)
    private val accounts = mutableMapOf<Int, VacationAccount>()

    fun of(year: Int): VacationAccount = accounts.getOrPut(year) { calculate(year) }

    /** For every period in this year. */
    fun extraDays(year: Int): Map<WorkPeriod, Double> = Dates.yearRange(year).let { (from, to) -> extraDays(from, to) }

    fun hasExtraDays(period: WorkPeriod): Boolean = adjustments.any { it.periodId == period.id }

    private fun extraDays(from: String, to: String): Map<WorkPeriod, Double> {
        val year = Dates.yearOf(from)
        return schedule.periodsIn(from, to).associateWith { period ->
            adjustments.firstOrNull { it.periodId == period.id && it.year == year }?.days ?: 0.0
        }
    }

    /** What was left on the last day of a period that is over. */
    fun remainingAtEnd(period: WorkPeriod): Double {
        val end = schedule.rangeOf(period).second
        val year = Dates.yearOf(end)
        return VacationAccounts(
            WorkSchedule(schedule.periods.takeWhile { it != period } + period.copy(validUntil = end)),
            adjustments,
            absences.filter { it.date <= end },
            firstYear,
            today = end
        ).of(year).remaining
    }

    private fun calculate(year: Int): VacationAccount {
        val (from, to) = Dates.yearRange(year)
        // The rule at the end of the year before
        val expiry = schedule.settingsAt(Dates.yearRange(year - 1).second).leftoverExpiry
        val changes = schedule.employerChanges(from, to)
        val until = listOfNotNull(LeftoverExpiry.dateIn(year, expiry), changes.firstOrNull()?.let { Dates.plusDays(it, -1) }).minOrNull()
        val isCarriedOver = firstYear != null && year > firstYear && year <= currentYear + 1 &&
            expiry != LeftoverExpiry.YEAR_END && from !in changes
        val leftover = if (isCarriedOver) unusedAtYearEnd(year - 1) else 0.0

        val takenInTime = if (leftover == 0.0) 0.0 else minOf(leftover, daysTaken(from, until ?: to))
        val isOver = until != null && until < today
        val unused = unusedBefore(changes, from, takenInTime)
        val (past, future) = unused.entries.partition { it.key <= today }
        return VacationAccount(
            fromPeriods = schedule.vacationEntitlement(from, to),
            extra = extraDays(from, to).values.sum(),
            leftover = leftover,
            leftoverUntil = until,
            openLeftover = if (until == null || isOver) 0.0 else leftover - takenInTime,
            expired = if (isOver) leftover - takenInTime else 0.0,
            lostAtChange = past.sumOf { it.value },
            openUntilChange = future.sumOf { it.value },
            employerChange = future.firstOrNull()?.key,
            isPreliminary = year > currentYear,
            taken = daysTaken(from, to)
        )
    }

    /** Days of this year by change of employer. [takenLeftover] days of the vacation before the first one were left over. */
    private fun unusedBefore(changes: List<String>, yearStart: String, takenLeftover: Double): Map<String, Double> {
        var start = yearStart
        var leftover = takenLeftover
        return changes.filter { it > yearStart }.associateWith { change ->
            val end = Dates.plusDays(change, -1)
            val unused = schedule.vacationEntitlement(start, end) + extraDays(start, end).values.sum() - (daysTaken(start, end) - leftover)
            start = change
            leftover = 0.0
            unused.coerceAtLeast(0.0)
        }
    }

    private fun unusedAtYearEnd(year: Int): Double =
        of(year).let { it.remaining - it.openLeftover - it.openUntilChange }.coerceAtLeast(0.0)

    private fun daysTaken(from: String, to: String) =
        WorkBalance.absenceDays(absences, AbsenceType.URLAUB, schedule, from, to)
}
