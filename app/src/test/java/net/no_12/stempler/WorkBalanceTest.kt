package net.no_12.stempler

import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.data.model.FederalState
import net.no_12.stempler.data.model.RoundingMode
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.util.Dates
import net.no_12.stempler.util.TimeUtils
import net.no_12.stempler.domain.WorkBalance
import net.no_12.stempler.domain.WorkSchedule

/** June 2026 starts on a Monday and contains no nationwide holiday. */
class WorkBalanceTest {

    private val fullTime = WorkSchedule()
    private val june = Dates.monthRange(YearMonth.of(2026, 6))

    private fun work(date: String, hours: Int) =
        WorkSession(date = date, startTimeMillis = 0, endTimeMillis = hours * 3_600_000L, locationId = 1)

    private fun days(absences: List<Absence>, schedule: WorkSchedule) = absences.sumOf { WorkBalance.absenceDays(it, schedule) }

    private fun balance(
        sessions: List<WorkSession>,
        absences: List<Absence> = emptyList(),
        today: String,
        range: Pair<String, String> = june,
        schedule: WorkSchedule = fullTime
    ) = WorkBalance.calculate(sessions, absences, schedule, range.first, range.second, today, now = System.currentTimeMillis())

    @Test
    fun `future days are not due`() {
        val result = balance(listOf(work("2026-06-01", 9), work("2026-06-02", 8)), today = "2026-06-03")
        assertEquals(16.0, result.targetHours, 0.0)
        assertEquals(1.0, result.overtimeHours, 0.0)
        assertEquals("2026-06-02", result.countedUntil)
    }

    @Test
    fun `today counts only after clocking out`() {
        val yesterday = work("2026-06-01", 8)
        val running = work("2026-06-02", 1).copy(endTimeMillis = null)
        assertEquals(0.0, balance(listOf(yesterday, running), today = "2026-06-02").overtimeHours, 0.0)
        assertEquals(2.0, balance(listOf(yesterday, work("2026-06-02", 10)), today = "2026-06-02").overtimeHours, 0.0)
    }

    @Test
    fun `days before the first session are not due`() {
        val year = Dates.yearRange(2026)
        val result = balance(listOf(work("2026-06-01", 8)), today = "2026-06-02", range = year)
        assertEquals(8.0, result.targetHours, 0.0)
        assertEquals(0.0, result.overtimeHours, 0.0)
    }

    @Test
    fun `nothing recorded means no balance`() {
        val result = balance(emptyList(), today = "2026-06-15")
        assertEquals(0.0, result.overtimeHours, 0.0)
        assertNull(result.countedUntil)
    }

    @Test
    fun `missing days count as minus`() {
        assertEquals(-8.0, balance(listOf(work("2026-06-01", 8)), today = "2026-06-03").overtimeHours, 0.0)
    }

    @Test
    fun `every absence type is credited and overlaps count once`() {
        val sessions = listOf(work("2026-06-01", 8))
        AbsenceType.values().forEach { type ->
            val absences = absences("2026-06-02", "2026-06-05", type) + absences("2026-06-05", "2026-06-05")
            assertEquals(0.0, balance(sessions, absences, "2026-06-08").overtimeHours, 0.0)
        }
        val half = absences("2026-06-02", "2026-06-02", half = true)
        assertEquals(0.0, balance(sessions + work("2026-06-02", 4), half, "2026-06-03").overtimeHours, 0.0)
    }

    @Test
    fun `part time absences only credit own work days`() {
        val partTime = WorkSchedule(listOf(WorkPeriod(regularWorkDaysCsv = "1,2,3")))
        val result = balance(
            listOf(work("2026-06-01", 8)), absences("2026-06-02", "2026-06-07"), "2026-06-08", schedule = partTime
        )
        assertEquals(24.0, result.targetHours, 0.0)
        assertEquals(0.0, result.overtimeHours, 0.0)
    }

