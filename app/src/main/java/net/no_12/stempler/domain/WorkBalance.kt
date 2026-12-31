package net.no_12.stempler.domain

import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.data.model.FederalState
import net.no_12.stempler.data.model.FederalState.*
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.util.Dates
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.ConcurrentHashMap

/** @property workedMinutes net working time, null if nothing was recorded */
data class CalendarDay(
    val date: String,
    val dayOfWeek: Int, // 1 = Monday .. 7 = Sunday
    val isRegularWorkDay: Boolean, // work day in the profile, even if it is a public holiday
    val holiday: String?,
    val absences: List<Absence>,
    val workedMinutes: Int?,
    val isPlaceUnknown: Boolean // of at least one session
)

/**
 * Overtime and absence calculation. Dates are ISO strings ("yyyy-MM-dd"), so they can be
 * compared alphabetically.
 */
object WorkBalance {

    /**
     * @property targetHours hours due within the period up to [countedUntil]
     * @property workedHours rounded hours worked on the counted days
     * @property creditedHours hours of [targetHours] covered by absences
     * @property countedUntil last day included in the balance, null if no day is due yet
     */
    data class Balance(
        val workedHours: Double,
        val targetHours: Double,
        val creditedHours: Double,
        val overtimeHours: Double,
        val countedUntil: String?
    )

    /**
     * Balance = worked (rounded) + credited absences - target.
     *
     * Only days that are really due count: from the very first recorded session up to yesterday.
     * Today joins in once something was recorded or the whole day is off, and nobody is clocked in
     * anymore, so that the balance does not drop by a whole day every morning.
     */
    fun calculate(
        sessions: List<WorkSession>,
        absences: List<Absence>,
        schedule: WorkSchedule,
        from: String,
        to: String,
        today: String = Dates.today()
    ): Balance {
        val sessionsByDate = sessions.groupBy { it.date }
        val firstSession = sessionsByDate.keys.minOrNull()
        val absencesByDate = absences.groupBy { it.date }
        val isOffToday = schedule.isWorkDay(today) && absentFraction(absencesByDate[today]) == 1.0
        val countToday = (today in sessionsByDate || isOffToday) && sessions.none { it.endTimeMillis == null }

        val dueDays = Dates.daysBetween(from, to).filter {
            firstSession != null && it >= firstSession && (it < today || (it == today && countToday))
        }

        val targetDays = dueDays.filter { schedule.isWorkDay(it) }
        val targetHours = targetDays.sumOf { schedule.settingsAt(it).dailyTargetHours }
        val creditedHours = targetDays.sumOf { creditedHours(it, absencesByDate[it].orEmpty(), schedule) }
        val workedHours = dueDays.sumOf { day ->
            sessionsByDate[day].orEmpty().workedTime(schedule.roundingAt(day)).roundedMinutes
        } / 60.0
        return Balance(
            workedHours = workedHours,
            targetHours = targetHours,
            creditedHours = creditedHours,
            overtimeHours = withoutRoundingNoise(workedHours + creditedHours - targetHours),
            countedUntil = dueDays.lastOrNull()
        )
    }

    /**
     * The balance of all time.
     *
     * @property since day of the first recorded session
     * @property until last day included
     */
    data class Total(val overtimeHours: Double, val since: String, val until: String)

    /** Null as long as no day is due. */
    fun total(sessions: List<WorkSession>, absences: List<Absence>, schedule: WorkSchedule, today: String): Total? {
        val since = sessions.minOfOrNull { it.date }?.takeIf { it <= today } ?: return null
        val balance = calculate(sessions, absences, schedule, since, today, today)
        return balance.countedUntil?.let { Total(balance.overtimeHours, since, until = it) }
    }

    /** Hours that the absences of a [day] count as if they had been worked. */
    fun creditedHours(day: String, ofDay: List<Absence>, schedule: WorkSchedule): Double =
        if (schedule.isWorkDay(day)) absentFraction(ofDay) * schedule.settingsAt(day).dailyTargetHours else 0.0

