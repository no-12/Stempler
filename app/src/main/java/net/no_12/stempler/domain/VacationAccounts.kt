package net.no_12.stempler.domain

import kotlin.math.abs
import net.no_12.stempler.util.TimeUtils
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
 * @property leftover from the year before, negative if too much was taken
 * @property openLeftover not taken yet, expires on [leftoverUntil]
 * @property lostAtChange earned this year, but not taken before changing the employer, negative if too much was taken
 * @property openUntilChange the same for a change in the future, on [employerChange]
 * @property isPreliminary the year before is not over
 */
data class VacationAccount(
    val year: Int,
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
    val remaining: Double get() = WorkBalance.withoutRoundingNoise(total - taken)

    /** Ends with [remaining]. */
    val calculation: List<CalculationLine>
        get() = buildList {
            fun addDays(label: String, days: Double) {
                add(CalculationLine(label, TimeUtils.formatNumber(days)))
            }
            addDays("Aus Arbeitszeit", fromPeriods)
            if (leftover > 0) addDays("+ Resturlaub ${year - 1}" + if (isPreliminary) " (voraussichtlich)" else "", leftover)
            if (leftover < 0) addDays("− ${year - 1} zu viel genommen", -leftover)
            if (expired > 0) addDays("− Verfallen" + leftoverUntil?.let { " am ${TimeUtils.formatDayAndMonth(it)}" }.orEmpty(), expired)
            if (extra != 0.0) addDays("${if (extra > 0) "+" else "−"} Urlaubskorrektur", abs(extra))
            if (lostAtChange > 0) addDays("− Verloren beim Arbeitgeberwechsel", lostAtChange)
            if (lostAtChange < 0) addDays("+ Ausgleich beim Arbeitgeberwechsel", -lostAtChange)
            addDays("− Genommen oder geplant", taken)
            if (remaining < 0) addDays("= Zu viel genommen", -remaining) else addDays("= Rest", remaining)
        }
}

data class VacationPreview(val year: Int, val days: Double, val remaining: Double)

/**
 * Leftover days are used up first. Too much vacation is deducted from the next year and never expires.
 * Nothing is carried over from before [firstYear] or from one employer to the next. Extra days count only in years of their period.
 */
class VacationAccounts(
    private val schedule: WorkSchedule = WorkSchedule(),
    private val adjustments: List<VacationAdjustment> = emptyList(),
    private val absences: List<Absence> = emptyList(),
    val firstYear: Int? = null,
    private val today: String = Dates.today()
) {
    private val currentYear = Dates.yearOf(today)
    private val accounts = mutableMapOf<Int, VacationAccount>()

    fun of(year: Int): VacationAccount = accounts.getOrPut(year) { calculate(year) }

    /** By year. */
    fun extraDaysOf(period: WorkPeriod): Map<Int, Double> =
        adjustments.filter { it.periodId == period.id }.associate { it.year to it.days }

    private fun extraDays(from: String, to: String): Double =
        schedule.periodsIn(from, to).sumOf { extraDaysOf(it)[Dates.yearOf(from)] ?: 0.0 }

    /** What was left on the last day of a period that is over. */
    fun accountAtEnd(period: WorkPeriod): VacationAccount {
        val end = schedule.rangeOf(period).second
        val year = Dates.yearOf(end)
        return VacationAccounts(
            WorkSchedule(schedule.periods.takeWhile { it != period } + period.copy(validUntil = end)),
            adjustments,
            absences.filter { it.date <= end },
            firstYear,
            today = end
        ).of(year)
    }

    /** What [input] would change, by year. Empty if it takes no vacation. */
    fun preview(input: AbsenceInput): List<VacationPreview> {
        val added = input.toAbsences(schedule, absences)
        if (input.type != AbsenceType.URLAUB || added.isEmpty()) return emptyList()
        val years = Dates.yearOf(added.first().date)..Dates.yearOf(added.last().date)
        val after = VacationAccounts(schedule, adjustments, absences + added, minOf(firstYear ?: years.first, years.first), today)
        return years.map { VacationPreview(it, after.of(it).taken - of(it).taken, after.of(it).remaining) }.filter { it.days > 0 }
    }

    private fun calculate(year: Int): VacationAccount {
        val (from, to) = Dates.yearRange(year)
        // The rule at the end of the year before
        val expiry = schedule.settingsAt(Dates.yearRange(year - 1).second).leftoverExpiry
        val changes = schedule.employerChanges(from, to)
        val isCarriedOver = firstYear != null && year > firstYear && year <= currentYear + 1 && from !in changes
        val unusedBefore = if (isCarriedOver) unusedAtYearEnd(year - 1) else 0.0
        val leftover = if (expiry == LeftoverExpiry.YEAR_END) minOf(unusedBefore, 0.0) else unusedBefore
        val until = if (leftover < 0) null else listOfNotNull(LeftoverExpiry.dateIn(year, expiry), changes.firstOrNull()?.let { Dates.plusDays(it, -1) }).minOrNull()

        val takenInTime = if (leftover <= 0) leftover else minOf(leftover, daysTaken(from, until ?: to))
        val isOver = until != null && until < today
        val unused = unusedBefore(changes, from, takenInTime)
        val (past, future) = unused.entries.partition { it.key <= today }
        return VacationAccount(
            year = year,
            fromPeriods = schedule.vacationEntitlement(from, to),
            extra = extraDays(from, to),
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

    /** Days of this year by change of employer. [takenLeftover] days were carried over and used up before the first one. */
    private fun unusedBefore(changes: List<String>, yearStart: String, takenLeftover: Double): Map<String, Double> {
        var start = yearStart
        var leftover = takenLeftover
        return changes.filter { it > yearStart }.associateWith { change ->
            val end = Dates.plusDays(change, -1)
            val unused = schedule.vacationEntitlement(start, end) + extraDays(start, end) - (daysTaken(start, end) - leftover)
            start = change
            leftover = 0.0
            WorkBalance.withoutRoundingNoise(unused)
        }
    }

    private fun unusedAtYearEnd(year: Int): Double =
        WorkBalance.withoutRoundingNoise(of(year).let { it.remaining - it.openLeftover - it.openUntilChange })

    private fun daysTaken(from: String, to: String) =
        WorkBalance.absenceDays(absences, AbsenceType.URLAUB, schedule, from, to)
}
