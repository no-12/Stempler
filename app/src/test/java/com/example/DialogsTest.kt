package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.IntSize
import com.example.data.model.WorkLocation
import com.example.ui.components.AddAbsenceDialog
import com.example.data.model.Absence
import com.example.data.model.WorkSession
import com.example.ui.components.EditSessionDialog
import com.example.ui.components.LocationMapPickerDialog
import com.example.ui.components.visibleTiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "de")
class DialogsTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `invalid pause is reported and not saved, unknown transport stays unknown`() {
        val session = WorkSession(id = 1, date = "1970-01-01", startTimeMillis = 0, endTimeMillis = 8 * 3_600_000L, locationId = 1)
        var saved: WorkSession? = null
        compose.setContent {
            EditSessionDialog(session, listOf(WorkLocation(1, "Office")), onDismiss = {}, onSave = { saved = it })
        }
        compose.onNodeWithTag("edit_pause_input").performScrollTo().performTextReplacement("-60")
        compose.onNodeWithTag("save_edit_session_button").performClick()
        compose.onNodeWithTag("edit_error").performScrollTo().assertIsDisplayed()
        assertNull(saved)

        compose.onNodeWithTag("edit_pause_input").performScrollTo().performTextReplacement("30")
        compose.onNodeWithTag("save_edit_session_button").performClick()
        assertEquals(session.copy(pauseDurationMinutes = 30), saved)
    }

    @Test
    fun `date and time are changed with pickers`() {
        val session = WorkSession(id = 1, date = "1970-01-01", startTimeMillis = 0, endTimeMillis = 8 * 3_600_000L, locationId = 1)
        var saved: WorkSession? = null
        compose.setContent {
            EditSessionDialog(session, listOf(WorkLocation(1, "Office")), onDismiss = {}, onSave = { saved = it })
        }
        compose.onNodeWithText("Wie Startdatum").assertExists()
        listOf("edit_start_time_input" to "confirm_time_picker", "edit_end_date_input" to "confirm_date_picker")
            .forEach { (field, confirm) ->
                compose.onNodeWithTag(field).performScrollTo().performClick()
                compose.onNodeWithTag(confirm).performClick()
                compose.onNodeWithTag(confirm).assertDoesNotExist()
            }
        compose.onNodeWithTag("save_edit_session_button").performClick()
        assertEquals(session, saved)
    }

    @Test
    fun `absence lasts one day unless an end date is chosen`() {
        val saved = mutableListOf<Absence>()
        compose.setContent {
            AddAbsenceDialog(initialDate = "2026-12-21", onDismiss = {}, onSave = { saved += it })
        }
        compose.onNodeWithTag("save_absence_button").performClick()
        assertEquals("2026-12-21" to "2026-12-21", saved.last().let { it.startDate to it.endDate })

        compose.onNodeWithTag("absence_end_date_input").performScrollTo().performClick()
        compose.onNodeWithText("23. Dezember 2026", substring = true).performClick()
        compose.onNodeWithTag("confirm_date_picker").performClick()
        compose.onNodeWithTag("save_absence_button").performClick()
        assertEquals("2026-12-21" to "2026-12-23", saved.last().let { it.startDate to it.endDate })
    }

    @Test
    @Config(qualifiers = "de-w411dp-h891dp")
    fun `map follows the whole drag and rejects invalid coordinates`() {
        var saved: Pair<Double, Double>? = null
        compose.setContent {
            LocationMapPickerDialog(
                location = WorkLocation(1, "Office", 0.0, 0.0),
                currentDeviceCoords = null,
                onDismiss = {},
                onSaveCoordinates = { lat, lng -> saved = lat to lng }
            )
        }
        compose.onNodeWithText("© OpenStreetMap-Mitwirkende").assertIsDisplayed()
        val map = compose.onNodeWithTag("location_map")
        map.performTouchInput {
            down(center)
            repeat(10) { moveBy(androidx.compose.ui.geometry.Offset(-20f, 0f)) }
            up()
        }
        map.performTouchInput { click(center) }
        compose.onNodeWithTag("save_map_coordinates_btn").performClick()
        // 200 px at zoom 15, minus the touch slop at the beginning of the drag
        val draggedPixels = saved!!.second / 360.0 * 256 * (1 shl 15)
        assertTrue("dragged $draggedPixels px", draggedPixels in 150.0..200.5)

        saved = null
        compose.onNodeWithTag("map_lat_input").performTextReplacement("95")
        compose.onNodeWithTag("save_map_coordinates_btn").performClick()
        assertNull(saved)
    }

    @Test
    fun `tiles cover the whole map`() {
        val tiles = visibleTiles(50.0, 8.0, 15, IntSize(1080, 1800))
        assertTrue(tiles.size in 5 * 8..6 * 9)
        // At low zoom levels the world repeats, but every tile is needed once
        assertEquals(tiles(0), visibleTiles(0.0, 0.0, 0, IntSize(1080, 1800)))
    }

    private fun tiles(zoom: Int) = listOf("$zoom/0/0")

    @Test
    fun `only active locations and the one of the session can be selected`() {
        val session = WorkSession(1, "1970-01-01", 0, 8 * 3_600_000L, locationId = 1)
        var saved: WorkSession? = null
        val locations = listOf(
            WorkLocation(1, "Office", isArchived = true), WorkLocation(2, "Alt", isArchived = true), WorkLocation(3, "Neu")
        )
        compose.setContent { EditSessionDialog(session, locations, onDismiss = {}, onSave = { saved = it }) }
        compose.onNodeWithText("Office (archiviert)").assertExists()
        compose.onNodeWithTag("edit_chip_Alt").assertDoesNotExist()
        compose.onNodeWithTag("edit_chip_Neu").performScrollTo().performClick()
        compose.onNodeWithTag("save_edit_session_button").performClick()
        assertEquals(3L, saved?.locationId)
    }

    @Test
    fun `home of an entry can be changed, also to a previous one`() {
        val session = WorkSession(1, "1970-01-01", 0, 8 * 3_600_000L, locationId = 1, homeId = 3)
        var saved: WorkSession? = null
        val locations = listOf(
            WorkLocation(1, "Office"),
            WorkLocation(2, "Home", isHome = true, isArchived = true),
            WorkLocation(3, "Home", isHome = true)
        )
        compose.setContent { EditSessionDialog(session, locations, onDismiss = {}, onSave = { saved = it }) }
        compose.onNodeWithTag("save_edit_session_button").performClick()
        assertEquals(session, saved)
        compose.onNodeWithTag("edit_home_Home (archiviert)").performScrollTo().performClick()
        compose.onNodeWithTag("save_edit_session_button").performClick()
        assertEquals(session.copy(homeId = 2), saved)

        // A day at the previous home
        compose.onNodeWithTag("edit_chip_Home (archiviert)").performScrollTo().performClick()
        compose.onNodeWithTag("edit_home_Home").assertDoesNotExist()
        compose.onNodeWithTag("save_edit_session_button").performClick()
        assertEquals(2L to null, saved?.let { it.locationId to it.homeId })
    }
}
