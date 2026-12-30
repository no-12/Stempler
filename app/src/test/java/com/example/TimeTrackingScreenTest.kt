package com.example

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
import com.example.data.model.RoundingMode
import com.example.data.model.UserProfile
import com.example.data.model.WorkPeriod
import com.example.data.model.WorkSession
import com.example.ui.screens.TimeTrackingScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class TimeTrackingScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private fun summary(label: String) =
        compose.onNode(hasText(label) and hasAnyAncestor(hasTestTag("today_summary_card")))

    @Composable
    private fun Screen(period: WorkPeriod, sessions: List<WorkSession>, liveSeconds: Long = 0) = TimeTrackingScreen(
        activeSession = sessions.firstOrNull { it.endTimeMillis == null }, liveDurationSeconds = liveSeconds,
        profile = UserProfile(), schedule = com.example.util.WorkSchedule(listOf(period)), locations = emptyList(), roadDistances = emptyList(),
        today = "2026-09-22", todaySessions = sessions, suggestedLocationId = 1,
        onStartWork = { _, _ -> }, onPauseWork = {}, onResumeWork = {}, onStopWork = {}, onSimulateRfid = {},
        onManualAdd = {}, onUpdateSession = {}, onDeleteSession = {}, onRefreshLocation = {}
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
}
