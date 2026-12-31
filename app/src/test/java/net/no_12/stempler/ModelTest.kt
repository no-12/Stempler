package net.no_12.stempler

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import net.no_12.stempler.data.model.RoundingMode
import net.no_12.stempler.data.local.Converters
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.domain.round

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ModelTest {

    @Test
    fun `test 15 minute rounding`() {
        assertEquals(0, RoundingMode.FIFTEEN_MIN.round(7))
        assertEquals(15, RoundingMode.FIFTEEN_MIN.round(8))
        assertEquals(60, RoundingMode.FIFTEEN_MIN.round(58))
        assertEquals(53, RoundingMode.EXACT.round(53))
    }

    @Test
    fun `test transport options alphabetical order`() {
        val expected = listOf("Auto", "Fahrrad", "Mitfahrt", "Motorrad", "Öffentliche Verkehrsmittel", "Zu Fuß")
        assertEquals(expected, Transport.entries.map { it.displayName })
    }

    @Test
    fun `transport is stored with the names of older versions`() {
        val converters = Converters()
        Transport.entries.forEach { assertEquals(it, converters.toTransport(converters.fromTransport(it))) }
        assertEquals("Öffentliche Verkehrsmittel", converters.fromTransport(Transport.PUBLIC))
        assertEquals(null, converters.toTransport(null))
    }
}
