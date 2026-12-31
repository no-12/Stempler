package net.no_12.stempler

import org.junit.Assert.assertEquals
import org.junit.Test
import net.no_12.stempler.nfc.TagScanFilter

class TagScanFilterTest {

    @Test
    fun `a tag counts again only after it was taken away`() {
        val filter = TagScanFilter()
        // The phone lies on the tag, which is reported every two seconds
        val reports = listOf(0L, 2_000L, 4_000L, 6_000L, 9_000L, 10_000L)
        assertEquals(listOf(false, true, true, true, false, true), reports.map { filter.isRepeated("04:5B", it) })
    }

    @Test
    fun `another tag counts at once`() {
        val filter = TagScanFilter()
        assertEquals(listOf(false, false, true), listOf("04:5B", "AA:BB", "AA:BB").map { filter.isRepeated(it, 100L) })
    }
}
