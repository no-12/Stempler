package net.no_12.stempler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.data.model.LeftoverExpiry
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.domain.VacationAccounts
import net.no_12.stempler.domain.WorkSchedule

class VacationAccountsTest {

    private fun vacation(from: String, to: String = from, half: Boolean = false) =
        Absence(startDate = from, endDate = to, type = AbsenceType.URLAUB, isHalfDay = half)

    // 25 of 30 days in 2025: five weeks without a public holiday
    private val year2025 = listOf(vacation("2025-07-07", "2025-08-08"))

    private fun accounts(
        absences: List<Absence>,
        today: String,
        expiry: String? = LeftoverExpiry.DEFAULT,
        extra: Map<Int, Double> = emptyMap(),
        firstYear: Int? = 2025
    ) = VacationAccounts(WorkSchedule(listOf(WorkPeriod(leftoverExpiry = expiry))), extra, absences, firstYear, today)

    @Test
    fun `leftover days are used first and expire after the day`() {
        // Tu to Th in time, a week later in the year
        val absences = year2025 + vacation("2026-03-31", "2026-04-02") + vacation("2026-02-03", "2026-02-04") + vacation("2026-06-08", "2026-06-12")
        val before = accounts(absences, today = "2026-03-31").of(2026)
        assertEquals(5.0, before.leftover, 0.0)
        assertEquals("2026-03-31", before.leftoverUntil)
        assertEquals(2.0, before.openLeftover, 0.0)
        assertEquals(35.0, before.total, 0.0)
        assertEquals(25.0, before.remaining, 0.0)

        val after = accounts(absences, today = "2026-04-01").of(2026)
        assertEquals(2.0, after.expired, 0.0)
        assertEquals(0.0, after.openLeftover, 0.0)
        assertEquals(33.0, after.total, 0.0)
        assertEquals(23.0, after.remaining, 0.0)
        // Days that will expire are not carried over again
        listOf("2026-03-31", "2026-04-01").forEach {
            assertEquals(23.0, accounts(absences, today = it).of(2027).leftover, 0.0)
        }
    }

    @Test
    fun `leftover days can expire at the end of the year or never`() {
        val yearEnd = accounts(year2025, "2026-12-01", LeftoverExpiry.YEAR_END).of(2026)
        assertEquals(30.0, yearEnd.total, 0.0)
        assertEquals(0.0, yearEnd.leftover, 0.0)

        val never = accounts(year2025, "2027-12-01", expiry = null)
        assertEquals(35.0, never.of(2026).total, 0.0)
        assertNull(never.of(2026).leftoverUntil)
        assertEquals(65.0, never.of(2027).total, 0.0)
    }

    @Test
    fun `nothing is carried over from unknown or distant years`() {
        assertEquals(0.0, accounts(year2025, "2025-12-29").of(2025).leftover, 0.0)
        assertEquals(0.0, accounts(emptyList(), "2026-01-01", firstYear = null).of(2026).leftover, 0.0)
        val accounts = accounts(year2025, "2025-12-29")
        assertTrue(accounts.of(2026).isPreliminary)
        assertFalse(accounts.of(2025).isPreliminary)
        assertEquals(5.0, accounts.of(2026).leftover, 0.0)
        assertEquals(0.0, accounts.of(2027).leftover, 0.0)
    }

    @Test
    fun `extra and half days count, too much vacation is not charged to the next year`() {
        val half = year2025 + vacation("2025-09-01", half = true)
        assertEquals(6.5, accounts(half, "2026-01-01", extra = mapOf(2025 to 2.0)).of(2026).leftover, 0.0)
        assertEquals(0.0, accounts(half, "2026-01-01", extra = mapOf(2025 to -10.0)).of(2026).leftover, 0.0)
    }

    @Test
    fun `rule at the end of the year decides`() {
        val schedule = WorkSchedule(
            listOf(
                WorkPeriod(id = 1, leftoverExpiry = LeftoverExpiry.YEAR_END),
                WorkPeriod(id = 2, validFrom = "2025-12-01", leftoverExpiry = "02-29"),
                WorkPeriod(id = 3, validFrom = "2026-01-01", leftoverExpiry = null)
            )
        )
        val account = VacationAccounts(schedule, emptyMap(), year2025, 2025, "2026-01-01").of(2026)
        assertEquals(5.0, account.leftover, 0.0)
        assertEquals("2026-02-28", account.leftoverUntil)
        assertEquals("2028-02-29", LeftoverExpiry.dateIn(2028, "02-29"))
    }
}
