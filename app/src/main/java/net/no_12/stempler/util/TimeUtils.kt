package net.no_12.stempler.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

object TimeUtils {

    // java.time abbreviates differently depending on the Android version ("Mo.")
    private val DAYS_OF_WEEK = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")
    private val MONTHS = listOf("Jan", "Feb", "März", "Apr", "Mai", "Juni", "Juli", "Aug", "Sep", "Okt", "Nov", "Dez")

    private val time = formatter("HH:mm")
    private val date = formatter("dd.MM.yyyy")
    private val shortDate = formatter("dd.MM.yy")
    private val longDate = formatter("dd. MMMM yyyy")
    private val weekdayAndDate = formatter("EEEE, dd. MMMM yyyy")
    private val dayAndMonth = formatter("dd.MM.")
    private val month = formatter("MMMM yyyy")

    private fun formatter(pattern: String) = DateTimeFormatter.ofPattern(pattern, Locale.GERMAN)

    fun formatTime(millis: Long): String = time.format(localDateTime(millis))

    fun formatDate(millis: Long): String = date.format(localDateTime(millis))

    fun formatDateAndTime(millis: Long): String = "${formatDate(millis)}, ${formatTime(millis)}"

    /** E.g. "05. Januar 2026" */
    fun formatDateDisplay(date: String): String = longDate.format(LocalDate.parse(date))

    /** E.g. "Montag, 05. Januar 2026" */
    fun formatDateWithWeekday(date: String): String = weekdayAndDate.format(LocalDate.parse(date))

    /** E.g. "05.01.26" */
    fun formatShortDate(date: String): String = shortDate.format(LocalDate.parse(date))

    fun formatDayAndMonth(date: String): String = dayAndMonth.format(LocalDate.parse(date))

    fun formatMonth(month: YearMonth): String = this.month.format(month)

    fun formatMonthName(month: YearMonth): String = MONTHS[month.monthValue - 1]

    fun formatDayOfWeek(date: String): String = DAYS_OF_WEEK[LocalDate.parse(date).dayOfWeek.value - 1]

    fun formatDuration(totalMinutes: Int): String {
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return "${hours}h ${mins.toString().padStart(2, '0')}m"
    }

    fun formatDuration(hours: Double): String {
        val minutes = (hours * 60).roundToInt()
        return (if (minutes < 0) "−" else "") + formatDuration(abs(minutes))
    }

    /** E.g. "+2h 30m" */
    fun formatSignedDuration(hours: Double): String = (if (hours * 60 >= 0.5) "+" else "") + formatDuration(hours)

    /** "30" or "4:50" */
    fun formatPause(seconds: Int): String =
        "${seconds / 60}" + if (seconds % 60 == 0) "" else ":${(seconds % 60).toString().padStart(2, '0')}"

    /** E.g. "27,5" */
    fun formatNumber(value: Double): String = formatDecimal(value, maxDecimals = 2)

    /** E.g. "1 Tag" or "27,5 Tage" */
    fun formatDays(days: Double): String = "${formatNumber(days)} ${if (days == 1.0) "Tag" else "Tage"}"

    fun formatDays(days: Int): String = formatDays(days.toDouble())

    /** Not rounded, so that saving an untouched field keeps the value. */
    fun formatForInput(value: Double): String = formatDecimal(value, maxDecimals = 12)

    private fun formatDecimal(value: Double, maxDecimals: Int): String =
        DecimalFormat("0." + "#".repeat(maxDecimals), DecimalFormatSymbols(Locale.GERMAN)).format(value)

    fun parseWorkDaysCsv(csv: String): Set<Int> {
        return csv.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .toSet()
    }

    fun formatWorkDaysSummary(daysSet: Set<Int>): String {
        val days = daysSet.filter { it in 1..7 }.sorted()
        fun name(day: Int) = DAYS_OF_WEEK[day - 1]
        val isRange = days.size > 2 && days.last() - days.first() == days.size - 1
        return if (isRange) "${name(days.first())}–${name(days.last())}"
        else days.joinToString(", ") { name(it) }
    }
}

fun parseDecimal(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
