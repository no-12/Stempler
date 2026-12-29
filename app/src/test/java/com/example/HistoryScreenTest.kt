package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.model.Absence
import com.example.data.model.AbsenceType
import com.example.data.model.UserProfile
import com.example.data.model.WorkSession
import com.example.ui.components.MonthCalendarCard
import com.example.ui.screens.HistoryScreen
import org.junit.Assert.assertEquals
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
    fun `calendar expands, changes the month and explains a day`() {
        compose.setContent {
            HistoryScreen(
                sessions = emptyList(),
                absences = listOf(Absence(1, "2027-01-04", "2027-01-05", AbsenceType.URLAUB)),
                today = "2026-12-29",
                locations = emptyList(),
                profile = UserProfile(),
                onUpdateSession = {},
                onDeleteSession = {},
                onManualAdd = { _, _, _, _, _, _, _ -> },
                onAddAbsence = {},
                onDeleteAbsence = {}
            )
        }
        compose.onNodeWithTag("calendar_title").assertDoesNotExist()
        compose.onNodeWithTag("calendar_toggle").performClick()
        compose.onNodeWithTag("calendar_title").assertTextEquals("Dezember 2026")

        compose.onNodeWithTag("calendar_day_2026-12-25").performClick()
        compose.onNodeWithText("Feiertag: 1. Weihnachtstag").assertIsDisplayed()

        compose.onNodeWithTag("calendar_next").performClick()
        compose.onNodeWithTag("calendar_title").assertTextEquals("Januar 2027")
        compose.onNodeWithTag("calendar_details").assertDoesNotExist()
        compose.onNodeWithTag("calendar_day_2027-01-05").performClick()
        compose.onNodeWithTag("calendar_details").assertIsDisplayed()

        compose.onNodeWithTag("calendar_today").performClick()
        compose.onNodeWithTag("calendar_title").assertTextEquals("Dezember 2026")
        compose.onNodeWithText("Dienstag, 29. Dezember 2026").assertIsDisplayed()

        compose.onNodeWithTag("calendar_legend").assertDoesNotExist()
        compose.onNodeWithTag("calendar_legend_toggle").performClick()
        compose.onNodeWithTag("calendar_legend").assertIsDisplayed()
        compose.onNodeWithTag("calendar_legend_toggle").performClick()
        compose.onNodeWithTag("calendar_legend").assertDoesNotExist()

        compose.onNodeWithTag("calendar_toggle").performClick()
        compose.onNodeWithTag("calendar_title").assertDoesNotExist()
    }

    @Test
    fun `work and absences share one list that can be filtered`() {
        var deleted: Absence? = null
        val vacation = Absence(1, "2026-12-21", "2026-12-23", AbsenceType.URLAUB)
        compose.setContent {
            HistoryScreen(
                sessions = listOf(WorkSession(1, "2026-12-18", 0, 3_600_000L)),
                absences = listOf(vacation),
                today = "2026-12-29",
                locations = emptyList(),
                profile = UserProfile(),
                onUpdateSession = {},
                onDeleteSession = {},
                onManualAdd = { _, _, _, _, _, _, _ -> },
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

    @Test
    fun `entries are added for the day selected in the calendar`() {
        var sessionDate: String? = null
        var absenceDate: String? = null
        compose.setContent {
            MonthCalendarCard(
                sessions = emptyList(),
                absences = emptyList(),
                profile = UserProfile(),
                today = "2026-12-29",
                onAddSession = { sessionDate = it },
                onAddAbsence = { absenceDate = it }
            )
        }
        compose.onNodeWithTag("calendar_toggle").performClick()
        compose.onNodeWithTag("calendar_add").assertDoesNotExist()

        compose.onNodeWithTag("calendar_day_2026-12-10").performClick()
        compose.onNodeWithTag("calendar_add").performClick()
        compose.onNodeWithTag("add_session_item").performClick()
        assertEquals("2026-12-10", sessionDate)

        compose.onNodeWithTag("calendar_day_2026-12-11").performClick()
        compose.onNodeWithTag("calendar_add").performClick()
        compose.onNodeWithTag("add_absence_item").performClick()
        assertEquals("2026-12-11", absenceDate)
    }
}
