package net.no_12.stempler

import android.location.Location
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.location.LocationHelper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LocationSuggestionTest {

    private val home = WorkLocation(1, "Home", 50.0, 8.0, isHome = true)
    private val office = WorkLocation(2, "Office", 50.1, 8.0)

    private fun at(lat: Double, lng: Double) = Location("test").apply {
        latitude = lat
        longitude = lng
        accuracy = 20f
    }

    private fun suggest(position: Location?, vararg locations: WorkLocation) =
        LocationHelper.suggestLocation(locations.toList(), position).name

    @Test
    fun `nearby location wins`() {
        assertEquals("Home", suggest(at(50.001, 8.0), home, office))
        assertEquals("Office", suggest(at(50.1, 8.001), home, office))
    }

    @Test
    fun `distant home is not suggested`() {
        val officeWithoutPosition = WorkLocation(2, "Office")
        assertEquals("Office", suggest(at(50.1, 8.0), home, officeWithoutPosition))
    }

    @Test
    fun `without a position the first location that is not home is used`() {
        assertEquals("Office", suggest(null, home, office))
        assertEquals("Home", suggest(null, home))
    }
}
