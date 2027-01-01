package net.no_12.stempler.domain

import java.io.Serializable
import net.no_12.stempler.data.model.FederalState
import net.no_12.stempler.data.model.MAX_PAID_OUT_HOURS
import net.no_12.stempler.data.model.RoundingMode
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.util.Dates
import net.no_12.stempler.util.TimeUtils
import net.no_12.stempler.util.parseDecimal

sealed interface PeriodError {
    data object StartTaken : PeriodError
    data class StartAfterNext(val next: String) : PeriodError
    data object EndBeforeStart : PeriodError
    data class EndAfterNext(val next: String) : PeriodError
}

/**
 * A period as it is being edited. Texts are kept as typed, their parsed values are null if invalid.
 *
 * @property extraDays extra vacation by year, null if it cannot be corrected here
 */
data class WorkPeriodInput(
    val validFrom: String?,
    val validUntil: String?,
    val hours: String,
    val workDays: Set<Int>,
    val roundingMode: RoundingMode,
    val federalState: FederalState?,
    val vacation: String,
    val leftoverExpiry: String?,
    val primaryWorkplaceId: Long?,
    val name: String,
    val isNewEmployer: Boolean,
    val paidOut: String,
    val extraDays: Map<Int, String>?
) : Serializable {
    val dailyTargetHours: Double? get() = parseDecimal(hours)?.takeIf { it > 0 && it <= 24 }

    val yearlyVacation: Int? get() = vacation.trim().toIntOrNull()?.takeIf { it in 0..366 }

    val paidOutHours: Double?
        get() = if (paidOut.isBlank()) 0.0 else parseDecimal(paidOut)?.takeIf { it in 0.0..MAX_PAID_OUT_HOURS }

    val areExtraDaysValid: Boolean get() = extraDays.orEmpty().values.all { parseExtraDays(it) != null }

    /** @param isFirst the first period must stay the first */
    fun startError(others: List<WorkPeriod>, isFirst: Boolean): PeriodError? {
        val next = others.mapNotNull { it.validFrom }.minOrNull().takeIf { isFirst }
        return when {
            others.any { it.validFrom == validFrom } -> PeriodError.StartTaken
            next != null && validFrom.orEmpty() > next -> PeriodError.StartAfterNext(next)
            else -> null
        }
    }

    fun endError(others: List<WorkPeriod>): PeriodError? {
        val next = nextStart(others)
        return when {
            validUntil == null -> null
            validUntil < validFrom.orEmpty() -> PeriodError.EndBeforeStart
            next != null && validUntil >= next -> PeriodError.EndAfterNext(next)
            else -> null
        }
    }

    /** The years that vacation can be corrected for. */
    fun years(others: List<WorkPeriod>, firstYear: Int?, currentYear: Int): IntRange {
        val start = validFrom?.let(Dates::yearOf) ?: minOf(firstYear ?: currentYear, currentYear)
        val end = (validUntil ?: nextStart(others)?.let { Dates.plusDays(it, -1) })?.let(Dates::yearOf)
        return start..(end ?: maxOf(start, currentYear + 1))
    }

    private fun nextStart(others: List<WorkPeriod>): String? =
        others.mapNotNull { it.validFrom }.filter { it > validFrom.orEmpty() }.minOrNull()

    /** Null while something is invalid. */
    fun applyTo(period: WorkPeriod, others: List<WorkPeriod>): WorkPeriod? {
        val isFirst = period.isFirstAmong(others)
        if (startError(others, isFirst) != null || endError(others) != null || workDays.isEmpty() || !areExtraDaysValid) return null
        return period.copy(
            validFrom = validFrom,
            validUntil = validUntil,
            dailyTargetHours = dailyTargetHours ?: return null,
            regularWorkDaysCsv = workDays.sorted().joinToString(","),
            roundingMode = roundingMode,
            federalState = federalState,
            yearlyVacationAllowance = yearlyVacation ?: return null,
            leftoverExpiry = leftoverExpiry,
            primaryWorkplaceId = primaryWorkplaceId,
            name = name.trim(),
            isNewEmployer = isNewEmployer && !isFirst,
            paidOutHours = paidOutHours ?: return null
        )
    }

    fun parsedExtraDays(): Map<Int, Double>? = extraDays?.mapValues { parseExtraDays(it.value) ?: 0.0 }

    companion object {
        fun from(period: WorkPeriod, extraDays: Map<Int, Double>?) = WorkPeriodInput(
            validFrom = period.validFrom,
            validUntil = period.validUntil,
            hours = TimeUtils.formatForInput(period.dailyTargetHours),
            workDays = TimeUtils.parseWorkDaysCsv(period.regularWorkDaysCsv),
            roundingMode = period.roundingMode,
            federalState = period.federalState,
            vacation = period.yearlyVacationAllowance.toString(),
            leftoverExpiry = period.leftoverExpiry,
            primaryWorkplaceId = period.primaryWorkplaceId,
            name = period.name,
            isNewEmployer = period.isNewEmployer,
            paidOut = if (period.paidOutHours == 0.0) "" else TimeUtils.formatForInput(period.paidOutHours),
            extraDays = extraDays?.mapValues { (_, days) -> (if (days > 0) "+" else "") + TimeUtils.formatForInput(days) }
        )

        fun parseExtraDays(text: String): Double? =
            if (text.isBlank()) 0.0 else parseDecimal(text)?.takeIf { it in -366.0..366.0 }
    }
}

/** Only the first period can have no start. A new one never is the first. */
fun WorkPeriod.isFirstAmong(others: List<WorkPeriod>): Boolean =
    id != 0L && others.none { it.validFrom.orEmpty() < validFrom.orEmpty() }
