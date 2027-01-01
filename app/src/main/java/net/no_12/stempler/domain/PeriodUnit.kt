package net.no_12.stempler.domain

import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.util.Dates
import net.no_12.stempler.util.TimeUtils
import java.time.YearMonth

enum class PeriodUnit(val previous: String, val next: String) {
    WEEK("Vorherige Woche", "Nächste Woche"),
    MONTH("Vorheriger Monat", "Nächster Monat"),
    YEAR("Vorheriges Jahr", "Nächstes Jahr"),

    /** All the time with one employer, shown as "Gesamt". */
    EMPLOYMENT("Vorheriger Arbeitgeber", "Nächster Arbeitgeber");

    fun rangeAt(date: String, schedule: WorkSchedule): Pair<String, String> = when (this) {
        WEEK -> Dates.weekRange(date)
        MONTH -> Dates.monthRange(Dates.monthOf(date))
        YEAR -> Dates.yearRange(Dates.yearOf(date))
        EMPLOYMENT -> schedule.rangeOf(schedule.employmentAt(date))
    }

    fun move(date: String, step: Int, today: String, schedule: WorkSchedule): String {
        if (this == WEEK) return Dates.plusDays(date, step * 7)
        if (this == EMPLOYMENT) return schedule.neighbor(date, step)?.let { schedule.dayIn(it, today) } ?: date
        val month = Dates.monthOf(date)
        return dateIn(if (this == YEAR) month.plusYears(step.toLong()) else month.plusMonths(step.toLong()), today)
    }

    /** Returns [today] for the current month, so that its week is shown next. */
    fun dateIn(month: YearMonth, today: String): String = when {
        month == Dates.monthOf(today) -> today
        // The 4th is always in the first week that belongs mostly to the month
        this == WEEK -> month.atDay(4).toString()
        else -> month.atDay(1).toString()
    }

    fun canMove(date: String, step: Int, schedule: WorkSchedule): Boolean = this != EMPLOYMENT || schedule.neighbor(date, step) != null

    fun titleAt(date: String, schedule: WorkSchedule): String = when (this) {
        WEEK -> "KW ${Dates.weekNumber(date)}"
        MONTH -> TimeUtils.formatMonth(Dates.monthOf(date))
        YEAR -> Dates.yearOf(date).toString()
        EMPLOYMENT -> schedule.employmentAt(date).let { it.commonName() ?: schedule.rangeLabel(it) }
    }
}

/** Null without a name, or if the periods have different ones. */
internal fun List<WorkPeriod>.commonName(): String? = map { it.name }.distinct().singleOrNull()?.ifBlank { null }

private fun WorkSchedule.neighbor(date: String, step: Int): List<WorkPeriod>? {
    val current = employmentAt(date)
    val next = if (step < 0) periods.indexOf(current.first()) - 1 else periods.indexOf(current.last()) + 1
    return periods.getOrNull(next)?.let { employmentAt(it.validFrom ?: rangeOf(it).first) }
}

private fun WorkSchedule.dayIn(employment: List<WorkPeriod>, today: String): String =
    if (employmentAt(today) == employment) today else employment.first().validFrom ?: rangeOf(employment).second

/** All years with entries, and at least the one of [shown], the current and the next year. */
fun selectableYears(sessions: List<WorkSession>, absences: List<Absence>, today: String, shown: String): IntRange {
    val dates = listOfNotNull(
        today, shown, sessions.minOfOrNull { it.date }, sessions.maxOfOrNull { it.date },
        absences.minOfOrNull { it.date }, absences.maxOfOrNull { it.date }
    )
    return Dates.yearOf(dates.min())..maxOf(Dates.yearOf(dates.max()), Dates.yearOf(today) + 1)
}
