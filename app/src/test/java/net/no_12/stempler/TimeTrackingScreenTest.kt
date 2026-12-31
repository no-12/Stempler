package net.no_12.stempler

import androidx.compose.ui.test.onNodeWithText
import net.no_12.stempler.location.SuggestionBasis
import net.no_12.stempler.location.PlaceSuggestion
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.Transport
import org.junit.Assert.assertEquals
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performClick
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.domain.WorkSchedule
import net.no_12.stempler.data.model.RoundingMode
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.ui.screens.TimeTrackingScreen
import net.no_12.stempler.ui.screens.TimeTrackingUiState

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class TimeTrackingScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private fun summary(label: String) =
        compose.onNode(hasText(label) and hasAnyAncestor(hasTestTag("today_summary_card")))

    private var endedForgotten = 0
    private var deletedAbsence: Long? = null

    @Composable
    private fun Screen(period: WorkPeriod, sessions: List<WorkSession>, liveSeconds: Long = 0, absences: List<Absence> = emptyList()) = TimeTrackingScreen(
        TimeTrackingUiState(
            "2026-09-22", activeSession = sessions.firstOrNull { it.endTimeMillis == null },
            sessions = sessions, todaySessions = sessions, schedule = WorkSchedule(listOf(period)), todayAbsences = absences
        ),
        liveDurationSeconds = liveSeconds,
        onStartWork = { _, _ -> }, onPauseWork = {}, onResumeWork = {}, onStopWork = {}, onEndForgottenWork = { endedForgotten++ }, onSimulateRfid = {},
        onUpdateSession = { _, _ -> }, onDeleteSession = {}, onDeleteAbsence = { deletedAbsence = it }, onRefreshLocation = {}
    )

    @Test
    fun `date, recorded time and target share one card`() {
        var period by mutableStateOf(WorkPeriod(dailyTargetHours = 7.5))
        var sessions by mutableStateOf(emptyList<WorkSession>())
        compose.setContent { Screen(period, sessions) }
        summary("Erfasst").assertTextEquals("Erfasst", "0h 00m")
        summary("Soll / Tag").assertTextEquals("Soll / Tag", "7,50 h")

        val minute = 60_000L
        sessions = listOf(
            WorkSession(1, "2026-09-22", 0, 100 * minute, locationId = 1),
            WorkSession(2, "2026-09-22", 200 * minute, 230 * minute, locationId = 1)
        )
        summary("Erfasst").assertTextEquals("Erfasst", "2h 10m")
        summary("Gerundet").assertTextEquals("Gerundet", "2,25 h")

        period = period.copy(roundingMode = RoundingMode.EXACT)
        compose.onNodeWithTag("today_summary_card").assertExists()
        compose.onAllNodes(hasText("Gerundet") and hasAnyAncestor(hasTestTag("today_summary_card"))).assertCountEquals(0)
    }

    @Test
    fun `absences of today are listed and count as recorded`() {
        val period = WorkPeriod(dailyTargetHours = 7.5)
        var sessions by mutableStateOf(listOf(WorkSession(1, "2026-09-22", 0, 130 * 60_000L, locationId = 1)))
        var absences by mutableStateOf(absences("2026-09-22", half = true))
        compose.setContent { Screen(period, sessions, absences = absences) }
        summary("Erfasst").assertTextEquals("Erfasst", "5h 55m")
        summary("Gerundet").assertTextEquals("Gerundet", "6,00 h")
        compose.onNodeWithTag("credited_today").assertTextEquals("davon Abwesenheit: 3h 45m")

        sessions = emptyList()
        absences = absences("2026-09-22")
        summary("Erfasst").assertTextEquals("Erfasst", "7h 30m")
        compose.onNodeWithTag("time_tracking_screen").performScrollToNode(hasTestTag("absence_card_1"))
        compose.onNodeWithTag("delete_absence_btn_1").performClick()
        compose.onNodeWithTag("confirm_delete_absence_btn").performClick()
        assertEquals(1L, deletedAbsence)
        absences = emptyList()
        compose.onNodeWithTag("credited_today").assertDoesNotExist()
    }

    @Test
    fun `recorded time keeps counting while a session is running`() {
        var liveSeconds by mutableStateOf(0L)
        // Uses the real clock: the first full minute is reached after a few seconds
        val start = System.currentTimeMillis() - 54_000
        val running = listOf(WorkSession(1, "2026-09-22", start, locationId = 1))
        compose.setContent { Screen(WorkPeriod(), running, liveSeconds) }
        summary("Erfasst").assertTextEquals("Erfasst", "0h 00m")

        Thread.sleep((start + 60_500 - System.currentTimeMillis()).coerceAtLeast(0))
        liveSeconds = 60
        summary("Erfasst").assertTextEquals("Erfasst", "0h 01m")
    }

    @Test
    fun `a suggestion that arrives late does not change where the user clocks in`() {
        val places = listOf(WorkLocation(1, "Home", isHome = true), WorkLocation(2, "Office"))
        var suggestion by mutableStateOf<PlaceSuggestion?>(null)
        var started: Pair<Long, Transport?>? = null
        compose.setContent {
            TimeTrackingScreen(
                TimeTrackingUiState("2026-09-22", locations = places, suggestion = suggestion), 0,
                onStartWork = { location, transport -> started = location.id to transport },
                {}, {}, {}, {}, {}, { _, _ -> }, {}, {}, {}
            )
        }
        compose.onNodeWithTag("start_work_button").performClick()
        suggestion = PlaceSuggestion(1, SuggestionBasis.POSITION)
        compose.onNodeWithText("Auto", substring = true).performClick()
        assertEquals(2L to Transport.CAR, started)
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
}
