package com.example

import com.example.data.model.Absence
import com.example.data.model.AbsenceType
import com.example.data.model.UserProfile
import com.example.data.model.WorkSession
import com.example.util.WorkBalance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** June 2026 starts on a Monday and contains no nationwide holiday. */
class WorkBalanceTest {

    private val fullTime = UserProfile()
    private val june = WorkBalance.monthRange(2026, 6)

    private fun work(date: String, hours: Int) =
        WorkSession(date = date, startTimeMillis = 0, endTimeMillis = hours * 3_600_000L)

    private fun absence(start: String, end: String, type: AbsenceType = AbsenceType.URLAUB, half: Boolean = false) =
        Absence(startDate = start, endDate = end, type = type, isHalfDay = half)

    private fun balance(
        sessions: List<WorkSession>,
        absences: List<Absence> = emptyList(),
        today: String,
        range: Pair<String, String> = june,
        profile: UserProfile = fullTime
    ) = WorkBalance.calculate(sessions, absences, profile, range.first, range.second, today)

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
        val year = WorkBalance.yearRange(2026)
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
            val absences = listOf(absence("2026-06-02", "2026-06-05", type), absence("2026-06-05", "2026-06-05"))
            assertEquals(0.0, balance(sessions, absences, "2026-06-08").overtimeHours, 0.0)
        }
        val half = listOf(absence("2026-06-02", "2026-06-02", half = true))
        assertEquals(0.0, balance(sessions + work("2026-06-02", 4), half, "2026-06-03").overtimeHours, 0.0)
    }

    @Test
    fun `part time absences only credit own work days`() {
        val partTime = UserProfile(regularWorkDaysCsv = "1,2,3")
        val result = balance(
            listOf(work("2026-06-01", 8)), listOf(absence("2026-06-02", "2026-06-07")), "2026-06-08", profile = partTime
        )
        assertEquals(24.0, result.targetHours, 0.0)
        assertEquals(0.0, result.overtimeHours, 0.0)
    }

    @Test
    fun `absence days skip weekends, cover whole months and stop at the year end`() {
        assertEquals(10.0, WorkBalance.absenceDays(absence("2026-06-01", "2026-06-12"), fullTime), 0.0)
        assertEquals(0.0, WorkBalance.absenceDays(absence("2026-06-06", "2026-06-07"), fullTime), 0.0)
        // across the switch to daylight saving time
        assertEquals(2.0, WorkBalance.absenceDays(absence("2026-03-27", "2026-03-30"), fullTime), 0.0)

        val sick = listOf(absence("2026-01-12", "2026-03-20", AbsenceType.KRANKHEIT))
        val (from, to) = WorkBalance.monthRange(2026, 2)
        assertEquals(20.0, WorkBalance.absenceDays(sick, AbsenceType.KRANKHEIT, fullTime, from, to), 0.0)

        val turnOfYear = listOf(absence("2026-12-28", "2027-01-08"))
        val (start, end) = WorkBalance.yearRange(2026)
        assertEquals(4.0, WorkBalance.absenceDays(turnOfYear, AbsenceType.URLAUB, fullTime, start, end), 0.0)
    }

    @Test
    fun `public holidays are free`() {
        assertEquals(
            setOf(
                "2026-01-01", "2026-04-03", "2026-04-06", "2026-05-01", "2026-05-14",
                "2026-05-25", "2026-10-03", "2026-12-25", "2026-12-26"
            ),
            WorkBalance.publicHolidays(2026)
        )
        assertEquals(true, "2027-03-29" in WorkBalance.publicHolidays(2027))
        val may = WorkBalance.monthRange(2026, 5)
        val result = balance(listOf(work("2026-04-30", 8)), today = "2026-05-02", range = may)
        assertEquals(0.0, result.overtimeHours, 0.0)
    }

    @Test
    fun `dates without leading zeros are counted`() {
        assertEquals(0.0, balance(listOf(work("2026-6-1", 8)), today = "2026-06-02").overtimeHours, 0.0)
    }
}
