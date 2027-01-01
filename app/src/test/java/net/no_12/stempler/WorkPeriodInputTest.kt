package net.no_12.stempler

import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.domain.WorkPeriodInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WorkPeriodInputTest {

    private val first = WorkPeriod(id = 1)
    private val second = WorkPeriod(id = 2, validFrom = "2026-07-01", dailyTargetHours = 7.6667, paidOutHours = 12.5)

    private fun WorkPeriod.edit(change: WorkPeriodInput.() -> WorkPeriodInput) =
        WorkPeriodInput.from(this, emptyMap()).change().applyTo(this, listOf(first, second) - this)

    @Test
    fun `an untouched period stays as it is`() {
        listOf(first, second).forEach { assertEquals(it, it.edit { this }) }
    }

    @Test
    fun `numbers out of range are rejected`() {
        listOf("0", "-1", "24,5", "acht", "").forEach { assertNull(it, first.edit { copy(hours = it) }) }
        listOf("-1", "367", "27,5", "").forEach { assertNull(it, first.edit { copy(vacation = it) }) }
        listOf("-5", "viel").forEach { assertNull(it, first.edit { copy(paidOut = it) }) }
        listOf("-", "400").forEach { assertNull(it, first.edit { copy(extraDays = mapOf(2026 to it)) }) }
        assertNull(first.edit { copy(workDays = emptySet()) })
        assertNotNull(first.edit { copy(hours = "24", vacation = "0", paidOut = " ", extraDays = mapOf(2026 to "")) })
    }

    @Test
    fun `periods keep their order and never start on the same day`() {
        val later = "Muss vor dem nächsten Zeitraum (01.07.26) liegen"
        fun startError(start: String?) = WorkPeriodInput.from(first, null).copy(validFrom = start).startError(listOf(second), isFirst = true)
        assertEquals(listOf(null, null, later), listOf(null, "2026-06-30", "2026-07-02").map(::startError))
        assertEquals("An diesem Tag beginnt schon ein anderer Zeitraum", startError("2026-07-01"))
        assertNull(second.edit { copy(validFrom = null) })
        assertNotNull(second.edit { copy(validFrom = "2020-01-01") })
    }

    @Test
    fun `a period ends after its start and before the next one`() {
        fun endError(period: WorkPeriod, end: String?) =
            WorkPeriodInput.from(period, null).copy(validUntil = end).endError(listOf(first, second) - period)
        assertEquals(listOf(null, null), listOf(null, "2026-06-30").map { endError(first, it) })
        assertEquals("Am 01.07.26 beginnt schon der nächste Zeitraum", endError(first, "2026-07-01"))
        assertEquals("Muss nach dem Beginn liegen", endError(second, "2026-06-30"))
        assertNull(endError(second, "2026-07-01"))
    }

    @Test
    fun `only a later period can begin at a new employer`() {
        assertEquals(listOf(false, true), listOf(first, second).map { it.edit { copy(name = " Neu AG ", isNewEmployer = true) }!!.isNewEmployer })
        assertEquals("Neu AG", second.edit { copy(name = " Neu AG ") }!!.name)
    }

    @Test
    fun `extra days are offered for the years of the period and kept if they cannot be changed`() {
        fun years(period: WorkPeriod, firstYear: Int?) =
            WorkPeriodInput.from(period, null).years(listOf(first, second) - period, firstYear, currentYear = 2026)
        assertEquals(2024..2026, years(first, firstYear = 2024))
        assertEquals(2026..2026, years(first, firstYear = null))
        assertEquals(2026..2027, years(second, firstYear = 2024))
        assertEquals(2026..2026, years(second.copy(validUntil = "2026-12-31"), firstYear = null))

        assertNull(WorkPeriodInput.from(first, null).parsedExtraDays())
        val input = WorkPeriodInput.from(first, mapOf(2025 to 2.5, 2026 to -1.0))
        assertEquals(mapOf(2025 to "+2,5", 2026 to "-1"), input.extraDays)
        assertEquals(mapOf(2025 to 2.5, 2026 to -1.0), input.parsedExtraDays())
    }
}
