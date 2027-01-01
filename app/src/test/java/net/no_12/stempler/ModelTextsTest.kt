package net.no_12.stempler

import java.time.YearMonth
import net.no_12.stempler.ui.dayOfWeekName
import net.no_12.stempler.ui.daysText
import net.no_12.stempler.ui.joined
import net.no_12.stempler.ui.monthName
import net.no_12.stempler.ui.textOf
import net.no_12.stempler.ui.workDaysText
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ModelTextsTest {

    @Test
    fun `days and months are named`() {
        assertEquals(listOf("1 Tag", "0,5 Tage", "2 Tage"), listOf(1.0, 0.5, 2.0).map { daysText(it).string })
        assertEquals("Do", dayOfWeekName("2026-03-05").string)
        assertEquals(listOf("Jan", "März", "Dez"), listOf(1, 3, 12).map { monthName(YearMonth.of(2026, it)).string })
        assertEquals(listOf("Mo–Fr", "Mo, Sa"), listOf(setOf(1, 2, 3, 4, 5), setOf(6, 1)).map { workDaysText(it).string })
    }

    @Test
    fun `texts can contain other texts`() {
        val day = daysText(1)
        assertEquals("1 Tag: 2 Tage", textOf(R.string.labelled, day, daysText(2)).string)
        assertEquals("1 Tag\n1 Tag", listOf(day, day).joined("\n").string)
    }
}
