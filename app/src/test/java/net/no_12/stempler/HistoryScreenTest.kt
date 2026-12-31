package net.no_12.stempler

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import net.no_12.stempler.ui.components.EntrySelection
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.ui.screens.HistoryContent
import net.no_12.stempler.ui.screens.HistoryScreen
import net.no_12.stempler.ui.screens.HistoryUiState
import net.no_12.stempler.domain.WorkSchedule

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class HistoryScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `calendar changes the month and explains a day`() {
        compose.setContent {
            HistoryScreen(
                HistoryUiState(
                    absences = absences("2027-01-04", "2027-01-05"),
                    today = "2026-12-29"
                ),
                onUpdateSession = { _, _ -> },
                onDeleteSession = {},
                onManualAdd = {},
                onAddAbsence = {},
                onDeleteAbsence = {},
                onDeleteEntries = { deletedEntries += it },
                onUpdateAbsence = {}
            )
        }
        compose.onNodeWithTag("calendar_title").assertTextEquals("Dezember 2026")

        compose.onNodeWithTag("calendar_day_2026-12-25").performClick()
        compose.onNodeWithText("1. Weihnachtstag").assertIsDisplayed()

        // The newest entry of the month is selected
        compose.onNodeWithTag("calendar_next").performClick()
        compose.onNodeWithTag("calendar_title").assertTextEquals("Januar 2027")
        compose.onNodeWithTag("calendar_day_2027-01-05").assertIsSelected()
        // Every day has its own entry
        compose.onNodeWithTag("absence_card_2").assertIsDisplayed()
        compose.onNodeWithTag("absence_card_1").assertIsDisplayed()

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
    fun `an unknown location is marked in the calendar and in the list`() {
        compose.setContent {
            HistoryScreen(
                HistoryUiState(sessions = listOf(WorkSession(1, "2026-12-29", 0, 3_600_000L)), today = "2026-12-29"),
                { _, _ -> }, {}, {}, {}, {}, {}, {}
            )
        }
        compose.onNodeWithTag("calendar_day_2026-12-29")
            .assertContentDescriptionEquals("29. Dezember 2026, heute: Arbeit: 1h 00m, Arbeitsort unbekannt")
        compose.onNodeWithText("Arbeitsort unbekannt").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h891dp") // text fields of dialogs never settle on wider screens in Robolectric
    fun `work and absences share one list that can be filtered`() {
        var deleted: Long? = null
        var updated: Absence? = null
        val vacation = Absence(1, "2026-12-21", AbsenceType.URLAUB)
        val sick = Absence(2, "2026-12-21", AbsenceType.KRANKHEIT)
        compose.setContent {
            HistoryScreen(
                HistoryUiState(
                    sessions = listOf(WorkSession(1, "2026-12-18", 0, 3_600_000L, locationId = 1)),
                    absences = listOf(vacation, sick),
                    today = "2026-12-21"
                ),
                onUpdateSession = { _, _ -> },
                onDeleteSession = {},
                onManualAdd = {},
                onAddAbsence = {},
                onDeleteAbsence = { deleted = it },
                onDeleteEntries = {},
                onUpdateAbsence = { updated = it }
            )
        }
        compose.onNodeWithTag("absence_card_1").assertExists()
        compose.onNodeWithTag("session_card_1").assertExists()

        compose.onNodeWithTag("history_filter_WORK").performClick()
        compose.onNodeWithTag("absence_card_1").assertDoesNotExist()
        compose.onNodeWithTag("session_card_1").assertExists()

        compose.onNodeWithTag("history_filter_ABSENCES").performClick()
        compose.onNodeWithTag("session_card_1").assertDoesNotExist()
        fun open(tag: String) {
            compose.onNodeWithTag("history_list").performScrollToNode(hasTestTag(tag))
            compose.onNodeWithTag(tag).performClick()
        }
        open("absence_card_1")
        // Every type is only possible once a day
        compose.onNodeWithTag("absence_type_KRANKHEIT").performScrollTo().performClick()
        compose.onNodeWithTag("save_absence_button").assertIsNotEnabled()
        compose.onNodeWithTag("absence_type_SONDERURLAUB").performScrollTo().performClick()
        compose.onNodeWithTag("absence_half_day_checkbox").performScrollTo().performClick()
        compose.onNodeWithTag("save_absence_button").performClick()
        assertEquals(vacation.copy(type = AbsenceType.SONDERURLAUB, isHalfDay = true), updated)
        compose.onNodeWithTag("save_absence_button").assertDoesNotExist()

        // Not deleting leads back to the editor
        open("absence_card_1")
        compose.onNodeWithTag("delete_entry").performClick()
        compose.onNodeWithTag("cancel_delete_button").performClick()
        assertEquals(null, deleted)
        compose.onNodeWithTag("delete_entry").performClick()
        compose.onNodeWithTag("confirm_delete_button").performClick()
        assertEquals(vacation.id, deleted)
        compose.onNodeWithTag("save_absence_button").assertDoesNotExist()
    }

    private val deletedEntries = mutableListOf<EntrySelection>()

    @Test
    fun `several entries can be selected and deleted together`() {
        val restoration = StateRestorationTester(compose)
        var sessions by mutableStateOf((1L..2).map { WorkSession(it, "2026-12-1$it", 0, 3_600_000L, locationId = 1) })
        restoration.setContent {
            HistoryScreen(
                HistoryUiState("2026-12-15", sessions, absences("2026-12-14", "2026-12-15")),
                onUpdateSession = { _, _ -> },
                onDeleteSession = {},
                onManualAdd = {},
                onAddAbsence = {},
                onDeleteAbsence = {},
                onDeleteEntries = { deletedEntries += it },
                onUpdateAbsence = {}
            )
        }
        fun assertCount(text: String) = compose.onNodeWithTag("selection_count").assertTextEquals(text)
        fun card(tag: String) = compose.onNodeWithTag("history_list").performScrollToNode(hasTestTag(tag))
            .let { compose.onNodeWithTag(tag) }

        // A long press starts the selection, the button to add and those of the cards are gone
        card("absence_card_2").performTouchInput { longClick() }
        assertCount("1 ausgewählt")
        compose.onNodeWithTag("absence_card_2").assertIsOn()
        listOf("history_add", "save_absence_button", "history_filter_ALL").forEach { compose.onNodeWithTag(it).assertDoesNotExist() }
        card("absence_card_1").performClick()
        card("session_card_2").performClick()
        card("session_card_1").performClick()
        assertCount("4 ausgewählt")
        card("absence_card_2").performClick()
        restoration.emulateSavedInstanceStateRestore()
        assertCount("3 ausgewählt")

        // Entries that vanish meanwhile are no longer counted
        sessions = sessions.take(1)
        assertCount("2 ausgewählt")
        compose.onNodeWithTag("delete_selection").performClick()
        compose.onNodeWithText("1 Arbeitszeit und 1 Abwesenheit löschen?").assertIsDisplayed()
        compose.onNodeWithTag("dismiss_dialog").performClick()
        assertCount("2 ausgewählt")
        assertEquals(emptyList<EntrySelection>(), deletedEntries)
        compose.onNodeWithTag("delete_selection").performClick()
        compose.onNodeWithTag("confirm_delete_selection").performClick()
        assertEquals(listOf(EntrySelection(setOf(1), setOf(1))), deletedEntries)
        compose.onNodeWithTag("selection_bar").assertDoesNotExist()
    }

    @Test
    fun `selecting can be started with the button and left with the back key`() {
        lateinit var back: OnBackPressedDispatcher
        compose.setContent {
            back = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
            HistoryScreen(
                HistoryUiState("2026-12-15", absences = absences("2026-12-15")),
                { _, _ -> }, {}, {}, {}, {}, {}, {}
            )
        }
        repeat(2) { round ->
            compose.onNodeWithTag("start_selection").performClick()
            compose.onNodeWithTag("selection_count").assertTextEquals("Einträge antippen")
            compose.onNodeWithTag("delete_selection").assertIsNotEnabled()
            compose.onNodeWithTag("absence_card_1").performClick()
            compose.onNodeWithTag("selection_count").assertTextEquals("1 ausgewählt")
            if (round == 0) compose.runOnIdle { back.onBackPressed() } else compose.onNodeWithTag("cancel_selection").performClick()
            compose.onNodeWithTag("selection_bar").assertDoesNotExist()
        }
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
                now = 0,
                locations = emptyList(),
                schedule = WorkSchedule(),
                onAddSession = { addedSessions += it },
                onEditSession = {},
                onAddAbsence = { addedAbsences += it },
                onEditAbsence = {},
                onDeleteEntries = { deletedEntries += it }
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

    @Test
    fun `swiping the calendar sideways changes the month`() {
        showTwoMonths()
        fun swipe(day: String, dx: Dp, dy: Dp = 0.dp) {
            compose.onNodeWithTag("calendar_day_$day").performTouchInput {
                swipe(center, center + Offset(dx.toPx(), dy.toPx()))
            }
            compose.waitForIdle()
        }
        swipe("2026-12-16", dx = 150.dp)
        compose.onNodeWithTag("calendar_title").assertTextEquals("November 2026")
        assertAtTop("2026-11-30")
        swipe("2026-11-18", dx = (-150).dp)
        compose.onNodeWithTag("calendar_title").assertTextEquals("Dezember 2026")
        assertAtTop("2026-12-29")

        // Vertically it still scrolls the list
        swipe("2026-12-16", dx = 0.dp, dy = (-100).dp)
        compose.onNodeWithTag("calendar_title").assertTextEquals("Dezember 2026")
        compose.onNodeWithTag("calendar_day_2026-12-29").assertIsNotSelected()
        // Days can still be tapped
        compose.onNodeWithTag("calendar_day_2026-12-10").performClick()
        assertAtTop("2026-12-10")
    }

    @Test
    fun `the day sums up several entries and rounding is only mentioned if it changes something`() {
        val minute = 60_000L
        var sessions by mutableStateOf(listOf(WorkSession(1, "2026-12-21", 0, 60 * minute, locationId = 1)))
        compose.setContent {
            HistoryScreen(HistoryUiState("2026-12-21", sessions), { _, _ -> }, {}, {}, {}, {}, {}, {})
        }
        compose.onNodeWithText("1h 00m").assertIsDisplayed()
        compose.onNodeWithText("erundet", substring = true).assertDoesNotExist()
        sessions = sessions + WorkSession(2, "2026-12-21", 90 * minute, 112 * minute, locationId = 1)
        compose.onNodeWithText("1h 22m · gerundet 1h 15m").assertIsDisplayed()
        compose.onNodeWithText("Gerundet 0h 15m").assertIsDisplayed()
    }

    @Test
    fun `the calendar still follows the list after a day was tapped while dragging it`() {
        showTwoMonths()
        val list = compose.onNodeWithTag("history_list")
        list.performTouchInput {
            down(Offset(centerX, bottom - 5))
            repeat(5) { moveBy(Offset(0f, -20.dp.toPx())) }
        }
        // A second finger
        compose.onNodeWithTag("calendar_day_2026-12-10").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithTag("calendar_day_2026-12-10").assertIsSelected()
        list.performTouchInput {
            repeat(15) { moveBy(Offset(0f, -20.dp.toPx())) }
            up()
        }
        compose.onNodeWithTag("calendar_day_2026-12-10").assertIsNotSelected()
    }

    @Test
    fun `the time of a running session keeps counting`() {
        val session = WorkSession(1, "2026-12-29", 0, locationId = 1)
        var state by mutableStateOf(HistoryUiState("2026-12-29", listOf(session), now = 60 * 60_000L))
        compose.setContent { HistoryScreen(state, { _, _ -> }, {}, {}, {}, {}, {}, {}) }
        compose.onNodeWithTag("session_net_1", useUnmergedTree = true).assertTextEquals("1h 00m")
        state = state.copy(now = 90 * 60_000L)
        compose.onNodeWithTag("session_net_1", useUnmergedTree = true).assertTextEquals("1h 30m")
    }
}
