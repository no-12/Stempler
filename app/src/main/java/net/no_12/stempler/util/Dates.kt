package net.no_12.stempler.util

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.time.temporal.IsoFields

/**
 * Calculates with dates as they are stored: ISO strings ("yyyy-MM-dd"), which can be compared
 * alphabetically. Periods are pairs of the first and the last day.
 */
object Dates {

    fun today(): String = LocalDate.now().toString()

    /** Whether [date] is an existing day like "2026-01-05". */
    fun isValid(date: String): Boolean = date.length == 10 && try {
        LocalDate.parse(date)
        true
    } catch (e: DateTimeException) {
        false
    }

    fun yearOf(date: String): Int = LocalDate.parse(date).year

    fun monthOf(date: String): YearMonth = YearMonth.from(LocalDate.parse(date))

    /** 1 = Monday .. 7 = Sunday */
    fun dayOfWeek(date: String): Int = LocalDate.parse(date).dayOfWeek.value

    /** Calendar week as used in Germany (ISO 8601). */
    fun weekNumber(date: String): Int = LocalDate.parse(date).get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)

    fun plusDays(date: String, days: Int): String = LocalDate.parse(date).plusDays(days.toLong()).toString()

    /** Monday to Sunday of the week [date] lies in. */
    fun weekRange(date: String): Pair<String, String> {
        val monday = plusDays(date, 1 - dayOfWeek(date))
        return monday to plusDays(monday, 6)
    }

    fun monthRange(month: YearMonth): Pair<String, String> = month.atDay(1).toString() to month.atEndOfMonth().toString()

    fun yearRange(year: Int): Pair<String, String> =
        monthRange(YearMonth.of(year, 1)).first to monthRange(YearMonth.of(year, 12)).second

    fun daysBetween(from: String, to: String): List<String> {
        val first = LocalDate.parse(from)
        return (0..ChronoUnit.DAYS.between(first, LocalDate.parse(to))).map { first.plusDays(it).toString() }
    }

    /** The date picker works with midnight in UTC. */
    fun toUtcMillis(date: String): Long = LocalDate.parse(date).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    fun fromUtcMillis(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()
}

/** Date and time on the clock of the user. */
fun localDateTime(millis: Long): LocalDateTime = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDateTime()

/** When the clock is set back, an hour happens twice. The second one is meant then. */
fun LocalDateTime.toMillis(): Long = atZone(ZoneId.systemDefault()).withLaterOffsetAtOverlap().toInstant().toEpochMilli()
