package net.no_12.stempler

import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.location.LocationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LocationSuggestionTest {

    private val home = WorkLocation(1, "Home", 50.0, 8.0, isHome = true)
    private val office = WorkLocation(2, "Office", 50.1, 8.0)
    private val withoutPosition = WorkLocation(3, "Kunde")

    private fun nearby(latitude: Double, vararg locations: WorkLocation, accuracy: Float = 20f) =
        LocationHelper.nearbyLocation(locations.toList(), DevicePosition.at(latitude, accuracy))?.name

    @Test
    fun `a location is recognized within 500 m plus the accuracy`() {
        assertEquals("Office", nearby(50.1 + 0.0045, home, office)) // 500 m
        assertNull(nearby(50.1 + 0.0050, home, office)) // 556 m
        assertEquals("Office", nearby(50.1 + 0.0050, home, office, accuracy = 100f))
        assertNull(nearby(50.05, home, office))
    }

    @Test
    fun `the closest one of several wins`() {
        val neighbour = WorkLocation(4, "Nachbar", 50.103, 8.0)
        assertEquals("Office", nearby(50.1012, neighbour, office))
        assertEquals("Nachbar", nearby(50.1018, office, neighbour))
    }

    @Test
    fun `a location without coordinates is never recognized`() {
        assertNull(nearby(50.1, home, withoutPosition))
        assertNull(nearby(50.1, withoutPosition))
        assertEquals("Office", nearby(50.1, withoutPosition, office))
    }
}
