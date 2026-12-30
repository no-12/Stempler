package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.example.data.model.CommuteTrips
import com.example.data.model.WorkPeriod
import com.example.util.WorkSchedule
import com.example.data.model.WorkLocation
import com.example.ui.components.AddAbsenceDialog
import com.example.data.model.Absence
import com.example.data.model.WorkSession
import com.example.ui.components.EditSessionDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    private val schedule = WorkSchedule()

    @Test
    fun `invalid pause is reported and not saved, unknown transport stays unknown`() {
        val session = WorkSession(id = 1, date = "1970-01-01", startTimeMillis = 0, endTimeMillis = 8 * 3_600_000L, locationId = 1)
        var saved: WorkSession? = null
        compose.setContent {
            EditSessionDialog(session, listOf(WorkLocation(1, "Office")), schedule, onDismiss = {}, onSave = { saved = it })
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
            EditSessionDialog(session, listOf(WorkLocation(1, "Office")), schedule, onDismiss = {}, onSave = { saved = it })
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
    fun `only active locations and the one of the session can be selected`() {
        val session = WorkSession(1, "1970-01-01", 0, 8 * 3_600_000L, locationId = 1)
        var saved: WorkSession? = null
        val locations = listOf(
            WorkLocation(1, "Office", isArchived = true), WorkLocation(2, "Alt", isArchived = true), WorkLocation(3, "Neu")
        )
        compose.setContent { EditSessionDialog(session, locations, schedule, onDismiss = {}, onSave = { saved = it }) }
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
        compose.setContent { EditSessionDialog(session, locations, schedule, onDismiss = {}, onSave = { saved = it }) }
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

    @Test
    fun `way that differs is entered with an entry`() {
        // Kunde is not the primary workplace, Office is
        val locations = listOf(WorkLocation(1, "Home", isHome = true), WorkLocation(2, "Office"), WorkLocation(3, "Kunde"))
        val primary = WorkSchedule(listOf(WorkPeriod(1, primaryWorkplaceId = 2)))
        val session = WorkSession(1, "2026-07-01", 0, 3_600_000L, locationId = 3, homeId = 1, transportation = "Auto")
        var saved: WorkSession? = null
        compose.setContent { EditSessionDialog(session, locations, primary, onDismiss = {}, onSave = { saved = it }) }
        fun click(tag: String) = compose.onNodeWithTag(tag).performScrollTo().performClick()
        fun save() = compose.onNodeWithTag("save_edit_session_button").performClick()

        compose.onNodeWithTag("edit_trips_RETURN").assertDoesNotExist()
        click("edit_transport_Mitfahrt")
        click("edit_trips_differ")
        click("edit_trips_RETURN")
        compose.onNodeWithTag("edit_driven_km_input").performScrollTo().performTextReplacement("0")
        save()
        compose.onNodeWithTag("edit_error").assertExists()
        assertNull(saved)
        compose.onNodeWithTag("edit_driven_km_input").performScrollTo().performTextReplacement("41,6")
        save()
        val expected = session.copy(transportation = "Mitfahrt", commuteTrips = CommuteTrips.RETURN, drivenKm = 41.6)
        assertEquals(expected, saved)

        // No kilometers for the primary workplace
        click("edit_chip_Office")
        compose.onNodeWithTag("edit_driven_km_input").assertDoesNotExist()
        save()
        assertEquals(expected.copy(locationId = 2, drivenKm = null), saved)

        click("edit_trips_differ")
        save()
        assertEquals(session.copy(locationId = 2, transportation = "Mitfahrt"), saved)

        click("edit_trips_differ")
        click("edit_chip_Home")
        compose.onNodeWithTag("edit_trips_differ").assertDoesNotExist()
        save()
        assertEquals(session.copy(locationId = 1, homeId = null, transportation = null), saved)
    }
}
