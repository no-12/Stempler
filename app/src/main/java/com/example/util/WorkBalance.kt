package com.example.util

import com.example.data.model.Absence
import com.example.data.model.AbsenceType
import com.example.data.model.FederalState
import com.example.data.model.FederalState.*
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
        val targetDays = dueDays.filter { isWorkDay(it, workDays, profile.federalState) }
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
        return daysBetween(from, to).filter { isWorkDay(it, workDays, profile.federalState) }.sumOf { absentFraction(it, ofType) }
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

    /**
     * Public holidays observed in all of Germany plus, if given, those of the federal [state].
     * Holidays that only apply to some municipalities are not included.
     */
    fun publicHolidays(year: Int, state: FederalState? = null): Set<String> =
        holidayCache.getOrPut(year to state) { calculatePublicHolidays(year, state) }

    private val holidayCache = ConcurrentHashMap<Pair<Int, FederalState?>, Set<String>>()

    private fun calculatePublicHolidays(year: Int, state: FederalState?): Set<String> {
        // Gregorian Easter algorithm (Meeus/Jones/Butcher)
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val h = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30
        val l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = (h + l - 7 * m + 114) % 31 + 1

        fun date(month: Int, day: Int) = isoDate(year, month, day)
        fun easterPlus(days: Int) = isoDate(GregorianCalendar(year, month - 1, day + days))

        return buildSet {
            add(date(1, 1)) // Neujahr
            add(easterPlus(-2)) // Karfreitag
            add(easterPlus(1)) // Ostermontag
            add(date(5, 1)) // Tag der Arbeit
            add(easterPlus(39)) // Christi Himmelfahrt
            add(easterPlus(50)) // Pfingstmontag
            add(date(10, 3)) // Tag der Deutschen Einheit
            add(date(12, 25))
            add(date(12, 26))

            if (state in setOf(BW, BY, ST)) add(date(1, 6)) // Heilige Drei Könige
            if (state in setOf(BE, MV)) add(date(3, 8)) // Internationaler Frauentag
            if (state == BB) {
                add(easterPlus(0)) // Ostersonntag
                add(easterPlus(49)) // Pfingstsonntag
            }
            if (state in setOf(BW, BY, HE, NW, RP, SL)) add(easterPlus(60)) // Fronleichnam
            if (state == SL) add(date(8, 15)) // Mariä Himmelfahrt
            if (state == TH) add(date(9, 20)) // Weltkindertag
            if (state in setOf(BB, HB, HH, MV, NI, SN, ST, SH, TH)) add(date(10, 31)) // Reformationstag
            if (state in setOf(BW, BY, NW, RP, SL)) add(date(11, 1)) // Allerheiligen
            if (state == SN) add(repentanceDay(year))

            // One-off holidays in Berlin
            if (state == BE && year == 2025) add(date(5, 8))
            if (state == BE && year == 2028) add(date(6, 17))
        }
    }

    /** Buß- und Bettag: the last Wednesday before November 23rd. */
    private fun repentanceDay(year: Int): String {
        val calendar = GregorianCalendar(year, Calendar.NOVEMBER, 22)
        while (calendar.get(Calendar.DAY_OF_WEEK) != Calendar.WEDNESDAY) {
            calendar.add(Calendar.DAY_OF_MONTH, -1)
        }
        return isoDate(calendar)
    }

    /** Overlapping absences never add up to more than one day. */
    private fun absentFraction(day: String, absences: List<Absence>): Double =
        absences.filter { day in it.startDate..it.endDate }
            .sumOf { if (it.isHalfDay) 0.5 else 1.0 }
            .coerceAtMost(1.0)

    private fun isWorkDay(day: String, workDays: Set<Int>, state: FederalState?): Boolean {
        val dayOfWeek = calendarOf(day).get(Calendar.DAY_OF_WEEK)
        val isoDayOfWeek = if (dayOfWeek == Calendar.SUNDAY) 7 else dayOfWeek - 1
        return isoDayOfWeek in workDays && day !in publicHolidays(day.take(4).toInt(), state)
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
