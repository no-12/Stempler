package net.no_12.stempler

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import net.no_12.stempler.data.backup.AutoBackupFailure
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.domain.Totals
import net.no_12.stempler.domain.WorkSchedule
import net.no_12.stempler.location.DevicePlace
import net.no_12.stempler.ui.screens.TimeTrackingScreen
import net.no_12.stempler.ui.screens.TimeTrackingUiState
import net.no_12.stempler.ui.theme.LocalShowPlaceWarnings
import net.no_12.stempler.util.TimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class TimeTrackingScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private fun summary(label: String) =
        compose.onNode(hasText(label) and hasAnyAncestor(hasTestTag("today_summary_card")))

    private var endedForgotten = 0
    private var deletedAbsence: Long? = null
    private var savedPeriod: WorkPeriod? = null

    @Composable
    private fun Screen(period: WorkPeriod, sessions: List<WorkSession>, liveSeconds: Long = 0, absences: List<Absence> = emptyList()) = TimeTrackingScreen(
        TimeTrackingUiState(
            "2026-09-22", activeSession = sessions.firstOrNull { it.endTimeMillis == null },
            sessions = sessions, todaySessions = sessions, schedule = WorkSchedule(listOf(period)), todayAbsences = absences
        ),
        liveDurationSeconds = liveSeconds,
        onStartWork = {}, onPauseWork = {}, onResumeWork = {}, onStopWork = {}, onEndForgottenWork = { endedForgotten++ },
        entryActions = entryActions(onDeleteAbsence = { deletedAbsence = it }), onRefreshLocation = {}, onSavePeriod = { savedPeriod = it }
    )

    @Test
    fun `date, recorded time and what is left share one card`() {
        var period by mutableStateOf(WorkPeriod(dailyTargetHours = 7.5))
        var sessions by mutableStateOf(emptyList<WorkSession>())
        compose.setContent { Screen(period, sessions) }
        summary("Erfasst").assertTextEquals("Erfasst", "0h 00m")
        summary("Soll").assertTextEquals("Soll", "7h 30m")
        summary("Noch").assertTextEquals("Noch", "7h 30m")

        val minute = 60_000L
        sessions = listOf(
            WorkSession(1, "2026-09-22", 0, 100 * minute, locationId = 1),
            WorkSession(2, "2026-09-22", 200 * minute, 230 * minute, locationId = 1)
        )
        summary("Erfasst").assertTextEquals("Erfasst", "2h 10m")
        summary("Noch").assertTextEquals("Noch", "5h 20m")
        compose.onNodeWithTag("target_reached_at").assertDoesNotExist()

        period = period.copy(dailyTargetHours = 2.0)
        summary("Mehr").assertTextEquals("Mehr", "+0h 10m")
        // 2026-09-22 is a Tuesday
        period = period.copy(regularWorkDaysCsv = "1,3")
        compose.onNodeWithTag("day_off").assertExists()
        summary("Soll").assertDoesNotExist()
    }

    @Test
    fun `the button stays in place and totals are shown once something is recorded`() {
        val estimated = WorkSession(1, "2026-09-21", 0, 3_600_000L, isEndEstimated = true)
        var state by mutableStateOf(TimeTrackingUiState("2026-09-22"))
        compose.setContent {
            TimeTrackingScreen(state, 0, onStartWork = {}, {}, {}, {}, {}, entryActions(), {}, {})
        }
        fun top() = compose.onNodeWithTag("start_work_button").getUnclippedBoundsInRoot().top
        val before = top()
        compose.onNodeWithTag("totals").assertDoesNotExist()
        state = state.copy(
            sessions = listOf(estimated), uncheckedSessions = listOf(estimated), backupFailure = AutoBackupFailure.NOT_WRITTEN, totals = Totals(-1.5, 12.5)
        )
        assertEquals(before, top())
        compose.onNodeWithTag("time_tracking_screen").performScrollToNode(hasTestTag("totals"))
        fun total(label: String) = compose.onNode(hasText(label) and hasAnyAncestor(hasTestTag("totals")))
        total("Überstunden gesamt").assertTextEquals("Überstunden gesamt", "−1h 30m")
        total("Resturlaub").assertTextEquals("Resturlaub", "12,5 Tage")
    }

    @Test
    fun `while working it is shown when the target is reached`() {
        val minute = 60_000L
        val now = System.currentTimeMillis()
        val done = WorkSession(1, "2026-09-22", 0, 100 * minute, locationId = 1)
        val running = WorkSession(2, "2026-09-22", now - 60 * minute, pauseDurationSeconds = 20 * 60, locationId = 1)
        fun state(active: WorkSession, vararg others: WorkSession, half: Boolean = false) = TimeTrackingUiState(
            "2026-09-22", activeSession = active, todaySessions = others.toList() + active,
            schedule = WorkSchedule(listOf(WorkPeriod(dailyTargetHours = 8.0))),
            todayAbsences = if (half) absences("2026-09-22", half = true) else emptyList()
        )
        assertEquals(now + (480 - 40) * minute, state(running).targetReachedAt)
        assertEquals(now + (480 - 40 - 100) * minute, state(running, done).targetReachedAt)
        assertEquals(now + (240 - 40) * minute, state(running, half = true).targetReachedAt)
        assertEquals(null, state(running.copy(currentPauseStartMillis = now)).targetReachedAt)

        compose.setContent { Screen(WorkPeriod(), listOf(running)) }
        compose.onNodeWithTag("target_reached_at").assertTextEquals("Soll erreicht um ${TimeUtils.formatTime(now + 440 * minute)} Uhr")
    }

    @Test
    @Config(qualifiers = "w320dp-h470dp") // text fields in dialogs never settle otherwise
    fun `absences of today are listed and count as recorded`() {
        val period = WorkPeriod(dailyTargetHours = 7.5)
        var sessions by mutableStateOf(listOf(WorkSession(1, "2026-09-22", 0, 130 * 60_000L, locationId = 1)))
        var absences by mutableStateOf(absences("2026-09-22", half = true))
        compose.setContent { Screen(period, sessions, absences = absences) }
        summary("Erfasst").assertTextEquals("Erfasst", "5h 55m")
        summary("Noch").assertTextEquals("Noch", "1h 35m")
        compose.onNodeWithTag("credited_today").assertTextEquals("davon Abwesenheit: 3h 45m")

        sessions = emptyList()
        absences = absences("2026-09-22")
        summary("Erfasst").assertTextEquals("Erfasst", "7h 30m")
        compose.onNodeWithTag("time_tracking_screen").performScrollToNode(hasTestTag("absence_card_1"))
        compose.onNodeWithTag("absence_card_1").performClick()
        compose.onNodeWithTag("delete_entry").performClick()
        assertEquals(1L, deletedAbsence)
        absences = emptyList()
        compose.onNodeWithTag("credited_today").assertDoesNotExist()
    }

    @Test
    fun `recorded time keeps counting while a session is running`() {
        var liveSeconds by mutableStateOf(0L)
        // The real clock: the first full minute is reached after 6 seconds
        val start = System.currentTimeMillis() - 54_000
        val running = listOf(WorkSession(1, "2026-09-22", start, locationId = 1))
        compose.setContent { Screen(WorkPeriod(), running, liveSeconds) }
        summary("Erfasst").assertTextEquals("Erfasst", "0h 00m")

        Thread.sleep((start + 60_500 - System.currentTimeMillis()).coerceAtLeast(0))
        liveSeconds = 60
        summary("Erfasst").assertTextEquals("Erfasst", "0h 01m")
        compose.onNodeWithTag("time_tracking_screen").performScrollToNode(hasTestTag("session_card_1"))
        compose.onNodeWithTag("session_net_1", useUnmergedTree = true).assertTextEquals("0h 01m")
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // measures text with real fonts
    fun `the buttons are not cut off with a large font`() {
        var scale by mutableStateOf(1f)
        val running = listOf(WorkSession(1, "2026-09-22", System.currentTimeMillis(), locationId = 1))
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, scale)) { Screen(WorkPeriod(), running) }
        }
        for (current in listOf(1f, 1.5f, 2f)) {
            scale = current
            for (text in listOf("Pause", "Feierabend")) {
                val layouts = mutableListOf<TextLayoutResult>()
                compose.onNode(hasText(text), useUnmergedTree = true)
                    .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                // A word that does not fit is broken into two lines
                assertEquals("$text at $current", 1, layouts.single().lineCount)
                assertFalse("$text at $current", layouts.single().didOverflowHeight)
            }
        }
    }

    @Test
    fun `without a choice work starts at once and the position decides`() {
        val places = listOf(WorkLocation(1, "Home", isHome = true), WorkLocation(2, "Office"))
        var suggestion by mutableStateOf<DevicePlace?>(DevicePlace.Known(places[1]))
        val started = mutableListOf<Long?>()
        compose.setContent {
            TimeTrackingScreen(
                TimeTrackingUiState("2026-09-22", locations = places, suggestion = suggestion), 0,
                onStartWork = { started += it?.id },
                {}, {}, {}, {}, entryActions(), {}, {}
            )
        }
        compose.onNodeWithText("Per Standort erkannt: Office").assertExists()
        compose.onNodeWithTag("start_work_button").performClick()
        assertEquals(listOf<Long?>(null), started)

        compose.onNodeWithTag("select_workplace_Office").performClick()
        suggestion = DevicePlace.Known(places[0])
        compose.onNodeWithTag("start_work_button").performClick()
        assertEquals(2L, started.last())
        compose.onNodeWithTag("select_workplace_Home").performClick()
        compose.onNodeWithTag("start_work_button").performClick()
        assertEquals(1L, started.last())
    }

    @Test
    @Config(qualifiers = "w320dp-h470dp") // text fields in dialogs never settle otherwise
    fun `an unknown location is a warning and can be added`() {
        val session = WorkSession(1, "2026-09-22", System.currentTimeMillis() - 3_600_000L)
        val state = TimeTrackingUiState(
            "2026-09-22", activeSession = session, sessions = listOf(session), todaySessions = listOf(session),
            locations = listOf(WorkLocation(1, "Office")), locatingIds = setOf(1)
        )
        var showWarnings by mutableStateOf(false)
        var shown by mutableStateOf(state)
        var saved: WorkSession? = null
        compose.setContent {
            CompositionLocalProvider(LocalShowPlaceWarnings provides showWarnings) {
                TimeTrackingScreen(
                    shown, 0, onStartWork = {},
                    {}, {}, {}, {}, entryActions(onUpdateSession = { _, after -> saved = after }), {}, {}
                )
            }
        }
        compose.onNodeWithText("Arbeit läuft: Standort wird bestimmt …").assertExists()
        compose.onNodeWithTag("unknown_place_card").assertDoesNotExist()

        shown = state.copy(locatingIds = emptySet())
        compose.onNodeWithText("Arbeit läuft: Arbeitsort unbekannt").assertExists()
        compose.onNodeWithTag("unknown_place_card").assertDoesNotExist()
        showWarnings = true
        compose.onNodeWithTag("time_tracking_screen").performScrollToNode(hasTestTag("unknown_place_card"))
        compose.onNodeWithTag("choose_unknown_place").performClick()
        compose.onNodeWithTag("edit_unknown_place").assertExists()
        compose.onNodeWithTag("edit_chip_Office").performScrollTo().performClick()
        compose.onNodeWithTag("edit_unknown_place").assertDoesNotExist()
        compose.onNodeWithTag("save_edit_session_button").performClick()
        assertEquals(1L, saved?.locationId)
    }

    @Test
    fun `only a session that runs far too long offers to add its end`() {
        fun since(hours: Int) = listOf(WorkSession(1, "2026-09-21", System.currentTimeMillis() - hours * 3_600_000L, locationId = 1))
        var sessions by mutableStateOf(since(hours = 15))
        compose.setContent { Screen(WorkPeriod(), sessions) }
        compose.onNodeWithTag("forgotten_work_card").assertDoesNotExist()
        sessions = since(hours = 17)
        compose.onNodeWithTag("end_forgotten_work").performClick()
        assertEquals(1, endedForgotten)
    }

    @Test
    @Config(qualifiers = "w320dp-h470dp") // text fields in dialogs never settle otherwise
    fun `adding the location does not confirm an estimated end`() {
        val session = WorkSession(1, "2026-09-22", 0, 8 * 3_600_000L, isEndEstimated = true)
        val saved = mutableListOf<WorkSession>()
        compose.setContent {
            TimeTrackingScreen(
                TimeTrackingUiState(
                    "2026-09-23", sessions = listOf(session), uncheckedSessions = listOf(session), locations = listOf(WorkLocation(1, "Office"))
                ),
                0, onStartWork = {},
                {}, {}, {}, {}, entryActions(onUpdateSession = { _, after -> saved += after }), {}, {}
            )
        }
        fun saveFrom(button: String) {
            compose.onNodeWithTag("time_tracking_screen").performScrollToNode(hasTestTag(button))
            compose.onNodeWithTag(button).performClick()
            compose.onNodeWithTag("edit_chip_Office").performScrollTo().performClick()
            compose.onNodeWithTag("save_edit_session_button").performClick()
        }
        saveFrom("edit_estimated_end_1")
        saveFrom("choose_unknown_place")
        assertEquals(listOf(false, true), saved.map { it.isEndEstimated })
        assertEquals(listOf<Long?>(1, 1), saved.map { it.locationId })
    }

    @Test
    @Config(qualifiers = "w320dp-h470dp") // text fields in dialogs never settle otherwise
    fun `the working time can be checked until something is recorded`() {
        var sessions by mutableStateOf(emptyList<WorkSession>())
        compose.setContent { Screen(WorkPeriod(id = 1), sessions) }
        compose.onNodeWithTag("time_tracking_screen").performScrollToNode(hasTestTag("first_setup_card"))
        compose.onNodeWithText("8 Std. / Tag, Mo–Fr").assertExists()
        compose.onNodeWithTag("first_setup_edit").performScrollTo().performClick()
        compose.onNodeWithTag("period_hours").performScrollTo().performTextReplacement("7,5")
        compose.onNodeWithTag("save_period").performClick()
        assertEquals(WorkPeriod(id = 1, dailyTargetHours = 7.5), savedPeriod)
        compose.onNodeWithTag("save_period").assertDoesNotExist()

        sessions = listOf(WorkSession(1, "2026-09-22", 0, 60_000L, locationId = 1))
        compose.onNodeWithTag("first_setup_card").assertDoesNotExist()
    }

    @Test
    fun `an unknown place is only a problem once a position is set up`() {
        val places = listOf(WorkLocation(1, "Home", isHome = true), WorkLocation(2, "Office"))
        var locations by mutableStateOf(places)
        compose.setContent {
            TimeTrackingScreen(
                TimeTrackingUiState("2026-09-22", locations = locations, suggestion = DevicePlace.Unknown.NO_PERMISSION), 0,
                onStartWork = {}, {}, {}, {}, {}, entryActions(), {}, {}
            )
        }
        compose.onNodeWithText("Arbeitsort wählen").assertExists()
        compose.onNodeWithTag("detection_hint").assertExists()
        compose.onNodeWithText("Standort nicht freigegeben").assertDoesNotExist()
        compose.onNodeWithTag("allow_location_button").assertDoesNotExist()

        locations = listOf(places[0], places[1].copy(latitude = 50.0, longitude = 8.0))
        compose.onNodeWithText("Standort nicht freigegeben").assertExists()
        compose.onNodeWithTag("allow_location_button").assertExists()
        compose.onNodeWithTag("detection_hint").assertDoesNotExist()
    }

    @Test
    fun `during a pause work can be resumed or ended`() {
        val calls = mutableListOf<String>()
        val session = WorkSession(1, "2026-09-22", System.currentTimeMillis() - 3_600_000L, currentPauseStartMillis = System.currentTimeMillis(), locationId = 1)
        compose.setContent {
            TimeTrackingScreen(
                TimeTrackingUiState("2026-09-22", activeSession = session, sessions = listOf(session), todaySessions = listOf(session)), 0,
                onStartWork = {}, onPauseWork = {}, onResumeWork = { calls += "resume" }, onStopWork = { calls += "stop" },
                onEndForgottenWork = {}, entryActions(), {}, {}
            )
        }
        compose.onNodeWithTag("pause_work_button").assertDoesNotExist()
        compose.onNodeWithTag("resume_work_button").performClick()
        compose.onNodeWithTag("stop_work_button").performClick()
        assertEquals(listOf("resume", "stop"), calls)
    }
}