    /**
     * Absence days of [type] in the period. Only the user's work days count, no public holidays.
     * Being sick or on special leave during a vacation does not use it up.
     */
    fun absenceDays(
        absences: List<Absence>,
        type: AbsenceType,
        schedule: WorkSchedule,
        from: String,
        to: String
    ): Double {
        val absencesByDate = absences.filter { it.date in from..to }.groupBy { it.date }
        return absencesByDate.filterKeys { schedule.isWorkDay(it) }.values.sumOf { ofDay ->
            val (ofType, others) = ofDay.partition { it.type == type }
            minOf(absentFraction(ofType), if (type == AbsenceType.URLAUB) 1.0 - absentFraction(others) else 1.0)
        }
    }

    /** How much of a day a single absence counts. [others] are needed for other absences during a vacation. */
    fun absenceDays(absence: Absence, schedule: WorkSchedule, others: List<Absence> = emptyList()): Double =
        absenceDays(listOf(absence) + others.filter { it.type != absence.type }, absence.type, schedule, absence.date, absence.date)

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

        val easter = LocalDate.of(year, month, day)

        fun date(month: Int, day: Int) = LocalDate.of(year, month, day).toString()
        fun easterPlus(days: Long) = easter.plusDays(days).toString()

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
            if ((state == BE && year >= 2019) || (state == MV && year >= 2023)) put(date(3, 8), "Internationaler Frauentag")
            if (state == BB) {
                put(easterPlus(0), "Ostersonntag")
                put(easterPlus(49), "Pfingstsonntag")
            }
            if (state in setOf(BW, BY, HE, NW, RP, SL)) put(easterPlus(60), "Fronleichnam")
            if (state == SL) put(date(8, 15), "Mariä Himmelfahrt")
            if (state == TH && year >= 2019) put(date(9, 20), "Weltkindertag")
            if (
                state in setOf(BB, MV, SN, ST, TH) || (state in setOf(HB, HH, NI, SH) && year >= 2018) ||
                year == 2017 // everywhere, for the 500th anniversary
            ) put(date(10, 31), "Reformationstag")
            if (state in setOf(BW, BY, NW, RP, SL)) put(date(11, 1), "Allerheiligen")
            if (state == SN) put(repentanceDay(year), "Buß- und Bettag")

            // One-off holidays in Berlin
            if (state == BE && year == 2025) put(date(5, 8), "Tag der Befreiung")
            if (state == BE && year == 2028) put(date(6, 17), "Jahrestag des Volksaufstands")
        }
    }

    /** Buß- und Bettag: the last Wednesday before November 23rd. */
    private fun repentanceDay(year: Int): String =
        LocalDate.of(year, 11, 23).with(TemporalAdjusters.previous(DayOfWeek.WEDNESDAY)).toString()

    /** Several absences on the same day never add up to more than one day. */
    private fun absentFraction(ofDay: List<Absence>?): Double =
        ofDay.orEmpty().sumOf { if (it.isHalfDay) 0.5 else 1.0 }.coerceAtMost(1.0)

    /** All days of a month with what happened on them, for the calendar view. */
    fun calendarMonth(
        sessions: List<WorkSession>,
        absences: List<Absence>,
        schedule: WorkSchedule,
        month: YearMonth
    ): List<CalendarDay> {
        val (from, to) = Dates.monthRange(month)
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
        val absencesByDate = absences.groupBy { it.date }

        return Dates.daysBetween(from, to).map { day ->
            CalendarDay(
                date = day,
                dayOfWeek = Dates.dayOfWeek(day),
                isRegularWorkDay = schedule.isRegularWorkDay(day),
                holiday = schedule.holidayAt(day),
                // As in the statistics, absences only count on work days
                absences = if (schedule.isWorkDay(day)) absencesByDate[day].orEmpty() else emptyList(),
                workedMinutes = sessionsByDate[day]?.sumOf { it.netMinutes() },
                isPlaceUnknown = sessionsByDate[day].orEmpty().any { it.locationId == null }
            )
        }
    }

    /** Adding up targets like 7.7 hours must not show as "-0,00". */
    private fun withoutRoundingNoise(hours: Double): Double = Math.round(hours * 1e6) / 1e6
}
