package net.no_12.stempler.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.ConcurrentHashMap
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.data.model.FederalState
import net.no_12.stempler.data.model.FederalState.*
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.util.Dates

enum class Holiday {
    NEW_YEAR, EPIPHANY, WOMENS_DAY, GOOD_FRIDAY, EASTER_SUNDAY, EASTER_MONDAY, LABOUR_DAY, LIBERATION_DAY, ASCENSION, WHIT_SUNDAY,
    WHIT_MONDAY, CORPUS_CHRISTI, UPRISING_DAY, ASSUMPTION, CHILDRENS_DAY, GERMAN_UNITY, REFORMATION, ALL_SAINTS, REPENTANCE,
    CHRISTMAS_DAY, SECOND_CHRISTMAS_DAY
}

data class CalendarDay(
    val date: String,
    val dayOfWeek: Int, // 1 = Monday .. 7 = Sunday
    val isRegularWorkDay: Boolean, // also on public holidays
    val holiday: Holiday?,
    val absences: List<Absence>,
    val workedMinutes: Int?,
    val isPlaceUnknown: Boolean
)

object WorkBalance {

    /** @property countedUntil last day included, null if no day is due yet */
    data class Balance(
        val workedHours: Double,
        val targetHours: Double,
        val creditedHours: Double,
        val overtimeHours: Double,
        val countedUntil: String?
    )

    /**
     * Rounded work + credited absences - target, from the first session up to yesterday. Today counts once it is
     * finished, otherwise the balance would drop by a day every morning.
     */
    fun calculate(
        sessions: List<WorkSession>,
        absences: List<Absence>,
        schedule: WorkSchedule,
        from: String,
        to: String,
        today: String,
        now: Long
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
            sessionsByDate[day].orEmpty().workedTime(schedule.roundingAt(day), now).roundedMinutes
        } / 60.0
        return Balance(
            workedHours = workedHours,
            targetHours = targetHours,
            creditedHours = creditedHours,
            overtimeHours = withoutRoundingNoise(workedHours + creditedHours - targetHours),
            countedUntil = dueDays.lastOrNull()
        )
    }

    fun creditedHours(day: String, ofDay: List<Absence>, schedule: WorkSchedule): Double =
        if (schedule.isWorkDay(day)) absentFraction(ofDay) * schedule.settingsAt(day).dailyTargetHours else 0.0

    /** Being sick or on special leave during a vacation does not use it up. */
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

    fun absenceDays(absence: Absence, schedule: WorkSchedule, others: List<Absence> = emptyList()): Double =
        absenceDays(listOf(absence) + others.filter { it.type != absence.type }, absence.type, schedule, absence.date, absence.date)

    /** Without holidays that only apply to some municipalities. */
    fun publicHolidays(year: Int, state: FederalState? = null): Map<String, Holiday> =
        holidayCache.getOrPut(year to state) { calculatePublicHolidays(year, state) }

    private val holidayCache = ConcurrentHashMap<Pair<Int, FederalState?>, Map<String, Holiday>>()

    private fun calculatePublicHolidays(year: Int, state: FederalState?): Map<String, Holiday> {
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
            put(date(1, 1), Holiday.NEW_YEAR)
            put(easterPlus(-2), Holiday.GOOD_FRIDAY)
            put(easterPlus(1), Holiday.EASTER_MONDAY)
            put(date(5, 1), Holiday.LABOUR_DAY)
            put(easterPlus(39), Holiday.ASCENSION)
            put(easterPlus(50), Holiday.WHIT_MONDAY)
            put(date(10, 3), Holiday.GERMAN_UNITY)
            put(date(12, 25), Holiday.CHRISTMAS_DAY)
            put(date(12, 26), Holiday.SECOND_CHRISTMAS_DAY)

            if (state in setOf(BW, BY, ST)) put(date(1, 6), Holiday.EPIPHANY)
            if ((state == BE && year >= 2019) || (state == MV && year >= 2023)) put(date(3, 8), Holiday.WOMENS_DAY)
            if (state == BB) {
                put(easterPlus(0), Holiday.EASTER_SUNDAY)
                put(easterPlus(49), Holiday.WHIT_SUNDAY)
            }
            if (state in setOf(BW, BY, HE, NW, RP, SL)) put(easterPlus(60), Holiday.CORPUS_CHRISTI)
            if (state == SL) put(date(8, 15), Holiday.ASSUMPTION)
            if (state == TH && year >= 2019) put(date(9, 20), Holiday.CHILDRENS_DAY)
            if (
                state in setOf(BB, MV, SN, ST, TH) || (state in setOf(HB, HH, NI, SH) && year >= 2018) ||
                year == 2017 // everywhere, for the 500th anniversary
            ) put(date(10, 31), Holiday.REFORMATION)
            if (state in setOf(BW, BY, NW, RP, SL)) put(date(11, 1), Holiday.ALL_SAINTS)
            if (state == SN) put(repentanceDay(year), Holiday.REPENTANCE)

            if (state == BE && year == 2025) put(date(5, 8), Holiday.LIBERATION_DAY)
            if (state == BE && year == 2028) put(date(6, 17), Holiday.UPRISING_DAY)
        }
    }

    /** Buß- und Bettag: the last Wednesday before November 23rd. */
    private fun repentanceDay(year: Int): String =
        LocalDate.of(year, 11, 23).with(TemporalAdjusters.previous(DayOfWeek.WEDNESDAY)).toString()

    private fun absentFraction(ofDay: List<Absence>?): Double =
        ofDay.orEmpty().sumOf { if (it.isHalfDay) 0.5 else 1.0 }.coerceAtMost(1.0)

    fun calendarMonth(
        sessions: List<WorkSession>,
        absences: List<Absence>,
        schedule: WorkSchedule,
        month: YearMonth,
        now: Long
    ): List<CalendarDay> {
        val (from, to) = Dates.monthRange(month)
        return calendarDays(sessions, absences, schedule, from, to, now)
    }

    fun calendarDays(
        sessions: List<WorkSession>,
        absences: List<Absence>,
        schedule: WorkSchedule,
        from: String,
        to: String,
        now: Long
    ): List<CalendarDay> {
        val sessionsByDate = sessions.groupBy { it.date }
        val absencesByDate = absences.groupBy { it.date }

        return Dates.daysBetween(from, to).map { day ->
            CalendarDay(
                date = day,
                dayOfWeek = Dates.dayOfWeek(day),
                isRegularWorkDay = schedule.isRegularWorkDay(day),
                holiday = schedule.holidayAt(day),
                absences = if (schedule.isWorkDay(day)) absencesByDate[day].orEmpty() else emptyList(),
                workedMinutes = sessionsByDate[day]?.sumOf { it.netMinutes(now) },
                isPlaceUnknown = sessionsByDate[day].orEmpty().any { it.locationId == null }
            )
        }
    }

    /** Adding up targets like 7.7 hours must not show as "-0,00". */
    internal fun withoutRoundingNoise(hours: Double): Double = Math.round(hours * 1e6) / 1e6
}
