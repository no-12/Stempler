package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.data.model.Absence
import com.example.data.model.AbsenceType
import com.example.data.model.WorkPeriod
import com.example.data.model.WorkSession
import com.example.ui.components.PeriodUnit
import com.example.ui.screens.StatisticsScreen
import com.example.ui.screens.StatisticsUiState
import com.example.ui.screens.move
import com.example.ui.screens.rangeAt
import com.example.ui.screens.titleAt
import com.example.util.Overview
import com.example.util.VacationAccounts
import com.example.util.WorkBalance
import com.example.util.WorkSchedule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class OverviewTest {

    @get:Rule
    val compose = createComposeRule()

    private val schedule = WorkSchedule(listOf(WorkPeriod(dailyTargetHours = 8.0)))

    private fun session(id: Long, date: String, hours: Double) =
        WorkSession(id, date, 0, (hours * 3_600_000).toLong(), locationId = 1)

    // Week from 28.12.2026 to 03.01.2027, New Year's Day is a Friday
    private val sessions = listOf(
        session(1, "2026-12-27", 5.0),
        session(2, "2026-12-28", 9.0),
        session(3, "2026-12-29", 4.0),
        session(4, "2026-12-29", 3.0),
        session(5, "2027-01-02", 2.0),
        session(6, "2027-01-04", 8.0)
    )
    private val absences = listOf(Absence(1, "2026-12-30", "2026-12-31", AbsenceType.URLAUB))

    @Test
    fun `weeks start on monday and can cross the turn of the year`() {
        for (day in listOf("2026-12-28", "2026-12-31", "2027-01-01", "2027-01-03")) {
            assertEquals("2026-12-28" to "2027-01-03", WorkBalance.weekRange(day))
            assertEquals(53, WorkBalance.weekNumber(day))
        }
        assertEquals(1, WorkBalance.weekNumber("2027-01-04"))
        assertEquals(1, WorkBalance.weekNumber("2024-12-30"))
        assertEquals("2028-02-28" to "2028-03-05", WorkBalance.weekRange("2028-02-29"))
        // Switch to daylight saving time
        assertEquals("2026-03-23" to "2026-03-29", WorkBalance.weekRange("2026-03-29"))
    }

    @Test
    fun `a week counts sessions, absences and holidays of its days only`() {
        val week = Overview.calculate(sessions, absences, schedule, "2026-12-28", "2027-01-03", today = "2027-01-10")
        assertEquals(18.0, week.workedHoursRounded, 0.0)
        assertEquals(2.0, week.vacationDays, 0.0)
        assertEquals(32.0, week.balance.targetHours, 0.0) // four days, Friday is a holiday
        assertEquals(2.0, week.balance.overtimeHours, 0.0)
    }

    @Test
    fun `moving keeps the period close to the day shown`() {
        val today = "2026-12-30"
        assertEquals("2027-01-06", PeriodUnit.WEEK.move(today, 1, today))
        assertEquals("2026-11-01", PeriodUnit.MONTH.move(today, -1, today))
        assertEquals("2027-01-01", PeriodUnit.MONTH.move(today, 1, today))
        assertEquals(today, PeriodUnit.MONTH.move("2026-11-01", 1, today))
        assertEquals("2025-12-01", PeriodUnit.YEAR.move(today, -1, today))
        assertEquals(today, PeriodUnit.YEAR.move("2025-12-01", 1, today))
        assertEquals("2026-02-01" to "2026-02-28", PeriodUnit.MONTH.rangeAt("2026-02-10"))
        assertEquals("Februar 2026", PeriodUnit.MONTH.titleAt("2026-02-10"))
    }

    @Test
    fun `the week lists every day`() {
        var date by mutableStateOf("2026-12-30")
        compose.setContent {
            StatisticsScreen(
                StatisticsUiState(
                    today = "2026-12-30",
                    date = date,
                    schedule = schedule,
                    vacationAccounts = VacationAccounts(schedule, emptyMap(), absences, 2026, "2026-12-30"),
                    sessions = sessions,
                    absences = absences
                ),
                onDateChange = { date = it }
            )
        }
        compose.onNodeWithTag("period_title").assertTextEquals("Dezember 2026")
        compose.onNodeWithTag("week_days_card").assertDoesNotExist()

        compose.onNodeWithTag("stats_WEEK").performClick()
        compose.onNodeWithTag("period_title").assertTextEquals("KW 53")
        compose.onNodeWithTag("statistics_screen").performScrollToNode(hasTestTag("week_days_card"))
        fun assertDay(day: String, vararg texts: String) = texts.forEach {
            compose.onNode(hasText(it) and hasAnyAncestor(hasTestTag("week_day_$day"))).assertExists()
        }
        assertDay("2026-12-28", "Mo, 28.12.", "9,00 h")
        assertDay("2026-12-29", "Di, 29.12.", "7,00 h")
        assertDay("2026-12-31", "–", "Urlaub")
        assertDay("2027-01-01", "–", "Neujahr")
        assertDay("2027-01-02", "Sa, 02.01.", "2,00 h")

        compose.onNodeWithTag("statistics_screen").performScrollToNode(hasTestTag("period_next"))
        compose.onNodeWithTag("period_next").performClick()
        compose.onNodeWithTag("period_title").assertTextEquals("KW 1")
    }
}
