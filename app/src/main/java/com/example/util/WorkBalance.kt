package com.example.util

import com.example.data.model.Absence
import com.example.data.model.AbsenceType
import com.example.data.model.UserProfile
import com.example.data.model.WorkSession
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Overtime and absence calculation. Dates are ISO strings ("yyyy-MM-dd"), so they can be
 * compared alphabetically.
 */
object WorkBalance {

    /**
     * @property targetHours hours due within the period up to [countedUntil]
     * @property creditedHours hours of [targetHours] covered by absences
     * @property countedUntil last day included in the balance, null if no day is due yet
     */
    data class Balance(
        val targetHours: Double,
        val creditedHours: Double,
        val overtimeHours: Double,
        val countedUntil: String?
    )

    /**
     * Balance = worked (rounded) + credited absences - target.
     *
     * Only days that are really due count: from the very first recorded session up to yesterday.
     * Today joins in once something was recorded and nobody is clocked in anymore, so that the
     * balance does not drop by a whole day every morning.
     */
    fun calculate(
        sessions: List<WorkSession>,
        absences: List<Absence>,
        profile: UserProfile,
        from: String,
        to: String,
        today: String = today()
    ): Balance {
        val sessionsByDate = sessions.groupBy { normalizeDate(it.date) ?: it.date }
        val firstSession = sessionsByDate.keys.minOrNull()
        val countToday = today in sessionsByDate && sessions.none { it.endTimeMillis == null }

        val dueDays = daysBetween(from, to).filter {
            firstSession != null && it >= firstSession && (it < today || (it == today && countToday))
        }

        val workDays = TimeUtils.parseWorkDaysCsv(profile.regularWorkDaysCsv)
        val targetDays = dueDays.filter { isWorkDay(it, workDays) }
        val normalizedAbsences = normalize(absences)

        val targetHours = targetDays.size * profile.dailyTargetHours
        val creditedHours = targetDays.sumOf { absentFraction(it, normalizedAbsences) } * profile.dailyTargetHours
        val workedMinutes = dueDays.sumOf { day ->
            sessionsByDate[day].orEmpty().sumOf {
                TimeUtils.roundMinutes(TimeUtils.calculateNetMinutes(it), profile.roundingMode)
            }
        }
        return Balance(
            targetHours = targetHours,
            creditedHours = creditedHours,
            overtimeHours = workedMinutes / 60.0 + creditedHours - targetHours,
            countedUntil = dueDays.lastOrNull()
        )
    }

    /** Absence days of [type] in the period. Only the user's work days count, no public holidays. */
    fun absenceDays(
        absences: List<Absence>,
        type: AbsenceType,
        profile: UserProfile,
        from: String,
        to: String
    ): Double {
        val ofType = normalize(absences.filter { it.type == type })
        if (ofType.isEmpty()) return 0.0
        val workDays = TimeUtils.parseWorkDaysCsv(profile.regularWorkDaysCsv)
        return daysBetween(from, to).filter { isWorkDay(it, workDays) }.sumOf { absentFraction(it, ofType) }
    }

    /** Length of a single absence in work days. */
    fun absenceDays(absence: Absence, profile: UserProfile): Double {
        val (normalized) = normalize(listOf(absence)).ifEmpty { return 0.0 }
        return absenceDays(listOf(normalized), absence.type, profile, normalized.startDate, normalized.endDate)
    }

    fun monthRange(year: Int, month: Int): Pair<String, String> {
        val lastDay = GregorianCalendar(year, month - 1, 1).getActualMaximum(Calendar.DAY_OF_MONTH)
        return isoDate(year, month, 1) to isoDate(year, month, lastDay)
    }

    fun yearRange(year: Int): Pair<String, String> = isoDate(year, 1, 1) to isoDate(year, 12, 31)

    fun today(): String = isoDate(Calendar.getInstance())

    /** Public holidays observed in all German federal states. */
    fun publicHolidays(year: Int): Set<String> =
        holidayCache.getOrPut(year) { calculatePublicHolidays(year) }

    private val holidayCache = ConcurrentHashMap<Int, Set<String>>()

    private fun calculatePublicHolidays(year: Int): Set<String> {
        // Gregorian Easter algorithm (Meeus/Jones/Butcher)
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val h = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30
        val l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = (h + l - 7 * m + 114) % 31 + 1

        fun easterPlus(days: Int) = isoDate(GregorianCalendar(year, month - 1, day + days))
        return setOf(
            isoDate(year, 1, 1), // Neujahr
            easterPlus(-2), // Karfreitag
            easterPlus(1), // Ostermontag
            isoDate(year, 5, 1), // Tag der Arbeit
            easterPlus(39), // Christi Himmelfahrt
            easterPlus(50), // Pfingstmontag
            isoDate(year, 10, 3), // Tag der Deutschen Einheit
            isoDate(year, 12, 25),
            isoDate(year, 12, 26)
        )
    }

    /** Overlapping absences never add up to more than one day. */
    private fun absentFraction(day: String, absences: List<Absence>): Double =
        absences.filter { day in it.startDate..it.endDate }
            .sumOf { if (it.isHalfDay) 0.5 else 1.0 }
            .coerceAtMost(1.0)

    private fun isWorkDay(day: String, workDays: Set<Int>): Boolean {
        val dayOfWeek = calendarOf(day).get(Calendar.DAY_OF_WEEK)
        val isoDayOfWeek = if (dayOfWeek == Calendar.SUNDAY) 7 else dayOfWeek - 1
        return isoDayOfWeek in workDays && day !in publicHolidays(day.take(4).toInt())
    }

    private fun daysBetween(from: String, to: String): List<String> {
        val calendar = calendarOf(from)
        return generateSequence(from) {
            calendar.add(Calendar.DAY_OF_MONTH, 1)
            isoDate(calendar)
        }.takeWhile { it <= to }.toList()
    }

    private fun normalize(absences: List<Absence>): List<Absence> = absences.mapNotNull {
        val start = normalizeDate(it.startDate) ?: return@mapNotNull null
        val end = normalizeDate(it.endDate) ?: return@mapNotNull null
        it.copy(startDate = start, endDate = end)
    }

    /** Dates are typed in freely, so "2026-1-5" may be stored as well. */
    private fun normalizeDate(date: String): String? {
        val parsed = try {
            SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(date)
        } catch (e: ParseException) {
            null
        } ?: return null
        return isoDate(Calendar.getInstance().apply { time = parsed })
    }

    private fun calendarOf(day: String): Calendar {
        val (year, month, dayOfMonth) = day.split("-").map { it.toInt() }
        return GregorianCalendar(year, month - 1, dayOfMonth)
    }

    private fun isoDate(calendar: Calendar): String = isoDate(
        calendar.get(Calendar.YEAR),
        calendar.get(Calendar.MONTH) + 1,
        calendar.get(Calendar.DAY_OF_MONTH)
    )

    private fun isoDate(year: Int, month: Int, day: Int): String =
        String.format(Locale.ROOT, "%04d-%02d-%02d", year, month, day)
}
