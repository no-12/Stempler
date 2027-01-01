package net.no_12.stempler.domain

import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.util.Dates
import net.no_12.stempler.util.TimeUtils
import java.time.YearMonth

enum class PeriodUnit(val previous: String, val next: String) {
    WEEK("Vorherige Woche", "Nächste Woche"),
    MONTH("Vorheriger Monat", "Nächster Monat"),
    YEAR("Vorheriges Jahr", "Nächstes Jahr");

    fun rangeAt(date: String): Pair<String, String> = when (this) {
        WEEK -> Dates.weekRange(date)
        MONTH -> Dates.monthRange(Dates.monthOf(date))
        YEAR -> Dates.yearRange(Dates.yearOf(date))
    }

    fun move(date: String, step: Int, today: String): String {
        if (this == WEEK) return Dates.plusDays(date, step * 7)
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

    fun titleAt(date: String): String = when (this) {
        WEEK -> "KW ${Dates.weekNumber(date)}"
        MONTH -> TimeUtils.formatMonth(Dates.monthOf(date))
        YEAR -> Dates.yearOf(date).toString()
    }
}

/** All years with entries, and at least the one of [shown], the current and the next year. */
fun selectableYears(sessions: List<WorkSession>, absences: List<Absence>, today: String, shown: String): IntRange {
    val dates = listOfNotNull(
        today, shown, sessions.minOfOrNull { it.date }, sessions.maxOfOrNull { it.date },
        absences.minOfOrNull { it.date }, absences.maxOfOrNull { it.date }
    )
    return Dates.yearOf(dates.min())..maxOf(Dates.yearOf(dates.max()), Dates.yearOf(today) + 1)
}
