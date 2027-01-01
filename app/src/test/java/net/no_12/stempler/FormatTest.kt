package net.no_12.stempler

import net.no_12.stempler.util.TimeUtils
import net.no_12.stempler.util.parseDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormatTest {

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

    @Test
    fun `numbers have at most two decimals`() {
        assertEquals(listOf("27,5", "30", "0,33"), listOf(27.5, 30.0, 1 / 3.0).map(TimeUtils::formatNumber))
        assertEquals(listOf("1 Tag", "0,5 Tage", "2 Tage"), listOf(1.0, 0.5, 2.0).map { TimeUtils.formatDays(it) })
    }

    @Test
    fun `durations are rounded to minutes and keep their sign`() {
        assertEquals(listOf("7h 30m", "−1h 05m", "0h 00m"), listOf(7.5, -65 / 60.0, -0.001).map { TimeUtils.formatDuration(it) })
        assertEquals(listOf("+2h 30m", "−0h 30m", "0h 00m"), listOf(2.5, -0.5, 0.001).map(TimeUtils::formatSignedDuration))
        assertEquals(listOf("4:50", "0:05", "30"), listOf(290, 5, 1800).map(TimeUtils::formatPause))
    }

    @Test
    fun `input fields show the exact value`() {
        listOf(7.6667 to "7,6667", 7.5 to "7,5", 8.0 to "8").forEach { (value, text) -> assertEquals(text, TimeUtils.formatForInput(value)) }
        assertEquals(23.0 / 3, parseDecimal(TimeUtils.formatForInput(23.0 / 3))!!, 1e-11)
    }

    @Test
    fun `numbers are read with a comma or a point`() {
        listOf("7,5", " 7.5 ").forEach { assertEquals(it, 7.5, parseDecimal(it)!!, 0.0) }
        listOf("", "acht", "7,5,1", "NaN", "Infinity").forEach { assertNull(it, parseDecimal(it)) }
    }
}
