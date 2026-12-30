package com.example.util

import com.example.data.model.Absence
import com.example.data.model.AbsenceType
import com.example.data.model.FederalState
import com.example.data.model.FederalState.*
import com.example.data.model.WorkSession
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** @property workedMinutes net working time, null if nothing was recorded */
data class CalendarDay(
    val date: String,
    val dayOfWeek: Int, // 1 = Monday .. 7 = Sunday
    val isRegularWorkDay: Boolean, // work day in the profile, even if it is a public holiday
    val holiday: String?,
    val absences: List<Absence>,
    val workedMinutes: Int?
)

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
        schedule: WorkSchedule,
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

        val targetDays = dueDays.filter { schedule.isWorkDay(it) }
        fun target(day: String) = schedule.settingsAt(day).dailyTargetHours
        val normalizedAbsences = normalize(absences)

        val targetHours = targetDays.sumOf { target(it) }
        val creditedHours = targetDays.sumOf { absentFraction(it, normalizedAbsences) * target(it) }
        val workedMinutes = dueDays.sumOf { day ->
            sessionsByDate[day].orEmpty().sumOf {
                TimeUtils.roundMinutes(TimeUtils.calculateNetMinutes(it), schedule.roundingAt(day))
            }
        }
        return Balance(
            targetHours = targetHours,
            creditedHours = creditedHours,
            overtimeHours = withoutRoundingNoise(workedMinutes / 60.0 + creditedHours - targetHours),
            countedUntil = dueDays.lastOrNull()
        )
    }

    /**
     * Absence days of [type] in the period. Only the user's work days count, no public holidays.
     * Being sick during a vacation does not use it up.
     */
    fun absenceDays(
        absences: List<Absence>,
        type: AbsenceType,
        schedule: WorkSchedule,
        from: String,
        to: String
    ): Double {
        val ofType = normalize(absences.filter { it.type == type })
        if (ofType.isEmpty()) return 0.0
        val sickLeave = if (type == AbsenceType.URLAUB) {
            normalize(absences.filter { it.type == AbsenceType.KRANKHEIT })
        } else emptyList()
        return daysBetween(from, to).filter { schedule.isWorkDay(it) }.sumOf { day ->
            minOf(absentFraction(day, ofType), 1.0 - absentFraction(day, sickLeave))
        }
    }

    /** Length of a single absence in work days. [others] are needed for sickness during a vacation. */
    fun absenceDays(absence: Absence, schedule: WorkSchedule, others: List<Absence> = emptyList()): Double {
        val (normalized) = normalize(listOf(absence)).ifEmpty { return 0.0 }
        return absenceDays(listOf(normalized) + others.filter { it.type != absence.type }, absence.type, schedule, normalized.startDate, normalized.endDate)
    }

    fun monthRange(year: Int, month: Int): Pair<String, String> {
        val lastDay = GregorianCalendar(year, month - 1, 1).getActualMaximum(Calendar.DAY_OF_MONTH)
        return isoDate(year, month, 1) to isoDate(year, month, lastDay)
    }

    /** Monday to Sunday of the week [date] lies in. */
    fun weekRange(date: String): Pair<String, String> {
        val monday = plusDays(date, 1 - dayOfWeek(date))
        return monday to plusDays(monday, 6)
    }

    /** Calendar week as used in Germany (ISO 8601). */
    fun weekNumber(date: String): Int = calendarOf(date).apply {
        firstDayOfWeek = Calendar.MONDAY
        minimalDaysInFirstWeek = 4
    }.get(Calendar.WEEK_OF_YEAR)

    fun plusDays(date: String, days: Int): String =
        isoDate(calendarOf(date).apply { add(Calendar.DAY_OF_MONTH, days) })

    fun yearRange(year: Int): Pair<String, String> = isoDate(year, 1, 1) to isoDate(year, 12, 31)

    fun today(): String = isoDate(Calendar.getInstance())

    /**
     * Date and name of the public holidays observed in all of Germany plus, if given, those of the federal [state].
     * Holidays that only apply to some municipalities are not included.
     */
    fun publicHolidays(year: Int, state: FederalState? = null): Map<String, String> =
        holidayCache.getOrPut(year to state) { calculatePublicHolidays(year, state) }

    private val holidayCache = ConcurrentHashMap<Pair<Int, FederalState?>, Map<String, String>>()

    private fun calculatePublicHolidays(year: Int, state: FederalState?): Map<String, String> {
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

        return buildMap {
            put(date(1, 1), "Neujahr")
            put(easterPlus(-2), "Karfreitag")
            put(easterPlus(1), "Ostermontag")
            put(date(5, 1), "Tag der Arbeit")
            put(easterPlus(39), "Christi Himmelfahrt")
            put(easterPlus(50), "Pfingstmontag")
            put(date(10, 3), "Tag der Deutschen Einheit")
            put(date(12, 25), "1. Weihnachtstag")
            put(date(12, 26), "2. Weihnachtstag")

            if (state in setOf(BW, BY, ST)) put(date(1, 6), "Heilige Drei Könige")
            if (state in setOf(BE, MV)) put(date(3, 8), "Internationaler Frauentag")
            if (state == BB) {
                put(easterPlus(0), "Ostersonntag")
                put(easterPlus(49), "Pfingstsonntag")
            }
            if (state in setOf(BW, BY, HE, NW, RP, SL)) put(easterPlus(60), "Fronleichnam")
            if (state == SL) put(date(8, 15), "Mariä Himmelfahrt")
            if (state == TH) put(date(9, 20), "Weltkindertag")
            if (state in setOf(BB, HB, HH, MV, NI, SN, ST, SH, TH)) put(date(10, 31), "Reformationstag")
            if (state in setOf(BW, BY, NW, RP, SL)) put(date(11, 1), "Allerheiligen")
            if (state == SN) put(repentanceDay(year), "Buß- und Bettag")

            // One-off holidays in Berlin
            if (state == BE && year == 2025) put(date(5, 8), "Tag der Befreiung")
            if (state == BE && year == 2028) put(date(6, 17), "Jahrestag des Volksaufstands")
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

    /** All days of a month with what happened on them, for the calendar view. */
    fun calendarMonth(
        sessions: List<WorkSession>,
        absences: List<Absence>,
        schedule: WorkSchedule,
        year: Int,
        month: Int
    ): List<CalendarDay> {
        val (from, to) = monthRange(year, month)
        return calendarDays(sessions, absences, schedule, from, to)
    }

    /** All days of a period with what happened on them. */
    fun calendarDays(
        sessions: List<WorkSession>,
        absences: List<Absence>,
        schedule: WorkSchedule,
        from: String,
        to: String
    ): List<CalendarDay> {
        val sessionsByDate = sessions.groupBy { it.date }
        val normalizedAbsences = normalize(absences)

        return daysBetween(from, to).map { day ->
            CalendarDay(
                date = day,
                dayOfWeek = dayOfWeek(day),
                isRegularWorkDay = schedule.isRegularWorkDay(day),
                holiday = schedule.holidayAt(day),
                // As in the statistics, absences only count on work days
                absences = if (schedule.isWorkDay(day)) {
                    normalizedAbsences.filter { day in it.startDate..it.endDate }
                } else emptyList(),
                workedMinutes = sessionsByDate[day]?.sumOf { TimeUtils.calculateNetMinutes(it) }
            )
        }
    }

    /** 1 = Monday .. 7 = Sunday */
    internal fun dayOfWeek(day: String): Int {
        val dayOfWeek = calendarOf(day).get(Calendar.DAY_OF_WEEK)
        return if (dayOfWeek == Calendar.SUNDAY) 7 else dayOfWeek - 1
    }

    /** Adding up targets like 7.7 hours must not show as "-0,00". */
    private fun withoutRoundingNoise(hours: Double): Double = Math.round(hours * 1e6) / 1e6

    internal fun daysBetween(from: String, to: String): List<String> {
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

    /** Older versions accepted typed dates like "2026-1-5". */
    internal fun normalizeDate(date: String): String? {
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
