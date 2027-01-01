package net.no_12.stempler

import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.data.model.LeftoverExpiry
import net.no_12.stempler.data.model.VacationAdjustment
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.domain.AbsenceInput
import net.no_12.stempler.domain.VacationAccount
import net.no_12.stempler.domain.VacationAccounts
import net.no_12.stempler.domain.WorkSchedule
import net.no_12.stempler.ui.calculationTexts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VacationAccountsTest {

    private fun vacation(from: String, to: String = from, half: Boolean = false) =
        absences(from, to, AbsenceType.URLAUB, half)

    // 25 of 30 days in 2025: five weeks without a public holiday
    private val year2025 = vacation("2025-07-07", "2025-08-08")

    private fun accounts(
        absences: List<Absence>,
        today: String,
        expiry: String? = LeftoverExpiry.DEFAULT,
        extra: List<VacationAdjustment> = emptyList(),
        firstYear: Int? = 2025
    ) = VacationAccounts(WorkSchedule(listOf(WorkPeriod(leftoverExpiry = expiry))), extra, absences, firstYear, today)

    @Test
    fun `the calculation explains the days left`() {
        fun lines(account: VacationAccount) = account.calculationTexts.map { "${it.label.string}: ${it.value}" }
        val taken = vacation("2025-06-02", "2025-06-06") + vacation("2026-02-02", "2026-02-06")
        assertEquals(
            listOf("Aus Arbeitszeit: 30", "+ Resturlaub 2025: 25", "− Verfallen am 31.03.: 20", "− Genommen oder geplant: 5", "= Rest: 30"),
            lines(accounts(taken, "2026-12-29").of(2026))
        )
        assertEquals(
            listOf("Aus Arbeitszeit: 30", "+ Resturlaub 2026 (voraussichtlich): 30", "− Genommen oder geplant: 0", "= Rest: 60"),
            lines(accounts(taken, "2026-12-29").of(2027))
        )
        val corrected = listOf(VacationAdjustment(0, 2025, -40.0), VacationAdjustment(0, 2026, -25.5))
        assertEquals(
            listOf("Aus Arbeitszeit: 30", "− 2025 zu viel genommen: 10", "− Urlaubskorrektur: 25,5", "− Genommen oder geplant: 0", "= Zu viel genommen: 5,5"),
            lines(accounts(emptyList(), "2026-12-29", extra = corrected).of(2026))
        )
        assertEquals(
            listOf("Aus Arbeitszeit: 30", "+ Resturlaub 2025: 5", "− Verfallen am 28.02.: 5", "− Verloren beim Arbeitgeberwechsel: 5", "− Genommen oder geplant: 0", "= Rest: 25"),
            lines(afterChange("2026-03-01", year2025).of(2026))
        )
    }

    @Test
    fun `the preview of an absence is what it changes`() {
        val accounts = accounts(absences = vacation("2026-12-21", "2026-12-22"), today = "2026-12-10")
        fun preview(from: String, to: String, type: AbsenceType = AbsenceType.URLAUB, half: Boolean = false) =
            accounts.preview(AbsenceInput(from, to, type, half, "")).map { Triple(it.year, it.days, it.remaining) }
        // Monday is taken already, Friday a holiday
        assertEquals(listOf(Triple(2026, 2.0, 26.0)), preview("2026-12-22", "2026-12-27"))
        assertEquals(listOf(Triple(2026, 0.5, 27.5)), preview("2026-12-23", "2026-12-23", half = true))
        val (old, new) = preview("2026-12-28", "2027-01-05")
        assertEquals(Triple(2026, 4.0, 24.0), old)
        assertEquals(2027 to 2.0, new.first to new.second)
        assertEquals(emptyList<Any>(), preview("2026-12-26", "2026-12-27"))
        assertEquals(emptyList<Any>(), preview("2026-12-23", "2026-12-23", AbsenceType.KRANKHEIT))
    }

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
    fun `extra and half days count`() {
        val half = year2025 + vacation("2025-09-01", half = true)
        assertEquals(6.5, accounts(half, "2026-01-01", extra = listOf(VacationAdjustment(0, 2025, 2.0))).of(2026).leftover, 0.0)
    }

    @Test
    fun `too much vacation is deducted from the next years and does not expire`() {
        val extra = listOf(VacationAdjustment(0, 2025, -40.0))
        listOf(LeftoverExpiry.DEFAULT, LeftoverExpiry.YEAR_END, null).forEach { expiry ->
            val accounts = accounts(year2025, "2027-12-01", expiry, extra)
            assertEquals(-35.0, accounts.of(2025).remaining, 0.0)
            val next = accounts.of(2026)
            assertEquals(listOf(-35.0, 0.0, 0.0, -5.0, -5.0), listOf(next.leftover, next.expired, next.openLeftover, next.total, next.remaining))
            assertNull(next.leftoverUntil)
            assertEquals(25.0, accounts.of(2027).remaining, 0.0)
        }
    }

    private fun afterChange(
        change: String, absences: List<Absence>, today: String = "2026-12-29", expiry: String? = null, extra: List<VacationAdjustment> = emptyList()
    ): VacationAccounts {
        val periods = listOf(WorkPeriod(1, leftoverExpiry = expiry), WorkPeriod(2, validFrom = change, leftoverExpiry = expiry, isNewEmployer = true))
        return VacationAccounts(WorkSchedule(periods), extra, absences, 2025, today)
    }

    @Test
    fun `nothing is carried over to a new employer`() {
        // Five days left over, five earned until March, three of them taken
        val absences = year2025 + vacation("2026-02-02", "2026-02-11") + vacation("2026-06-08", "2026-06-12")
        val account = afterChange("2026-03-01", absences, extra = listOf(VacationAdjustment(2, 2026, 1.0))).of(2026)
        assertEquals(5.0, account.leftover, 0.0)
        assertEquals(0.0, account.expired, 0.0)
        assertEquals(2.0, account.lostAtChange, 0.0)
        assertEquals(25.0 - 5.0 + 1.0, account.remaining, 0.0)

        val unused = afterChange("2026-03-01", year2025).of(2026)
        assertEquals(5.0, unused.expired, 0.0)
        assertEquals("2026-02-28", unused.leftoverUntil)
        assertEquals(5.0, unused.lostAtChange, 0.0)
        assertEquals(25.0, unused.remaining, 0.0)

        // Leftover days that expire before the change are not lost twice
        val expiring = afterChange("2026-07-01", year2025, expiry = "03-31").of(2026)
        assertEquals(5.0 to 15.0, expiring.expired to expiring.lostAtChange)
        assertEquals(15.0, expiring.remaining, 0.0)
    }

    @Test
    fun `days are lost only after a future change of the employer`() {
        val before = afterChange("2026-03-01", year2025, today = "2026-02-28")
        assertEquals(35.0, before.of(2026).remaining, 0.0)
        assertEquals(5.0, before.of(2026).openLeftover, 0.0)
        assertEquals(5.0, before.of(2026).openUntilChange, 0.0)
        assertEquals("2026-03-01", before.of(2026).employerChange)
        assertEquals(25.0, before.of(2027).leftover, 0.0)
        val after = afterChange("2026-03-01", year2025, today = "2026-03-01")
        assertEquals(25.0, after.of(2026).remaining, 0.0)
        assertEquals(0.0, after.of(2026).openUntilChange, 0.0)
        assertEquals(25.0, after.of(2027).leftover, 0.0)
    }

    @Test
    fun `a change at the turn of the year or of the first period, and too much vacation before`() {
        val newYear = afterChange("2026-01-01", year2025).of(2026)
        assertEquals(0.0 to 30.0, newYear.leftover to newYear.remaining)
        assertEquals(0.0, newYear.lostAtChange, 0.0)

        val first = WorkSchedule(listOf(WorkPeriod(1, validFrom = "2026-03-01", isNewEmployer = true)))
        assertEquals(25.0, VacationAccounts(first, emptyList(), emptyList(), 2026, "2026-12-29").of(2026).remaining, 0.0)

        val tooMuch = afterChange("2026-03-01", year2025 + vacation("2026-02-02", "2026-02-16")).of(2026)
        assertEquals(-1.0, tooMuch.lostAtChange, 0.0)
        assertEquals(25.0, tooMuch.remaining, 0.0)
        val debt = afterChange("2026-03-01", year2025, extra = listOf(VacationAdjustment(1, 2025, -12.0)))
        assertEquals(listOf(-7.0, -2.0, 25.0), debt.of(2026).let { listOf(it.leftover, it.lostAtChange, it.remaining) })
        assertEquals(25.0, debt.of(2027).leftover, 0.0)
        assertEquals(0.0, afterChange("2026-01-01", year2025, extra = listOf(VacationAdjustment(1, 2025, -12.0))).of(2026).leftover, 0.0)
    }

    @Test
    fun `extra days of the old employer are lost with the change`() {
        fun account(vararg extra: VacationAdjustment, today: String = "2026-12-29") = afterChange("2026-03-01", year2025, today, extra = extra.toList()).of(2026)
        val more = account(VacationAdjustment(1, 2026, 2.0), VacationAdjustment(2, 2026, 1.0))
        assertEquals(listOf(3.0, 7.0, 26.0), listOf(more.extra, more.lostAtChange, more.remaining))
        val less = account(VacationAdjustment(1, 2026, -2.0))
        assertEquals(listOf(-2.0, 3.0, 25.0), listOf(less.extra, less.lostAtChange, less.remaining))
        assertEquals(7.0, account(VacationAdjustment(1, 2026, 2.0), today = "2026-02-28").openUntilChange, 0.0)
        // Outside of their period
        assertEquals(0.0, account(VacationAdjustment(2, 2025, 5.0), VacationAdjustment(1, 2027, 5.0), VacationAdjustment(9, 2026, 5.0)).extra, 0.0)
        assertEquals(0.0, afterChange("2026-03-01", year2025, extra = listOf(VacationAdjustment(1, 2027, 5.0))).of(2027).extra, 0.0)
    }

    @Test
    fun `vacation left at the end of a period`() {
        val old = WorkPeriod(1, leftoverExpiry = null)
        fun remaining(next: WorkPeriod, extraFor: Long = 2) = VacationAccounts(
            WorkSchedule(listOf(old, next)), listOf(VacationAdjustment(extraFor, 2026, 1.0)), year2025 + vacation("2026-02-02", "2026-02-06") + vacation("2026-06-08"), 2025, "2026-12-29"
        ).accountAtEnd(old).remaining
        assertEquals(5.0, remaining(WorkPeriod(2, validFrom = "2026-03-01", isNewEmployer = true)), 0.0)
        assertEquals(6.0, remaining(WorkPeriod(2, validFrom = "2026-03-01", isNewEmployer = true), extraFor = 1), 0.0)
        assertEquals(6.0, remaining(WorkPeriod(2, validFrom = "2026-03-01"), extraFor = 1), 0.0)
    }

    @Test
    fun `days left at the end of a job are lost when the next one starts`() {
        val periods = listOf(WorkPeriod(1, leftoverExpiry = null, validUntil = "2026-02-28"), WorkPeriod(2, validFrom = "2026-07-01", isNewEmployer = true))
        fun remaining(today: String) = VacationAccounts(WorkSchedule(periods), emptyList(), year2025, 2025, today).of(2026).let { it.remaining - it.openLeftover - it.openUntilChange }
        assertEquals(15.0, remaining("2026-04-01"), 0.0)
        assertEquals(15.0, remaining("2026-12-29"), 0.0)
    }

    @Test
    fun `two changes in one year`() {
        val periods = listOf(
            WorkPeriod(1), WorkPeriod(2, validFrom = "2026-03-01", isNewEmployer = true), WorkPeriod(3, validFrom = "2026-07-01", isNewEmployer = true)
        )
        val account = VacationAccounts(WorkSchedule(periods), emptyList(), vacation("2026-06-08", "2026-06-12"), 2026, "2026-12-29").of(2026)
        assertEquals(10.0, account.lostAtChange, 0.0)
        assertEquals(15.0, account.remaining, 0.0)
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
        val account = VacationAccounts(schedule, emptyList(), year2025, 2025, "2026-01-01").of(2026)
        assertEquals(5.0, account.leftover, 0.0)
        assertEquals("2026-02-28", account.leftoverUntil)
        assertEquals("2028-02-29", LeftoverExpiry.dateIn(2028, "02-29"))
    }
}