    @Test
    fun `absence days skip weekends, cover whole months and stop at the year end`() {
        assertEquals(10.0, days(absences("2026-06-01", "2026-06-12"), fullTime), 0.0)
        assertEquals(0.0, days(absences("2026-06-06", "2026-06-07"), fullTime), 0.0)
        // across the switch to daylight saving time
        assertEquals(2.0, days(absences("2026-03-27", "2026-03-30"), fullTime), 0.0)

        val sick = absences("2026-01-12", "2026-03-20", AbsenceType.KRANKHEIT)
        val (from, to) = Dates.monthRange(YearMonth.of(2026, 2))
        assertEquals(20.0, WorkBalance.absenceDays(sick, AbsenceType.KRANKHEIT, fullTime, from, to), 0.0)

        val turnOfYear = absences("2026-12-28", "2027-01-08")
        val (start, end) = Dates.yearRange(2026)
        assertEquals(4.0, WorkBalance.absenceDays(turnOfYear, AbsenceType.URLAUB, fullTime, start, end), 0.0)
    }

    @Test
    fun `public holidays are free`() {
        assertEquals(
            setOf(
                "2026-01-01", "2026-04-03", "2026-04-06", "2026-05-01", "2026-05-14",
                "2026-05-25", "2026-10-03", "2026-12-25", "2026-12-26"
            ),
            WorkBalance.publicHolidays(2026).keys
        )
        assertEquals(true, "2027-03-29" in WorkBalance.publicHolidays(2027))
        val may = Dates.monthRange(YearMonth.of(2026, 5))
        val result = balance(listOf(work("2026-04-30", 8)), today = "2026-05-02", range = may)
        assertEquals(0.0, result.overtimeHours, 0.0)
    }

    @Test
    fun `dates without leading zeros are counted`() {
        assertEquals(0.0, balance(listOf(work("2026-6-1", 8)), today = "2026-06-02").overtimeHours, 0.0)
    }

    @Test
    fun `regional holidays depend on the federal state`() {
        fun regional(state: FederalState) =
            WorkBalance.publicHolidays(2026, state).keys - WorkBalance.publicHolidays(2026).keys

        val expected = mapOf(
            "BW" to listOf("01-06", "06-04", "11-01"),
            "BY" to listOf("01-06", "06-04", "11-01"),
            "BE" to listOf("03-08"),
            "BB" to listOf("04-05", "05-24", "10-31"),
            "HB" to listOf("10-31"),
            "HH" to listOf("10-31"),
            "HE" to listOf("06-04"),
            "MV" to listOf("03-08", "10-31"),
            "NI" to listOf("10-31"),
            "NW" to listOf("06-04", "11-01"),
            "RP" to listOf("06-04", "11-01"),
            "SL" to listOf("06-04", "08-15", "11-01"),
            "SN" to listOf("10-31", "11-18"),
            "ST" to listOf("01-06", "10-31"),
            "SH" to listOf("10-31"),
            "TH" to listOf("09-20", "10-31")
        )
        assertEquals(
            expected.mapValues { (_, days) -> days.map { "2026-$it" }.toSet() },
            FederalState.values().associate { it.name to regional(it) }
        )
    }

    @Test
    fun `holidays only count since they were introduced`() {
        fun years(state: FederalState?, day: String) = (2015..2026).filter { "$it-$day" in WorkBalance.publicHolidays(it, state) }
        assertEquals((2019..2026).toList(), years(FederalState.BE, "03-08"))
        assertEquals((2023..2026).toList(), years(FederalState.MV, "03-08"))
        assertEquals((2019..2026).toList(), years(FederalState.TH, "09-20"))
        listOf(FederalState.HB, FederalState.HH, FederalState.NI, FederalState.SH).forEach {
            assertEquals((2017..2026).toList(), years(it, "10-31"))
        }
        assertEquals((2015..2026).toList(), years(FederalState.SN, "10-31"))
        assertEquals(listOf(2017), years(FederalState.BY, "10-31"))
        assertEquals(listOf(2017), years(null, "10-31"))
    }

    @Test
    fun `regional holiday has no target hours`() {
        val sessions = listOf(work("2026-06-03", 8)) // Corpus Christi is June 4th
        val bavaria = WorkSchedule(listOf(WorkPeriod(federalState = FederalState.BY)))
        assertEquals(0.0, balance(sessions, today = "2026-06-05", schedule = bavaria).overtimeHours, 0.0)
        assertEquals(-8.0, balance(sessions, today = "2026-06-05").overtimeHours, 0.0)
    }

