package net.no_12.stempler.domain

import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.data.model.LeftoverExpiry
import net.no_12.stempler.util.Dates

/**
 * Vacation of one year in days.
 *
 * @property fromPeriods earned according to the working time periods
 * @property extra entered by the user, may be negative
 * @property leftover carried over from the year before, including days that expired meanwhile
 * @property leftoverUntil last day ("yyyy-MM-dd") to take the leftover days, null if they do not expire
 * @property openLeftover leftover days that are not taken yet and will still expire on [leftoverUntil]
 * @property expired leftover days that were not taken in time
 * @property isPreliminary the year before is not over, so [leftover] can still change
 */
data class VacationAccount(
    val fromPeriods: Double,
    val extra: Double,
    val leftover: Double,
    val leftoverUntil: String?,
    val openLeftover: Double,
    val expired: Double,
    val isPreliminary: Boolean,
    val taken: Double
) {
    val total: Double get() = fromPeriods + extra + leftover - expired
    val remaining: Double get() = total - taken
}

/**
 * Carries unused vacation over to the next year. Vacation uses up leftover days first.
 *
 * @param firstYear year of the first entry; vacation of earlier years is unknown, so nothing is carried over from there
 */
class VacationAccounts(
    private val schedule: WorkSchedule = WorkSchedule(),
    private val extraDays: Map<Int, Double> = emptyMap(),
    private val absences: List<Absence> = emptyList(),
    private val firstYear: Int? = null,
    private val today: String = Dates.today()
) {
    private val currentYear = Dates.yearOf(today)
    private val accounts = mutableMapOf<Int, VacationAccount>()

    fun of(year: Int): VacationAccount = accounts.getOrPut(year) { calculate(year) }

    private fun calculate(year: Int): VacationAccount {
        val (from, to) = Dates.yearRange(year)
        // The rule that applied when the year before ended
        val expiry = schedule.settingsAt(Dates.yearRange(year - 1).second).leftoverExpiry
        val until = LeftoverExpiry.dateIn(year, expiry)
        val isCarriedOver = firstYear != null && year > firstYear && year <= currentYear + 1 &&
            expiry != LeftoverExpiry.YEAR_END
        val leftover = if (isCarriedOver) unusedAtYearEnd(year - 1) else 0.0

        val takenInTime = if (leftover == 0.0) 0.0 else minOf(leftover, daysTaken(from, until ?: to))
        val isOver = until != null && until < today
        return VacationAccount(
            fromPeriods = schedule.vacationEntitlement(year),
            extra = extraDays[year] ?: 0.0,
            leftover = leftover,
            leftoverUntil = until,
            openLeftover = if (until == null || isOver) 0.0 else leftover - takenInTime,
            expired = if (isOver) leftover - takenInTime else 0.0,
            isPreliminary = year > currentYear,
            taken = daysTaken(from, to)
        )
    }

    /** More vacation than allowed is not charged to the next year. */
    private fun unusedAtYearEnd(year: Int): Double =
        of(year).let { it.remaining - it.openLeftover }.coerceAtLeast(0.0)

    private fun daysTaken(from: String, to: String) =
        WorkBalance.absenceDays(absences, AbsenceType.URLAUB, schedule, from, to)
}
