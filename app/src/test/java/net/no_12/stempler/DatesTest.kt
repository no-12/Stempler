package net.no_12.stempler

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import net.no_12.stempler.util.Dates
import net.no_12.stempler.util.TimeUtils
import net.no_12.stempler.util.localDateTime
import net.no_12.stempler.util.toMillis
import java.time.LocalDateTime
import java.util.TimeZone

class DatesTest {

    private val defaultTimeZone = TimeZone.getDefault()

    @Before
    fun setTimeZone() = TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))

    @After
    fun resetTimeZone() = TimeZone.setDefault(defaultTimeZone)

    @Test
    fun `only existing days in the stored format are valid`() {
        assertTrue(Dates.isValid("2024-02-29"))
        listOf("2026-02-29", "2026-1-5", "05.01.2026", "2026-01-05 ", "+12026-01-05", "").forEach {
            assertFalse(it, Dates.isValid(it))
        }
    }

    @Test
    fun `days between include both ends`() {
        assertEquals(listOf("2025-12-31", "2026-01-01"), Dates.daysBetween("2025-12-31", "2026-01-01"))
        assertEquals(emptyList<String>(), Dates.daysBetween("2026-01-02", "2026-01-01"))
    }

    @Test
    fun `times survive the change to and from summer time`() {
        fun hours(from: String, to: String) =
            (LocalDateTime.parse(to).toMillis() - LocalDateTime.parse(from).toMillis()) / 3_600_000.0
        // One hour is missing in this night and one happens twice in the other
        assertEquals(7.0, hours("2026-03-28T22:00", "2026-03-29T06:00"), 0.0)
        assertEquals(9.0, hours("2026-10-24T22:00", "2026-10-25T06:00"), 0.0)
        val twice = LocalDateTime.parse("2026-10-25T02:30")
        assertEquals(twice, localDateTime(twice.toMillis()))
    }

    @Test
    fun `dates are shown in German on every device`() {
        assertEquals("05. März 2026", TimeUtils.formatDateDisplay("2026-03-05"))
        assertEquals("Donnerstag, 05. März 2026", TimeUtils.formatDateWithWeekday("2026-03-05"))
        assertEquals("Do", TimeUtils.formatDayOfWeek("2026-03-05"))
        assertEquals("05.03.26", TimeUtils.formatShortDate("2026-03-05"))
        assertEquals("05.03.", TimeUtils.formatDayAndMonth("2026-03-05"))
        assertEquals("Mo–Fr", TimeUtils.formatWorkDaysSummary(setOf(1, 2, 3, 4, 5)))
        assertEquals("Mo, Sa", TimeUtils.formatWorkDaysSummary(setOf(6, 1)))
    }
}