    @Test
    fun `calendar shows work, absences on work days and holidays`() {
        val schedule = WorkSchedule(listOf(WorkPeriod(federalState = FederalState.BY)))
        val days = WorkBalance.calendarMonth(
            listOf(work("2026-06-01", 3), work("2026-06-01", 4)),
            absences("2026-06-02", "2026-06-08") + absences("2026-05-20", "2026-06-01", AbsenceType.KRANKHEIT, half = true),
            schedule, YearMonth.of(2026, 6), now = 0
        ).associateBy { it.date }

        assertEquals(30, days.size)
        val first = days.getValue("2026-06-01")
        assertEquals(1, first.dayOfWeek)
        assertEquals(420, first.workedMinutes)
        assertEquals(AbsenceType.KRANKHEIT, first.absences.single().type)
        assertEquals("Fronleichnam", days.getValue("2026-06-04").holiday)
        assertEquals(
            listOf("2026-06-02", "2026-06-03", "2026-06-05", "2026-06-08"),
            days.values.filter { day -> day.absences.any { it.type == AbsenceType.URLAUB } }.map { it.date }
        )
        assertNull(days.getValue("2026-06-02").workedMinutes)
    }

    private val fullTimeUntilJune9th = WorkPeriod(id = 1, roundingMode = RoundingMode.EXACT)
    private val partTimeFromJune10th = WorkPeriod(
        id = 2, validFrom = "2026-06-10", dailyTargetHours = 6.0, regularWorkDaysCsv = "1,2,3",
        roundingMode = RoundingMode.THIRTY_MIN, federalState = FederalState.BY, yearlyVacationAllowance = 18
    )

    @Test
    fun `every day uses the period it lies in`() {
        val schedule = WorkSchedule(listOf(partTimeFromJune10th, fullTimeUntilJune9th))
        fun minutes(date: String, minutes: Int) =
            WorkSession(date = date, startTimeMillis = 0, endTimeMillis = minutes * 60_000L, locationId = 1)

        val sessions = listOf(minutes("2026-06-09", 490), minutes("2026-06-10", 370))
        // Tuesday: 8 hours, exact. Wednesday: 6 hours, rounded. Thursday to Sunday: free.
        val result = balance(sessions, today = "2026-06-15", schedule = schedule)
        assertEquals(14.0, result.targetHours, 0.0)
        assertEquals(10 / 60.0, result.overtimeHours, 1e-6)

        // Friday the 5th still was a work day, Friday the 12th no longer is
        val vacation = absences("2026-06-05", "2026-06-12")
        assertEquals(4.0, days(vacation, schedule), 0.0)
        // Vacation is credited with the hours of the respective day: Mo, Tu 8 h, We 6 h
        val credited = balance(listOf(minutes("2026-06-05", 480)), absences("2026-06-08", "2026-06-10"), "2026-06-11", schedule = schedule)
        assertEquals(22.0, credited.creditedHours, 0.0)
        assertEquals(0.0, credited.overtimeHours, 0.0)

        // Corpus Christi on June 4th was before the move to Bavaria
        assertNull(schedule.holidayAt("2026-06-04"))
        assertEquals("Allerheiligen", schedule.holidayAt("2026-11-01"))
        val calendar = WorkBalance.calendarMonth(emptyList(), emptyList(), schedule, YearMonth.of(2026, 6), now = 0).associateBy { it.date }
        assertEquals(true, calendar.getValue("2026-06-05").isRegularWorkDay)
        assertEquals(false, calendar.getValue("2026-06-12").isRegularWorkDay)

        assertEquals(2, schedule.roundingModes("2026-06-01", "2026-06-30").size)
        assertEquals(setOf(RoundingMode.THIRTY_MIN), schedule.roundingModes("2026-07-01", "2026-07-31"))
    }

    @Test
    fun `nothing is due before the job started`() {
        val schedule = WorkSchedule(listOf(WorkPeriod(validFrom = "2026-06-10")))
        val result = balance(listOf(work("2026-06-08", 2)), today = "2026-06-11", schedule = schedule)
        assertEquals(8.0, result.targetHours, 0.0)
        assertEquals(-6.0, result.overtimeHours, 0.0)
        assertEquals(0.0, days(absences("2026-06-01", "2026-06-09"), schedule), 0.0)
    }

