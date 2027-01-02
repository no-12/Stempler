package net.no_12.stempler

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.domain.WorkSchedule
import net.no_12.stempler.domain.VacationAccounts
import androidx.compose.ui.test.assertIsOn
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.robolectric.shadows.ShadowDialog
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import net.no_12.stempler.domain.SessionInput
import net.no_12.stempler.ui.components.ManualSessionDialog
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.data.model.CommuteTrips
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.ui.components.AddAbsenceDialog
import net.no_12.stempler.ui.components.EditAbsenceDialog
import net.no_12.stempler.domain.AbsenceInput
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.ui.components.EditSessionDialog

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
            EditSessionDialog(session, listOf(session), listOf(WorkLocation(1, "Office")), Transport.CAR, onDismiss = {}, onDelete = {}, onSave = { saved = it })
        }
        compose.onNodeWithTag("edit_pause_input").performScrollTo().performTextReplacement("-60")
        compose.onNodeWithTag("save_edit_session_button").performClick()
        compose.onNodeWithTag("edit_error").performScrollTo().assertIsDisplayed()
        assertNull(saved)

        compose.onNodeWithTag("edit_pause_input").performScrollTo().performTextReplacement("30")
        compose.onNodeWithTag("save_edit_session_button").performClick()
        assertEquals(session.copy(pauseDurationSeconds = 30 * 60), saved)
    }

    @Test
    fun `an entry with an unknown location can be changed otherwise`() {
        val session = WorkSession(1, "1970-01-01", 0, 8 * 3_600_000L)
        var saved: WorkSession? = null
        val locations = listOf(WorkLocation(1, "Office"), WorkLocation(2, "Home", isHome = true))
        compose.setContent { EditSessionDialog(session, listOf(session), locations, Transport.CAR, onDismiss = {}, onDelete = {}, onSave = { saved = it }) }
        compose.onNodeWithTag("edit_trips_differ").assertDoesNotExist()
        compose.onNodeWithTag("edit_pause_input").performScrollTo().performTextReplacement("30")
        compose.onNodeWithTag("save_edit_session_button").performClick()
        assertEquals(session.copy(pauseDurationSeconds = 30 * 60), saved)
    }

    @Test
    fun `date and time are changed with pickers`() {
        val session = WorkSession(id = 1, date = "1970-01-01", startTimeMillis = 0, endTimeMillis = 8 * 3_600_000L, locationId = 1)
        var saved: WorkSession? = null
        compose.setContent {
            EditSessionDialog(session, listOf(session), listOf(WorkLocation(1, "Office")), Transport.CAR, onDismiss = {}, onDelete = {}, onSave = { saved = it })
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
        val saved = mutableListOf<AbsenceInput>()
        compose.setContent {
            AddAbsenceDialog(initialDate = "2026-12-21", onDismiss = {}, onSave = { saved += it })
        }
        compose.onNodeWithTag("save_absence_button").performClick()
        assertEquals("2026-12-21" to "2026-12-21", saved.last().let { it.from to it.to })

        compose.onNodeWithTag("absence_end_date_input").performScrollTo().performClick()
        compose.onNodeWithText("23. Dezember 2026", substring = true).performClick()
        compose.onNodeWithTag("confirm_date_picker").performClick()
        compose.onNodeWithTag("save_absence_button").performClick()
        assertEquals("2026-12-21" to "2026-12-23", saved.last().let { it.from to it.to })
    }

    @Test
    fun `going back asks before entered data is lost`() {
        var isDismissed = false
        compose.setContent { AddAbsenceDialog(initialDate = "2026-12-21", onDismiss = { isDismissed = true }, onSave = {}) }
        compose.waitForIdle()
        val dialog = ShadowDialog.getLatestDialog()
        fun goBack() {
            compose.runOnIdle { dialog.onBackPressed() }
            compose.waitForIdle()
        }
        compose.onNodeWithTag("absence_half_day_checkbox").performScrollTo().performClick()
        goBack()
        assertFalse(isDismissed)
        compose.onNodeWithTag("keep_editing").performClick()
        compose.onNodeWithTag("discard_changes").assertDoesNotExist()
        compose.onNodeWithTag("absence_half_day_checkbox").assertIsOn()
        goBack()
        compose.onNodeWithTag("discard_changes").performClick()
        assertTrue(isDismissed)

        isDismissed = false
        compose.onNodeWithTag("keep_editing").performClick()
        compose.onNodeWithTag("absence_half_day_checkbox").performClick()
        goBack()
        assertTrue("nothing to lose", isDismissed)
    }

    @Test
    fun `vacation left is shown while entering it`() {
        val schedule = WorkSchedule(listOf(WorkPeriod(yearlyVacationAllowance = 1)))
        compose.setContent {
            AddAbsenceDialog("2026-12-21", onDismiss = {}, onSave = {}, VacationAccounts(schedule, today = "2026-12-10"))
        }
        fun assertPreview(text: String) = compose.onNode(hasText(text) and hasAnyAncestor(hasTestTag("vacation_preview"))).assertExists()
        assertPreview("1 Urlaubstag, danach noch 0 für 2026")
        compose.onNodeWithTag("absence_end_date_input").performScrollTo().performClick()
        compose.onNodeWithText("23. Dezember 2026", substring = true).performClick()
        compose.onNodeWithTag("confirm_date_picker").performClick()
        assertPreview("3 Urlaubstage, damit 2 zu viel für 2026")
        compose.onNodeWithTag("absence_type_KRANKHEIT").performScrollTo().performClick()
        compose.onNodeWithTag("vacation_preview").assertDoesNotExist()
    }

    @Test
    fun `half a day off becomes a whole day of sickness`() {
        val vacation = Absence(1, "2026-12-21", AbsenceType.URLAUB, isHalfDay = true)
        var saved: Absence? = null
        compose.setContent { EditAbsenceDialog(vacation, emptyList(), onDismiss = {}, onDelete = {}, onSave = { saved = it }) }
        compose.onNodeWithTag("absence_half_day_checkbox").assertExists()
        compose.onNodeWithTag("absence_type_KRANKHEIT").performScrollTo().performClick()
        compose.onNodeWithTag("absence_half_day_checkbox").assertDoesNotExist()
        compose.onNodeWithTag("save_absence_button").performClick()
        assertEquals(vacation.copy(type = AbsenceType.KRANKHEIT, isHalfDay = false), saved)
    }

    @Test
    fun `only active locations and the one of the session can be selected`() {
        val session = WorkSession(1, "1970-01-01", 0, 8 * 3_600_000L, locationId = 1)
        var saved: WorkSession? = null
        val locations = listOf(
            WorkLocation(1, "Office", isArchived = true), WorkLocation(2, "Alt", isArchived = true), WorkLocation(3, "Neu")
        )
        compose.setContent { EditSessionDialog(session, listOf(session), locations, Transport.CAR, onDismiss = {}, onDelete = {}, onSave = { saved = it }) }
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
        compose.setContent { EditSessionDialog(session, listOf(session), locations, Transport.CAR, onDismiss = {}, onDelete = {}, onSave = { saved = it }) }
        compose.onNodeWithTag("save_edit_session_button").performClick()
        assertEquals(session, saved)
        compose.onNodeWithTag("edit_home_Home (archiviert)").performScrollTo().performClick()
        compose.onNodeWithTag("save_edit_session_button").performClick()
        assertEquals(session.copy(homeId = 2), saved)

        compose.onNodeWithTag("edit_chip_Home (archiviert)").performScrollTo().performClick()
        compose.onNodeWithTag("edit_home_Home").assertDoesNotExist()
        compose.onNodeWithTag("save_edit_session_button").performClick()
        assertEquals(2L to null, saved?.let { it.locationId to it.homeId })
    }

    @Test
    fun `way that differs is entered with an entry`() {
        val locations = listOf(WorkLocation(1, "Home", isHome = true), WorkLocation(2, "Office"))
        val session = WorkSession(1, "2026-07-01", 0, 3_600_000L, locationId = 2, homeId = 1, transportation = Transport.CAR)
        var saved: WorkSession? = null
        compose.setContent { EditSessionDialog(session, listOf(session), locations, Transport.CAR, onDismiss = {}, onDelete = {}, onSave = { saved = it }) }
        fun click(tag: String) = compose.onNodeWithTag(tag).performScrollTo().performClick()
        fun save() = compose.onNodeWithTag("save_edit_session_button").performClick()

        compose.onNodeWithTag("edit_trips_RETURN").assertDoesNotExist()
        click("edit_transport_PASSENGER")
        click("edit_trips_differ")
        click("edit_trips_RETURN")
        save()
        val withoutTrips = session.copy(transportation = Transport.PASSENGER)
        assertEquals(withoutTrips.copy(commuteTrips = CommuteTrips.RETURN), saved)

        click("edit_trips_differ")
        save()
        assertEquals(withoutTrips, saved)

        click("edit_trips_differ")
        click("edit_chip_Home")
        compose.onNodeWithTag("edit_trips_differ").assertDoesNotExist()
        save()
        assertEquals(session.copy(locationId = 1, homeId = null, transportation = null), saved)
    }

    @Test
    fun `an entry must not overlap another one`() {
        val morning = SessionInput("2026-06-01", "08:00", null, "12:00", "0").toSession(locationId = 1).copy(id = 1)
        val afternoon = SessionInput("2026-06-01", "11:00", null, "16:00", "0").toSession(locationId = 1).copy(id = 2)
        var saved: WorkSession? = null
        compose.setContent {
            EditSessionDialog(
                afternoon, listOf(morning, afternoon), listOf(WorkLocation(1, "Office")), Transport.CAR, onDismiss = {}, onDelete = {}, onSave = { saved = it }
            )
        }
        compose.onNodeWithTag("edit_notes_input").performScrollTo().performTextReplacement("Kunde")
        compose.onNodeWithTag("save_edit_session_button").performClick()
        assertEquals(afternoon.copy(notes = "Kunde"), saved)

        saved = null
        compose.onNodeWithTag("edit_end_date_input").performScrollTo().performClick()
        compose.onNodeWithText("Dienstag, 2. Juni 2026", substring = true).performClick()
        compose.onNodeWithTag("confirm_date_picker").performClick()
        compose.onNodeWithTag("save_edit_session_button").performClick()
        compose.onNodeWithTag("edit_error").performScrollTo()
            .assertTextEquals("Überschneidet sich mit einem anderen Eintrag (01.06.2026, 08:00 bis 12:00 Uhr)")
        assertNull(saved)
    }

    @Test
    fun `an entry moves to another day unless the time is taken there`() {
        val session = SessionInput("2026-06-01", "08:00", null, "12:00", "0").toSession(locationId = 1).copy(id = 1)
        val other = SessionInput("2026-06-03", "09:00", null, "10:00", "0").toSession(locationId = 1).copy(id = 2)
        var saved: WorkSession? = null
        compose.setContent {
            EditSessionDialog(
                session, listOf(session, other), listOf(WorkLocation(1, "Office")), Transport.CAR, onDismiss = {}, onDelete = {}, onSave = { saved = it }
            )
        }
        fun moveTo(day: String) {
            compose.onNodeWithTag("edit_date_input").performScrollTo().performClick()
            compose.onNodeWithText(day, substring = true).performClick()
            compose.onNodeWithTag("confirm_date_picker").performClick()
            compose.onNodeWithTag("save_edit_session_button").performClick()
        }
        moveTo("Mittwoch, 3. Juni 2026")
        compose.onNodeWithTag("edit_error").performScrollTo()
            .assertTextEquals("Überschneidet sich mit einem anderen Eintrag (03.06.2026, 09:00 bis 10:00 Uhr)")
        assertNull(saved)

        moveTo("Dienstag, 2. Juni 2026")
        val expected = SessionInput("2026-06-02", "08:00", null, "12:00", "0").toSession(locationId = 1).copy(id = 1)
        assertEquals(expected, saved?.copy(transportation = null))
    }

    @Test
    fun `a new entry is only added if the time is free`() {
        val running = SessionInput("2026-06-01", "09:00", null, null, "0").toSession(locationId = 1).copy(id = 1)
        var sessions by mutableStateOf(listOf(running))
        var saved: WorkSession? = null
        compose.setContent {
            ManualSessionDialog(1, Transport.CAR, sessions, listOf(WorkLocation(1, "Office")), "2026-06-01", onDismiss = {}, onSave = { saved = it })
        }
        compose.onNodeWithTag("save_manual_session_button").performClick()
        compose.onNodeWithTag("manual_error").performScrollTo()
            .assertTextEquals("Überschneidet sich mit einem anderen Eintrag (01.06.2026, 09:00 Uhr, läuft noch)")
        assertNull(saved)

        sessions = emptyList()
        compose.onNodeWithTag("save_manual_session_button").performClick()
        assertEquals("2026-06-01", saved?.date)
    }

    @Test
    fun `an entry that gets its location later is given the default transport`() {
        val session = WorkSession(1, "1970-01-01", 0, 8 * 3_600_000L)
        var saved: WorkSession? = null
        val locations = listOf(WorkLocation(1, "Office"), WorkLocation(2, "Home", isHome = true))
        compose.setContent {
            EditSessionDialog(session, listOf(session), locations, Transport.PUBLIC, onDismiss = {}, onDelete = {}, onSave = { saved = it })
        }
        compose.onNodeWithTag("edit_chip_Office").performScrollTo().performClick()
        compose.onNodeWithTag("save_edit_session_button").performClick()
        assertEquals(1L, saved?.locationId)
        assertEquals(Transport.PUBLIC, saved?.transportation)

        compose.onNodeWithTag("edit_chip_Home").performScrollTo().performClick()
        compose.onNodeWithTag("save_edit_session_button").performClick()
        assertEquals(2L, saved?.locationId)
        assertNull(saved?.transportation)
    }
}
