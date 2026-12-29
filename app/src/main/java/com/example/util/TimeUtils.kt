package com.example.util

import com.example.data.model.Absence
import com.example.data.model.AbsenceType
import com.example.data.model.RoundingMode
import com.example.data.model.UserProfile
import com.example.data.model.WorkLocation
import com.example.data.model.WorkSession
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

object TimeUtils {

    fun formatTime(millis: Long): String {
        val sdf = SimpleDateFormat("HH:mm", Locale.GERMAN)
        return sdf.format(Date(millis))
    }

    fun formatDate(millis: Long): String {
        val sdf = SimpleDateFormat("dd.MM.yyyy", Locale.GERMAN)
        return sdf.format(Date(millis))
    }

    fun formatDateDisplay(dateStr: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
            val formatter = SimpleDateFormat("dd. MMMM yyyy", Locale.GERMAN)
            val d = parser.parse(dateStr)
            if (d != null) formatter.format(d) else dateStr
        } catch (e: Exception) {
            dateStr
        }
    }

    fun formatShortDate(dateStr: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
            val formatter = SimpleDateFormat("dd.MM.yy", Locale.GERMAN)
            val d = parser.parse(dateStr)
            if (d != null) formatter.format(d) else dateStr
        } catch (e: Exception) {
            dateStr
        }
    }

    fun getDayOfWeekDisplay(dateStr: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
            val formatter = SimpleDateFormat("EEEE", Locale.GERMAN)
            val d = parser.parse(dateStr)
            if (d != null) formatter.format(d) else ""
        } catch (e: Exception) {
            ""
        }
    }

    /** Conversion for the date picker, which works with UTC midnight. */
    fun isoDateToUtcMillis(date: String): Long? = try {
        utcDateFormat().parse(date)?.time
    } catch (e: Exception) {
        null
    }

    fun utcMillisToIsoDate(millis: Long): String = utcDateFormat().format(Date(millis))

    private fun utcDateFormat() =
        SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }

    /**
     * Calculates net worked minutes for a session.
     */
    fun calculateNetMinutes(session: WorkSession, currentMillis: Long = System.currentTimeMillis()): Int {
        val endTime = session.endTimeMillis ?: currentMillis
        val rawMinutes = ((endTime - session.startTimeMillis) / 60000L).toInt().coerceAtLeast(0)
        
        var pause = session.pauseDurationMinutes
        if (session.currentPauseStartMillis != null) {
            // Measured up to the end of the session, a pause never outlasts it
            val ongoingPauseMinutes = ((endTime - session.currentPauseStartMillis) / 60000L).toInt().coerceAtLeast(0)
            pause += ongoingPauseMinutes
        }

        return (rawMinutes - pause).coerceAtLeast(0)
    }

    /**
     * Rounds minutes according to the specified RoundingMode.
     */
    fun roundMinutes(minutes: Int, mode: RoundingMode): Int {
        if (mode == RoundingMode.EXACT || mode.minutes <= 1) return minutes
        val step = mode.minutes.toDouble()
        return ((minutes / step).roundToInt() * mode.minutes).coerceAtLeast(0)
    }

    fun formatDuration(totalMinutes: Int): String {
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return "${hours}h ${mins.toString().padStart(2, '0')}m"
    }

    /** "30", "26,5" or "29,83": no more decimals than needed. */
    fun formatDays(days: Double): String =
        DecimalFormat("0.##", DecimalFormatSymbols(Locale.GERMAN)).format(days)

    fun formatDecimalHours(hours: Double): String {
        return String.format(Locale.GERMAN, "%.2f h", hours)
    }

    /**
     * Parses regular work days csv string (e.g. "1,2,3,4,5") into set of ISO integers.
     */
    fun parseWorkDaysCsv(csv: String): Set<Int> {
        return csv.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .toSet()
    }

    /**
     * Generates a readable name for days of week set (e.g. "Mo - Fr" or "Mo, Di, Do").
     */
    fun formatWorkDaysSummary(daysSet: Set<Int>): String {
        val names = mapOf(
            1 to "Mo", 2 to "Di", 3 to "Mi", 4 to "Do", 5 to "Fr", 6 to "Sa", 7 to "So"
        )
        val days = daysSet.filter { it in names }.sorted()
        val isRange = days.size > 2 && days.last() - days.first() == days.size - 1
        return if (isRange) "${names[days.first()]}–${names[days.last()]}"
        else days.joinToString(", ") { names.getValue(it) }
    }

    /** Whether [workplace] is a home location, i.e. needs no commute. */
    fun isHomeWorkplace(workplace: String, locations: List<WorkLocation>): Boolean =
        locations.firstOrNull { it.name == workplace }?.isHome ?: isHomeWorkplace(workplace)

    /** Guess by name, for recorded sessions whose location no longer exists. */
    fun isHomeWorkplace(workplace: String): Boolean {
        val name = workplace.lowercase(Locale.GERMAN).filter { it.isLetterOrDigit() }
        return name == "home" || name.contains("homeoffice") || name.contains("zuhause")
    }

    fun getTransportEmoji(transport: String?): String {
        return when (transport) {
            "Auto" -> "🚗"
            "Fahrrad" -> "🚲"
            "Öffentliche Verkehrsmittel" -> "🚆"
            else -> ""
        }
    }

    /**
     * Calculates distance in kilometers between two GPS coordinates using Android's distanceBetween.
     */
    fun calculateDistanceKm(
        lat1: Double?, lng1: Double?,
        lat2: Double?, lng2: Double?
    ): Double? {
        if (lat1 == null || lng1 == null || lat2 == null || lng2 == null) return null
        val results = FloatArray(1)
        android.location.Location.distanceBetween(lat1, lng1, lat2, lng2, results)
        return (results[0] / 1000.0)
    }

    fun formatDistanceKm(distanceKm: Double?): String {
        if (distanceKm == null) return "Keine GPS-Distanz"
        return String.format(Locale.GERMAN, "%.1f km von Home", distanceKm)
    }
}