    @Test
    fun `nothing is due between the end of a period and the next one`() {
        val first = WorkPeriod(1, validFrom = "2026-01-01", roundingMode = RoundingMode.EXACT, validUntil = "2026-06-02")
        val second = WorkPeriod(2, validFrom = "2026-09-01", isNewEmployer = true)
        val schedule = WorkSchedule(listOf(first, second))
        val result = balance(listOf(work("2026-06-01", 9), work("2026-06-03", 1)), today = "2026-06-10", schedule = schedule)
        assertEquals(16.0, result.targetHours, 0.0)
        assertEquals(-6.0, result.overtimeHours, 0.0)
        assertEquals(0.0, days(absences("2026-06-03", "2026-08-31"), schedule), 0.0)
        assertEquals(listOf(first, null, second), listOf("2026-06-02", "2026-06-03", "2026-09-01").map(schedule::periodAt))
        assertEquals(RoundingMode.EXACT, schedule.roundingAt("2026-06-03"))
        assertEquals((6 + 4) * 2.5, schedule.vacationEntitlement("2026-01-01", "2026-12-31"), 0.0)
        assertEquals("2026-06-02", schedule.endOf(first))

        val overlapping = first.copy(validUntil = "2026-12-31")
        assertEquals(null, WorkSchedule(listOf(overlapping, second)).endOf(overlapping))
        assertEquals(second, WorkSchedule(listOf(overlapping, second)).periodAt("2026-10-01"))
    }

    @Test
    fun `vacation is earned month by month`() {
        fun entitlement(vararg periods: Pair<String?, Int>, year: Int = 2026) = WorkSchedule(
            periods.map { (from, days) -> WorkPeriod(validFrom = from, yearlyVacationAllowance = days) }
        ).vacationEntitlement("$year-01-01", "$year-12-31")

        assertEquals(30.0, entitlement(null to 30), 0.0)
        assertEquals(27.0, entitlement(null to 30, "2026-07-01" to 24), 0.0)
        assertEquals(27.5, entitlement(null to 30, "2026-07-02" to 24), 1e-9)
        assertEquals(24.0, entitlement(null to 30, "2026-07-01" to 24, year = 2027), 0.0)
        assertEquals(7.5, entitlement("2026-10-01" to 30), 0.0)
        assertEquals(0.0, entitlement("2026-10-01" to 30, year = 2025), 0.0)
        assertEquals("27,5", TimeUtils.formatDays(27.5))
        assertEquals("30", TimeUtils.formatDays(30.0))
    }

    @Test
    fun `summing up odd targets leaves no rest`() {
        val schedule = WorkSchedule(listOf(WorkPeriod(dailyTargetHours = 7.7, roundingMode = RoundingMode.EXACT)))
        val sessions = (1..5).map { WorkSession(date = "2026-06-0$it", startTimeMillis = 0, endTimeMillis = 462 * 60_000L, locationId = 1) }
        assertEquals("0,00 h", TimeUtils.formatDecimalHours(balance(sessions, today = "2026-06-06", schedule = schedule).overtimeHours))
    }

    @Test
    fun `sickness during a vacation does not use it up`() {
        fun vacationDays(sick: List<Absence>, vacation: List<Absence> = absences("2026-06-08", "2026-06-12")): Double {
            val all = vacation + sick
            val total = WorkBalance.absenceDays(all, AbsenceType.URLAUB, fullTime, june.first, june.second)
            assertEquals(total, vacation.sumOf { WorkBalance.absenceDays(it, fullTime, all) }, 0.0)
            return total
        }
        val sick = absences("2026-06-10", "2026-06-10", AbsenceType.KRANKHEIT)
        assertEquals(4.0, vacationDays(sick), 0.0)
        assertEquals(4.5, vacationDays(sick.map { it.copy(isHalfDay = true) }), 0.0)
        assertEquals(0.5, vacationDays(sick.map { it.copy(isHalfDay = true) }, absences("2026-06-10", "2026-06-10", half = true)), 0.0)
        val special = sick.map { it.copy(type = AbsenceType.SONDERURLAUB) }
        assertEquals(4.0, vacationDays(special), 0.0)
        assertEquals(4.0, vacationDays(sick + special), 0.0)
        assertEquals(1.0, WorkBalance.absenceDays(special.single(), fullTime, sick), 0.0)
        assertEquals(1.0, WorkBalance.absenceDays(sick.single(), fullTime, absences("2026-06-08", "2026-06-12")), 0.0)
    }
}
