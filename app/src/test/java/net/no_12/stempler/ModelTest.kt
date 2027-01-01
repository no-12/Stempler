package net.no_12.stempler

import org.junit.Assert.assertEquals
import org.junit.Test
import net.no_12.stempler.data.model.RoundingMode
import net.no_12.stempler.data.local.Converters
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.domain.round

class ModelTest {

    @Test
    fun `rounding goes to the nearest step`() {
        assertEquals(0, RoundingMode.FIFTEEN_MIN.round(7))
        assertEquals(15, RoundingMode.FIFTEEN_MIN.round(8))
        assertEquals(60, RoundingMode.FIFTEEN_MIN.round(58))
        assertEquals(53, RoundingMode.EXACT.round(53))
    }

    @Test
    fun `transport is stored with the names of older versions`() {
        val converters = Converters()
        Transport.entries.forEach { assertEquals(it, converters.toTransport(converters.fromTransport(it))) }
        assertEquals("Öffentliche Verkehrsmittel", converters.fromTransport(Transport.PUBLIC))
        assertEquals(null, converters.toTransport(null))
    }
}
