package com.example.util

import com.example.data.model.Absence
import com.example.data.model.AbsenceType
import com.example.data.model.RoundingMode
import com.example.data.model.UserProfile
import com.example.data.model.WorkSession
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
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
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val formatter = SimpleDateFormat("dd. MMMM yyyy", Locale.GERMAN)
            val d = parser.parse(dateStr)
            if (d != null) formatter.format(d) else dateStr
        } catch (e: Exception) {
            dateStr
        }
    }

    fun formatShortDate(dateStr: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val formatter = SimpleDateFormat("dd.MM.yy", Locale.GERMAN)
            val d = parser.parse(dateStr)
            if (d != null) formatter.format(d) else dateStr
        } catch (e: Exception) {
            dateStr
        }
    }

    fun getDayOfWeekDisplay(dateStr: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val formatter = SimpleDateFormat("EEEE", Locale.GERMAN)
            val d = parser.parse(dateStr)
            if (d != null) formatter.format(d) else ""
        } catch (e: Exception) {
            ""
        }
    }

    /**
     * Calculates net worked minutes for a session.
     */
    fun calculateNetMinutes(session: WorkSession, currentMillis: Long = System.currentTimeMillis()): Int {
        val endTime = session.endTimeMillis ?: currentMillis
        val rawMinutes = ((endTime - session.startTimeMillis) / 60000L).toInt().coerceAtLeast(0)
        
        var pause = session.pauseDurationMinutes
        if (session.currentPauseStartMillis != null) {
            val ongoingPauseMinutes = ((currentMillis - session.currentPauseStartMillis) / 60000L).toInt().coerceAtLeast(0)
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

    fun formatDecimalHours(hours: Double): String {
        return String.format(Locale.GERMAN, "%.2f h", hours)
    }

    /**
     * Returns the number of regular work days in a given year and month (1-12)
     * based on user's regular workdays mask (e.g. "1,2,3,4,5" where 1=Mon, 7=Sun).
     */
    fun calculateTargetWorkDaysInMonth(
        year: Int,
        month: Int,
        regularWorkDaysSet: Set<Int>
    ): Int {
        val cal = Calendar.getInstance()
        cal.set(Calendar.YEAR, year)
        cal.set(Calendar.MONTH, month - 1)
        cal.set(Calendar.DAY_OF_MONTH, 1)

        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        var workDays = 0

        for (day in 1..daysInMonth) {
            cal.set(Calendar.DAY_OF_MONTH, day)
            // Calendar.DAY_OF_WEEK: Sunday=1, Monday=2 .. Saturday=7
            // Convert to ISO: Monday=1 .. Sunday=7
            val calDow = cal.get(Calendar.DAY_OF_WEEK)
            val isoDow = if (calDow == Calendar.SUNDAY) 7 else calDow - 1
            if (regularWorkDaysSet.contains(isoDow)) {
                workDays++
            }
        }
        return workDays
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
        return daysSet.sorted().mapNotNull { names[it] }.joinToString(", ")
    }

    fun isHomeWorkplace(workplace: String): Boolean {
        val lower = workplace.trim().lowercase(Locale.GERMAN)
        return lower == "home" || lower == "home office" || lower.contains("zuhause") || lower.contains("homeoffice")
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
