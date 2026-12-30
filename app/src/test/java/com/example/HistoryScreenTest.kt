package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.model.Absence
import com.example.data.model.AbsenceType
import com.example.data.model.UserProfile
import com.example.data.model.WorkSession
import com.example.ui.screens.HistoryContent
import com.example.ui.screens.HistoryScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import com.example.util.WorkSchedule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class HistoryScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `calendar changes the month and explains a day`() {
        compose.setContent {
            HistoryScreen(
                profile = UserProfile(),
                sessions = emptyList(),
                absences = listOf(Absence(1, "2027-01-04", "2027-01-05", AbsenceType.URLAUB)),
                today = "2026-12-29",
                locations = emptyList(),
                roadDistances = emptyList(),
                schedule = WorkSchedule(),
                onUpdateSession = { _, _ -> },
                onDeleteSession = {},
                onManualAdd = {},
                onAddAbsence = {},
                onDeleteAbsence = {}
            )
        }
        compose.onNodeWithTag("calendar_title").assertTextEquals("Dezember 2026")

        compose.onNodeWithTag("calendar_day_2026-12-25").performClick()
        compose.onNodeWithText("1. Weihnachtstag").assertIsDisplayed()

        // The newest entry of the month is selected
        compose.onNodeWithTag("calendar_next").performClick()
        compose.onNodeWithTag("calendar_title").assertTextEquals("Januar 2027")
        compose.onNodeWithTag("calendar_day_2027-01-04").assertIsSelected()
        compose.onNodeWithTag("calendar_day_2027-01-05").performClick()
        compose.onNodeWithText("Urlaub bis 05.01.27").assertIsDisplayed()

        compose.onNodeWithTag("calendar_today").performClick()
        compose.onNodeWithTag("calendar_title").assertTextEquals("Dezember 2026")
        compose.onNodeWithTag("calendar_day_2026-12-29").assertIsSelected()

        compose.onNodeWithTag("calendar_legend").assertDoesNotExist()
        compose.onNodeWithTag("calendar_legend_toggle").performClick()
        compose.onNodeWithTag("calendar_legend").assertIsDisplayed()
        compose.onNodeWithTag("calendar_legend_toggle").performClick()
        compose.onNodeWithTag("calendar_legend").assertDoesNotExist()
    }

    @Test
    fun `work and absences share one list that can be filtered`() {
        var deleted: Absence? = null
        val vacation = Absence(1, "2026-12-21", "2026-12-23", AbsenceType.URLAUB)
        compose.setContent {
            HistoryScreen(
                profile = UserProfile(),
                sessions = listOf(WorkSession(1, "2026-12-18", 0, 3_600_000L, locationId = 1)),
                absences = listOf(vacation),
                today = "2026-12-21",
                locations = emptyList(),
                roadDistances = emptyList(),
                schedule = WorkSchedule(),
                onUpdateSession = { _, _ -> },
                onDeleteSession = {},
                onManualAdd = {},
                onAddAbsence = {},
                onDeleteAbsence = { deleted = it }
            )
        }
        compose.onNodeWithTag("absence_card_1").assertExists()
        compose.onNodeWithTag("session_card_1").assertExists()

        compose.onNodeWithTag("history_filter_WORK").performClick()
        compose.onNodeWithTag("absence_card_1").assertDoesNotExist()
        compose.onNodeWithTag("session_card_1").assertExists()

        compose.onNodeWithTag("history_filter_ABSENCES").performClick()
        compose.onNodeWithTag("session_card_1").assertDoesNotExist()
        compose.onNodeWithTag("delete_absence_btn_1").performClick()
        compose.onNodeWithTag("confirm_delete_absence_btn").performClick()
        assertEquals(vacation, deleted)
    }

    private val addedSessions = mutableListOf<String>()
    private val addedAbsences = mutableListOf<String>()

    /** One session on every day from November 1st to December 28th. */
    private fun showTwoMonths() {
        val dates = (1..30).map { "2026-11-%02d".format(it) } + (1..28).map { "2026-12-%02d".format(it) }
        compose.setContent {
            HistoryContent(
                sessions = dates.mapIndexed { index, date -> WorkSession(index + 1L, date, 0, 3_600_000L, locationId = 1) },
                absences = emptyList(),
                today = "2026-12-29",
                locations = emptyList(),
                roadDistances = emptyList(),
                schedule = WorkSchedule(),
                onAddSession = { addedSessions += it },
                onEditSession = {},
                onDeleteSession = {},
                onAddAbsence = { addedAbsences += it },
                onDeleteAbsence = {}
            )
        }
    }

    private fun top(tag: String) = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot().top

    private fun assertAtTop(date: String) {
        compose.onNodeWithTag("calendar_day_$date").assertIsSelected()
        assertEquals(top("history_list").value, top("history_day_$date").value, 1f)
    }

    @Test
    fun `tapping a day moves the list, also to the oldest day`() {
        showTwoMonths()
        assertAtTop("2026-12-29")
        listOf("2026-12-10", "2026-12-28", "2026-12-01").forEach {
            compose.onNodeWithTag("calendar_day_$it").performClick()
            assertAtTop(it)
        }
        compose.onNodeWithTag("calendar_previous").performClick()
        assertAtTop("2026-11-30")
        compose.onNodeWithTag("calendar_day_2026-11-01").performClick()
        assertAtTop("2026-11-01")
    }

    @Test
    fun `scrolling the list moves the selection and makes the calendar compact`() {
        showTwoMonths()
        fun cellHeight(date: String) =
            compose.onNodeWithTag("calendar_day_$date").getUnclippedBoundsInRoot().let { it.bottom - it.top }
        assertEquals(40f, cellHeight("2026-12-15").value, 0.5f)

        compose.onNodeWithTag("calendar_day_2026-12-02").performClick()
        repeat(3) {
            compose.onNodeWithTag("history_list").performTouchInput {
                swipeUp(startY = bottom - 5, endY = bottom - 5 - 250.dp.toPx(), durationMillis = 1000)
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("calendar_title").assertTextEquals("November 2026")
        assertEquals(28f, cellHeight("2026-11-15").value, 0.5f)
        compose.onNodeWithTag("history_filter_ALL").assertDoesNotExist()

        // The button stays in the corner and adds entries for the day the list was scrolled to
        val selected = (1..30).map { "2026-11-%02d".format(it) }.single {
            compose.onAllNodes(hasTestTag("calendar_day_$it") and isSelected()).fetchSemanticsNodes().isNotEmpty()
        }
        val button = compose.onNodeWithTag("history_add").getUnclippedBoundsInRoot()
        val screen = compose.onNodeWithTag("history_screen").getUnclippedBoundsInRoot()
        assertEquals(16f, (screen.right - button.right).value, 1f)
        assertEquals(16f, (screen.bottom - button.bottom).value, 1f)
        compose.onNodeWithTag("history_add").performClick()
        compose.onNodeWithTag("add_session_item").performClick()
        assertEquals(listOf(selected), addedSessions)

        // Scrolling back a little restores the calendar
        compose.onNodeWithTag("history_list").performTouchInput {
            swipeDown(startY = top + 5, endY = top + 5 + 200.dp.toPx(), durationMillis = 1000)
        }
        compose.onNodeWithTag("history_filter_ALL").assertIsDisplayed()
    }

    @Test
    fun `entries are added for the selected day`() {
        showTwoMonths()
        compose.onNodeWithTag("calendar_day_2026-12-31").performClick()
        compose.onNodeWithTag("history_add").performClick()
        compose.onNodeWithTag("add_session_item").performClick()
        compose.onNodeWithTag("calendar_day_2026-12-11").performClick()
        compose.onNodeWithTag("history_add").performClick()
        compose.onNodeWithTag("add_absence_item").performClick()
        assertEquals(listOf("2026-12-31"), addedSessions)
        assertEquals(listOf("2026-12-11"), addedAbsences)
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp")
    fun `calendar and list are side by side in landscape`() {
        showTwoMonths()
        compose.onNodeWithTag("calendar_day_2026-12-10").performClick()
        assertAtTop("2026-12-10")
        assertEquals(16f, top("history_list").value, 1f)
    }

    @Test
    fun `every day is listed, with a filter only days with entries`() {
        showTwoMonths()
        // Neighbours without entries, across the turn of the year
        compose.onNodeWithTag("calendar_day_2026-12-31").performClick()
        assertAtTop("2026-12-31")
        compose.onNodeWithTag("history_day_2026-12-30").assertIsDisplayed()
        compose.onNodeWithTag("history_list").performTouchInput {
            swipeDown(startY = top + 5, endY = top + 5 + 150.dp.toPx(), durationMillis = 1000)
        }
        compose.onNodeWithTag("calendar_title").assertTextEquals("Januar 2027")

        // Far outside of the recorded time
        compose.onNodeWithTag("calendar_today").performClick()
        repeat(14) { compose.onNodeWithTag("calendar_previous").performClick() }
        compose.onNodeWithTag("calendar_title").assertTextEquals("Oktober 2025")
        assertAtTop("2025-10-01")

        compose.onNodeWithTag("calendar_today").performClick()
        compose.onNodeWithTag("history_filter_WORK").performClick()
        assertAtTop("2026-12-29")
        compose.onNodeWithTag("history_day_2026-12-28").assertIsDisplayed()
        compose.onNodeWithTag("history_day_2026-12-30").assertDoesNotExist()
    }
}
