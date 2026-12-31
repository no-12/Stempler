package net.no_12.stempler.domain

import net.no_12.stempler.util.Dates
import net.no_12.stempler.util.TimeUtils

/** Length of the periods to look at. Any day stands for the period it lies in. */
enum class PeriodUnit(val previous: String, val next: String) {
    WEEK("Vorherige Woche", "Nächste Woche"),
    MONTH("Vorheriger Monat", "Nächster Monat"),
    YEAR("Vorheriges Jahr", "Nächstes Jahr");

    /** First and last day of the week, month or year [date] lies in. */
    fun rangeAt(date: String): Pair<String, String> = when (this) {
        WEEK -> Dates.weekRange(date)
        MONTH -> Dates.monthRange(Dates.monthOf(date))
        YEAR -> Dates.yearRange(Dates.yearOf(date))
    }

    /** A day in the previous or next period. In the current month it is [today], so that its week is shown next. */
    fun move(date: String, step: Int, today: String): String {
        if (this == WEEK) return Dates.plusDays(date, step * 7)
        val month = Dates.monthOf(date)
        val (first, last) = Dates.monthRange(if (this == YEAR) month.plusYears(step.toLong()) else month.plusMonths(step.toLong()))
        return if (today in first..last) today else first
    }

    fun titleAt(date: String): String = when (this) {
        WEEK -> "KW ${Dates.weekNumber(date)}"
        MONTH -> TimeUtils.formatMonth(Dates.monthOf(date))
        YEAR -> Dates.yearOf(date).toString()
    }
}
