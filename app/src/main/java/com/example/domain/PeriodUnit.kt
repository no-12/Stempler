package com.example.domain

import java.text.SimpleDateFormat
import java.util.GregorianCalendar
import java.util.Locale

/** Length of the periods to look at. Any day stands for the period it lies in. */
enum class PeriodUnit(val previous: String, val next: String) {
    WEEK("Vorherige Woche", "Nächste Woche"),
    MONTH("Vorheriger Monat", "Nächster Monat"),
    YEAR("Vorheriges Jahr", "Nächstes Jahr");

    /** First and last day of the week, month or year [date] lies in. */
    fun rangeAt(date: String): Pair<String, String> = when (this) {
        WEEK -> WorkBalance.weekRange(date)
        MONTH -> WorkBalance.monthRange(yearOf(date), monthOf(date))
        YEAR -> WorkBalance.yearRange(yearOf(date))
    }

    /** A day in the previous or next period. In the current month it is [today], so that its week is shown next. */
    fun move(date: String, step: Int, today: String): String {
        if (this == WEEK) return WorkBalance.plusDays(date, step * 7)
        val months = yearOf(date) * 12 + monthOf(date) - 1 + step * (if (this == YEAR) 12 else 1)
        val (first, last) = WorkBalance.monthRange(months / 12, months % 12 + 1)
        return if (today in first..last) today else first
    }

    fun titleAt(date: String): String = when (this) {
        WEEK -> "KW ${WorkBalance.weekNumber(date)}"
        MONTH -> SimpleDateFormat("MMMM yyyy", Locale.GERMAN)
            .format(GregorianCalendar(yearOf(date), monthOf(date) - 1, 1).time)
        YEAR -> date.take(4)
    }
}

private fun yearOf(date: String) = date.take(4).toInt()
private fun monthOf(date: String) = date.substring(5, 7).toInt()
