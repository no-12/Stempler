package net.no_12.stempler

import kotlinx.coroutines.CompletableDeferred
import android.Manifest
import android.app.Application
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.location.FoundAddress
import net.no_12.stempler.ui.components.LocationPicker
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "de-w400dp-h800dp")
class LocationPickerTest {

    @get:Rule
    val compose = createComposeRule()

    private var saved: Pair<Double, Double>? = null
    private var devicePosition: Pair<Double, Double>? = null
    private var locate: suspend () -> Pair<Double, Double>? = { devicePosition }
    private var search: suspend (String) -> List<FoundAddress> = { emptyList() }

    private fun showPicker(location: WorkLocation = WorkLocation(1, "Office")) = compose.setContent {
        LocationPicker(
            location = location,
            deviceCoordinates = null,
            homeCoordinates = null,
            onLocateDevice = { locate() },
            onSearchAddress = { search(it) },
            onDismiss = {},
            onSave = { latitude, longitude -> saved = latitude to longitude }
        )
    }

    private fun save(): Pair<Double, Double> {
        compose.onNodeWithTag("save_position").performClick()
        return checkNotNull(saved)
    }

    private fun tapMap(at: Offset = Offset.Zero) {
        compose.onNodeWithTag("location_map").performTouchInput { click(center + at) }
        // A single tap counts once it can no longer become a double tap
        compose.mainClock.advanceTimeBy(1000)
    }

    /** Longitude 100 px right of the center; the smaller, the larger the map. */
    private fun longitudeAt100(): Double {
        tapMap(Offset(100f, 0f))
        return save().second
    }

    @Test
    fun `map follows the whole drag`() {
        showPicker(WorkLocation(1, "Office", 0.0, 0.0))
        compose.onNodeWithText("© OpenStreetMap-Mitwirkende").assertIsDisplayed()
        val before = longitudeAt100()
        compose.onNodeWithTag("location_map").performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(-20f, 0f)) }
            up()
        }
        // 200 px, minus the touch slop at the beginning of the drag
        val draggedPixels = longitudeAt100() / before * 100 - 100
        assertTrue("dragged $draggedPixels px", draggedPixels in 150.0..200.5)
    }

    @Test
    fun `map is zoomed with two fingers, a double tap and buttons`() {
        showPicker(WorkLocation(1, "Office", 0.0, 0.0))
        val start = longitudeAt100()
        compose.onNodeWithTag("location_map").performTouchInput {
            pinch(center - Offset(20f, 0f), center - Offset(120f, 0f), center + Offset(20f, 0f), center + Offset(120f, 0f))
        }
        val pinched = longitudeAt100()
        assertTrue("$start -> $pinched", pinched < start / 2)

        compose.onNodeWithTag("map_zoom_out").performClick()
        val zoomedOut = longitudeAt100()
        assertEquals(pinched * 2, zoomedOut, pinched * 0.05)
        compose.onNodeWithTag("location_map").performTouchInput { doubleClick(center) }
        compose.mainClock.advanceTimeBy(1000)
        assertEquals(pinched, longitudeAt100(), pinched * 0.05)
    }

    @Test
    fun `a late position does not replace typed coordinates`() {
        val position = CompletableDeferred<Pair<Double, Double>>()
        locate = { position.await() }
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        showPicker()
        compose.onNodeWithTag("map_my_location").performClick()
        compose.onNodeWithTag("map_lat_input").performTextReplacement("50,5")
        compose.onNodeWithTag("map_lng_input").performTextReplacement("7,5")
        position.complete(52.0 to 13.0)
        compose.waitForIdle()
        assertEquals(50.5 to 7.5, save())
    }

    @Test
    fun `nothing can be saved before a position is chosen`() {
        showPicker()
        compose.onNodeWithTag("save_position").assertIsNotEnabled()
        tapMap()
        compose.onNodeWithTag("save_position").assertIsEnabled()
        compose.onNodeWithTag("map_lat_input").performTextReplacement("95")
        compose.onNodeWithTag("save_position").assertIsNotEnabled()
        compose.onNodeWithTag("map_lat_input").performTextReplacement("50,5")
        assertEquals(50.5, save().first, 0.0)
    }

    @Test
    fun `address is searched and chosen from the results`() {
        val queries = mutableListOf<String>()
        search = {
            queries += it
            when (it) {
                "Hauptstraße 1" -> listOf(FoundAddress("Hauptstraße 1, Bonn", 50.7, 7.1), FoundAddress("Hauptstraße 1, Berlin", 52.5, 13.3))
                "Köln" -> listOf(FoundAddress("Köln", 50.9, 6.9))
                "offline" -> throw IOException()
                else -> emptyList()
            }
        }
        showPicker()
        compose.onNodeWithTag("address_input").performTextReplacement(" Hauptstraße 1 ")
        compose.onNodeWithTag("address_input").performImeAction()
        compose.onNodeWithTag("address_result_1").assertTextEquals("Hauptstraße 1, Berlin").performClick()
        compose.onNodeWithTag("address_result_0").assertDoesNotExist()
        assertEquals(52.5 to 13.3, save())

        // A single result needs no choice
        compose.onNodeWithTag("address_input").performTextReplacement("Köln")
        compose.onNodeWithTag("search_address").performClick()
        assertEquals(50.9 to 6.9, save())

        compose.onNodeWithTag("address_input").performTextReplacement("xyz")
        compose.onNodeWithTag("search_address").performClick()
        compose.onNodeWithTag("picker_message").assertTextEquals("Keine Adresse gefunden")
        compose.onNodeWithTag("address_input").performTextReplacement("offline")
        compose.onNodeWithTag("search_address").performClick()
        compose.onNodeWithTag("picker_message").assertTextEquals("Adresssuche nicht erreichbar")
        assertEquals(listOf("Hauptstraße 1", "Köln", "xyz", "offline"), queries)
        assertEquals(50.9 to 6.9, save())
    }

    @Test
    fun `position of the device is used`() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        showPicker()
        compose.onNodeWithTag("map_my_location").performClick()
        compose.onNodeWithTag("picker_message").assertTextEquals("Standort konnte nicht ermittelt werden (Ortung prüfen)")
        devicePosition = 48.1 to 11.5
        compose.onNodeWithTag("map_my_location").performClick()
        compose.onNodeWithTag("picker_message").assertDoesNotExist()
        assertEquals(48.1 to 11.5, save())
    }

    @Test
    @Config(qualifiers = "de-w360dp-h240dp")
    fun `buttons stay visible at the bottom in little space`() {
        showPicker(WorkLocation(1, "Office", 50.0, 8.0))
        listOf("save_position", "cancel_position").forEach {
            compose.onNodeWithTag(it).assertIsDisplayed()
            assertTrue(it, compose.onNodeWithTag(it).getUnclippedBoundsInRoot().bottom <= 240.dp)
        }
        assertEquals(50.0 to 8.0, save())
    }
}
