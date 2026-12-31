package net.no_12.stempler

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.data.model.RoadDistance
import net.no_12.stempler.data.model.RoundingMode
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.ui.screens.StatisticsScreen
import net.no_12.stempler.ui.screens.StatisticsUiState
import net.no_12.stempler.domain.Overview
import net.no_12.stempler.domain.PeriodReport
import net.no_12.stempler.domain.PeriodUnit
import net.no_12.stempler.domain.VacationAccounts
import net.no_12.stempler.domain.WorkBalance
import net.no_12.stempler.domain.WorkSchedule
import net.no_12.stempler.domain.WorkedTime
import net.no_12.stempler.domain.workedTime
import net.no_12.stempler.util.Dates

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
    private val absences = absences("2026-12-30", "2026-12-31")

    private fun report(
        unit: PeriodUnit, date: String, today: String,
        sessions: List<WorkSession> = this.sessions, locations: List<WorkLocation> = emptyList()
    ) = PeriodReport.create(
        unit, date, today, schedule, VacationAccounts(schedule, emptyMap(), absences, 2026, today),
        sessions, absences, locations, listOf(RoadDistance(homeId = 2, locationId = 1, km = 12.5))
    )

    @Test
    fun `report can be shared as text`() {
        val locations = listOf(WorkLocation(1, "Office"), WorkLocation(2, "Home", isHome = true))
        val sessions = listOf(
            session(1, "2026-12-28", 9.0).copy(homeId = 2, transportation = Transport.CAR),
            session(2, "2026-12-29", 4.0).copy(locationId = 2),
            session(3, "2026-12-29", 3.0).copy(locationId = null)
        )
        val week = report(PeriodUnit.WEEK, "2026-12-30", "2027-01-10", sessions, locations)
        assertEquals(
            """
            === STEMPLER BERICHT ===
            Zeitraum: KW 53 (28.12.26 – 03.01.27)
            Arbeitszeit: 16,00 h
            + Abwesenheit: 16,00 h
            − Soll bisher: 32,00 h
            = Überstunden: 0,00 h
            Stand: 03.01.27
            Krankheitstage: 0
            Urlaubstage: 2

            Auswärtige Arbeitsorte (einfache Straßenstrecke):
            • Office, ab Home: 1 Tag, 12,5 km
              🚗 Auto: 1

            Homeoffice: 1 Tag

            Arbeitsort unbekannt: 1 Tag

            """.trimIndent(),
            week.text
        )
        assertEquals(7, week.weekDays.size)
        assertEquals(listOf("2026-12-29"), week.weekDays.filter { it.day.isPlaceUnknown }.map { it.day.date })
        val month = report(PeriodUnit.MONTH, "2026-12-30", "2027-01-10", sessions, locations)
        assertEquals("Zeitraum: Dezember 2026", month.text.lines()[1])
        assertEquals(0, month.weekDays.size)
    }

    @Test
    fun `every session is rounded on its own as it applied on its day`() {
        val schedule = WorkSchedule(
            listOf(
                WorkPeriod(roundingMode = RoundingMode.FIFTEEN_MIN),
                WorkPeriod(id = 1, validFrom = "2026-12-01", roundingMode = RoundingMode.EXACT)
            )
        )
        fun minutes(date: String, minutes: Long) = WorkSession(date = date, startTimeMillis = 0, endTimeMillis = minutes * 60_000, locationId = 1)
        // Together 16 minutes would be 15, but each 8 minutes are 15
        val november = List(2) { minutes("2026-11-30", 8) }
        assertEquals(WorkedTime(16, 30), november.workedTime(schedule))
        assertEquals(WorkedTime(16, 30), november.workedTime(RoundingMode.FIFTEEN_MIN))
        assertEquals(WorkedTime(24, 38), (november + minutes("2026-12-01", 8)).workedTime(schedule))
        assertEquals(WorkedTime.NONE, emptyList<WorkSession>().workedTime(schedule))
    }

    @Test
    fun `weeks start on monday and can cross the turn of the year`() {
        for (day in listOf("2026-12-28", "2026-12-31", "2027-01-01", "2027-01-03")) {
            assertEquals("2026-12-28" to "2027-01-03", Dates.weekRange(day))
            assertEquals(53, Dates.weekNumber(day))
        }
        assertEquals(1, Dates.weekNumber("2027-01-04"))
        assertEquals(1, Dates.weekNumber("2024-12-30"))
        assertEquals("2028-02-28" to "2028-03-05", Dates.weekRange("2028-02-29"))
        // Switch to daylight saving time
        assertEquals("2026-03-23" to "2026-03-29", Dates.weekRange("2026-03-29"))
    }

    @Test
    fun `a week counts sessions, absences and holidays of its days only`() {
        val week = Overview.calculate(sessions, absences, schedule, "2026-12-28", "2027-01-03", today = "2027-01-10")
        assertEquals(18.0, week.workedTime.roundedHours, 0.0)
        assertEquals(2.0, week.vacationDays, 0.0)
        assertEquals(32.0, week.balance.targetHours, 0.0) // four days, Friday is a holiday
        assertEquals(2.0, week.balance.overtimeHours, 0.0)
    }

    @Test
    fun `the overtime can be calculated from the lines shown`() {
        fun lines(sessions: List<WorkSession>, absences: List<Absence>, today: String) =
            Overview.calculate(sessions, absences, schedule, "2026-12-28", "2027-01-03", today)
                .calculation.map { "${it.label}: ${it.value}" }

        val monday = session(1, "2026-12-28", 9.0)
        assertEquals(listOf("Arbeitszeit: 9,00 h", "− Soll bisher: 8,00 h", "= Überstunden: 1,00 h"), lines(listOf(monday), emptyList(), "2026-12-29"))
        // Work after the counted days, here while still clocked in
        val now = System.currentTimeMillis()
        val running = WorkSession(3, "2026-12-29", now - 3_600_000L, null, locationId = 1)
        assertEquals(
            listOf("Arbeitszeit: 13,00 h", "− Soll bisher: 8,00 h", "− Noch nicht im Saldo: 4,00 h", "= Überstunden: 1,00 h"),
            lines(listOf(monday, session(2, "2026-12-29", 3.0), running), emptyList(), "2026-12-29")
        )
        // A whole day off counts at once and changes nothing, half a day waits for the work
        val credited = listOf("Arbeitszeit: 9,00 h", "+ Abwesenheit: 8,00 h", "− Soll bisher: 16,00 h", "= Überstunden: 1,00 h")
        assertEquals(credited, lines(listOf(monday), absences("2026-12-29"), "2026-12-29"))
        assertEquals(
            listOf("Arbeitszeit: 9,00 h", "− Soll bisher: 8,00 h", "= Überstunden: 1,00 h"), lines(listOf(monday), absences("2026-12-29", half = true), "2026-12-29")
        )
        // Sick during the vacation still is one day, and a holiday is none
        val sickInVacation = absences("2026-12-29") + absences("2026-12-29", type = AbsenceType.KRANKHEIT)
        assertEquals(credited, lines(listOf(monday), sickInVacation, "2026-12-30"))
    }

    @Test
    fun `the total covers all time up to the last day that is due`() {
        fun total(sessions: List<WorkSession>, today: String) = WorkBalance.total(sessions, emptyList(), schedule, today)
        val old = session(1, "2025-12-31", 9.0) // a Wednesday
        assertEquals(WorkBalance.Total(1.0, "2025-12-31", "2026-01-01"), total(listOf(old), "2026-01-02"))
        assertEquals(-7.0, total(listOf(old), "2026-01-03")!!.overtimeHours, 0.0)
        assertNull(total(emptyList(), "2026-01-02"))
        // Nothing is due while the first day is still running, nor for entries in the future
        assertNull(total(listOf(old.copy(endTimeMillis = null)), "2025-12-31"))
        assertNull(total(listOf(old), "2025-12-30"))
    }

    @Test
    fun `the calculation of the overtime is shown on demand`() {
        val today = "2026-12-30"
        compose.setContent {
            StatisticsScreen(
                StatisticsUiState(
                    PeriodUnit.WEEK, report(PeriodUnit.WEEK, today, today), isCurrent = true,
                    total = WorkBalance.Total(12.5, "2025-03-01", "2026-12-29")
                ),
                onUnitChange = {}, onMove = {}, onToday = {}
            )
        }
        compose.onNodeWithTag("total_overtime").assertTextEquals("Überstunden gesamt", "01.03.25 – 29.12.26", "+12,50 h")
        compose.onNodeWithTag("overtime_calculation").assertDoesNotExist()
        compose.onNodeWithTag("kpi_overtime").performClick()
        compose.onNodeWithTag("statistics_screen").performScrollToNode(hasTestTag("overtime_calculation"))
        compose.onNodeWithTag("overtime_calculation").assertExists()
        compose.onNodeWithTag("kpi_overtime").performClick()
        compose.onNodeWithTag("overtime_calculation").assertDoesNotExist()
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
        val today = "2026-12-30"
        var unit by mutableStateOf(PeriodUnit.MONTH)
        var date by mutableStateOf(today)
        compose.setContent {
            StatisticsScreen(
                StatisticsUiState(unit, report(unit, date, today), isCurrent = true),
                onUnitChange = { unit = it },
                onMove = { date = unit.move(date, it, today) },
                onToday = {}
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

    @Test
    fun `swiping sideways changes the period`() {
        val today = "2026-12-30"
        var unit by mutableStateOf(PeriodUnit.MONTH)
        var date by mutableStateOf(today)
        compose.setContent {
            StatisticsScreen(
                StatisticsUiState(unit, report(unit, date, today), isCurrent = true),
                onUnitChange = { unit = it },
                onMove = { date = unit.move(date, it, today) },
                onToday = {}
            )
        }
        fun swipe(gesture: TouchInjectionScope.() -> Unit) {
            compose.onNodeWithTag("statistics_screen").performTouchInput(gesture)
            compose.waitForIdle()
        }
        fun assertTitle(title: String) = compose.onNodeWithTag("period_title").assertTextEquals(title)

        swipe { swipeLeft() }
        assertTitle("Januar 2027")
        swipe { swipeRight() }
        swipe { swipeRight() }
        assertTitle("November 2026")
        // Too short, taken back or vertical
        swipe { swipe(center, center + Offset(60.dp.toPx(), 0f), durationMillis = 1000) }
        swipe {
            down(center)
            repeat(5) { moveBy(Offset(-30.dp.toPx(), 0f)) }
            repeat(4) { moveBy(Offset(30.dp.toPx(), 0f)) }
            up()
        }
        swipe { swipeUp(startY = centerY, endY = centerY - 20.dp.toPx()) }
        assertTitle("November 2026")

        compose.onNodeWithTag("stats_YEAR").performClick()
        swipe { swipeRight() }
        assertTitle("2025")
        swipe { swipeLeft() }
        compose.onNodeWithTag("stats_WEEK").performClick()
        assertTitle("KW 44") // the one of November 1st
        swipe { swipeLeft() }
        assertTitle("KW 45")
    }

    @Test
    fun `the period stays visible while scrolling`() {
        val today = "2026-12-30"
        compose.setContent {
            StatisticsScreen(
                StatisticsUiState(PeriodUnit.WEEK, report(PeriodUnit.WEEK, today, today), isCurrent = true),
                onUnitChange = {}, onMove = {}, onToday = {}
            )
        }
        compose.onNode(hasText("Rundung", substring = true) and hasAnyAncestor(hasTestTag("kpi_worked_hours"))).assertExists()
        compose.onNodeWithTag("statistics_screen").performScrollToNode(hasTestTag("share_summary_button"))
        compose.onNodeWithTag("stats_view_mode_toggle").assertIsNotDisplayed()
        compose.onNodeWithTag("period_title").assertIsDisplayed()
        compose.onNodeWithTag("period_today").assertIsDisplayed()

        // Below the period and both in the middle between the arrows
        fun bounds(tag: String) = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot()
        val center = (bounds("period_previous").left + bounds("period_next").right).value / 2
        listOf("period_title", "period_today").forEach {
            assertEquals(center, (bounds(it).left + bounds(it).right).value / 2, 1f)
        }
        assertTrue(bounds("period_today").top >= bounds("period_title").bottom)
    }
}
