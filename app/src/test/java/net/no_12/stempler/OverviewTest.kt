package net.no_12.stempler

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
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
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.data.model.RoadDistance
import net.no_12.stempler.data.model.RoundingMode
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.domain.Overview
import net.no_12.stempler.domain.PeriodReport
import net.no_12.stempler.domain.PeriodUnit
import net.no_12.stempler.domain.Totals
import net.no_12.stempler.domain.VacationAccounts
import net.no_12.stempler.domain.WorkSchedule
import net.no_12.stempler.domain.WorkedTime
import net.no_12.stempler.domain.selectableYears
import net.no_12.stempler.domain.workedTime
import net.no_12.stempler.ui.calculationTexts
import net.no_12.stempler.ui.name
import net.no_12.stempler.ui.screens.StatisticsScreen
import net.no_12.stempler.ui.screens.StatisticsUiState
import net.no_12.stempler.ui.subtitle
import net.no_12.stempler.ui.text
import net.no_12.stempler.ui.title
import net.no_12.stempler.util.Dates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    // New Year's Day is a Friday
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
        unit, date, today, System.currentTimeMillis(), schedule, VacationAccounts(schedule, emptyList(), absences, 2026, today),
        sessions, absences, locations, listOf(RoadDistance(homeId = 2, locationId = 1, km = 12.5))
    )

    private fun state(unit: PeriodUnit, date: String, today: String) = StatisticsUiState(
        unit, report(unit, date, today), isCurrent = true, month = Dates.monthOf(date), years = 2016..2027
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
            Arbeitszeit: 16h 00m
            + Abwesenheit: 16h 00m
            − Soll bisher: 32h 00m
            = Überstunden: 0h 00m
            Stand: 03.01.27
            Krankheitstage: 0
            Urlaubstage: 2

            Auswärtige Arbeitsorte (einfache Straßenstrecke):
            • Office, ab Home: 1 Tag, 12,5 km
              🚗 Auto: 1

            Homeoffice: 1 Tag

            Arbeitsort unbekannt: 1 Tag

            """.trimIndent(),
            week.text.string
        )
        assertEquals(7, week.weekDays.size)
        assertEquals(listOf("2026-12-29"), week.weekDays.filter { it.day.isPlaceUnknown }.map { it.day.date })
        val month = report(PeriodUnit.MONTH, "2026-12-30", "2027-01-10", sessions, locations)
        assertEquals("Zeitraum: Dezember 2026", month.text.string.lines()[1])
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
        assertEquals(WorkedTime(16, 30), november.workedTime(schedule, now = 0))
        assertEquals(WorkedTime(16, 30), november.workedTime(RoundingMode.FIFTEEN_MIN, now = 0))
        assertEquals(WorkedTime(24, 38), (november + minutes("2026-12-01", 8)).workedTime(schedule, now = 0))
        assertEquals(WorkedTime.NONE, emptyList<WorkSession>().workedTime(schedule, now = 0))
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
        val week = Overview.calculate(sessions, absences, schedule, "2026-12-28", "2027-01-03", today = "2027-01-10", now = 0)
        assertEquals(18.0, week.workedTime.roundedHours, 0.0)
        assertEquals(2.0, week.vacationDays, 0.0)
        assertEquals(32.0, week.balance.targetHours, 0.0) // four days, Friday is a holiday
        assertEquals(2.0, week.balance.overtimeHours, 0.0)
    }

    @Test
    fun `the overtime can be calculated from the lines shown`() {
        fun lines(sessions: List<WorkSession>, absences: List<Absence>, today: String) =
            Overview.calculate(sessions, absences, schedule, "2026-12-28", "2027-01-03", today, now = System.currentTimeMillis())
                .calculationTexts.map { "${it.label.string}: ${it.value}" }

        val monday = session(1, "2026-12-28", 9.0)
        assertEquals(listOf("Arbeitszeit: 9h 00m", "− Soll bisher: 8h 00m", "= Überstunden: 1h 00m"), lines(listOf(monday), emptyList(), "2026-12-29"))
        val now = System.currentTimeMillis()
        val running = WorkSession(3, "2026-12-29", now - 3_600_000L, null, locationId = 1)
        assertEquals(
            listOf("Arbeitszeit: 13h 00m", "− Soll bisher: 8h 00m", "− Noch nicht im Saldo: 4h 00m", "= Überstunden: 1h 00m"),
            lines(listOf(monday, session(2, "2026-12-29", 3.0), running), emptyList(), "2026-12-29")
        )
        val credited = listOf("Arbeitszeit: 9h 00m", "+ Abwesenheit: 8h 00m", "− Soll bisher: 16h 00m", "= Überstunden: 1h 00m")
        assertEquals(credited, lines(listOf(monday), absences("2026-12-29"), "2026-12-29"))
        assertEquals(
            listOf("Arbeitszeit: 9h 00m", "− Soll bisher: 8h 00m", "= Überstunden: 1h 00m"), lines(listOf(monday), absences("2026-12-29", half = true), "2026-12-29")
        )
        val sickInVacation = absences("2026-12-29") + absences("2026-12-29", type = AbsenceType.KRANKHEIT)
        assertEquals(credited, lines(listOf(monday), sickInVacation, "2026-12-30"))
    }

    @Test
    fun `the calculation of the overtime is shown on demand`() {
        val today = "2026-12-30"
        compose.setContent {
            StatisticsScreen(
                state(PeriodUnit.WEEK, today, today),
                onUnitChange = {}, onMove = {}, onJump = {}, onToday = {}
            )
        }
        compose.onNodeWithTag("overtime_calculation").assertDoesNotExist()
        compose.onNodeWithTag("kpi_overtime").performClick()
        compose.onNodeWithTag("statistics_screen").performScrollToNode(hasTestTag("overtime_calculation"))
        compose.onNodeWithTag("overtime_calculation").assertExists()
        compose.onNodeWithTag("kpi_overtime").performClick()
        compose.onNodeWithTag("overtime_calculation").assertDoesNotExist()
    }

    @Test
    fun `the calculation of the vacation is shown on demand`() {
        val today = "2026-12-30"
        compose.setContent {
            StatisticsScreen(
                state(PeriodUnit.MONTH, today, today),
                onUnitChange = {}, onMove = {}, onJump = {}, onToday = {}
            )
        }
        val screen = compose.onNodeWithTag("statistics_screen")
        screen.performScrollToNode(hasTestTag("kpi_vacation_days"))
        compose.onNodeWithTag("vacation_calculation").assertDoesNotExist()
        compose.onNodeWithTag("kpi_vacation_days").performScrollTo().performClick()
        compose.onNodeWithTag("vacation_calculation").assertExists()
        compose.onNodeWithText("Urlaubstage 2026").assertExists()
        compose.onNodeWithTag("kpi_vacation_days").performScrollTo().performClick()
        compose.onNodeWithTag("vacation_calculation").assertDoesNotExist()
    }

    @Test
    fun `moving keeps the period close to the day shown`() {
        val today = "2026-12-30"
        assertEquals("2027-01-06", PeriodUnit.WEEK.move(today, 1, today, schedule))
        assertEquals("2026-11-01", PeriodUnit.MONTH.move(today, -1, today, schedule))
        assertEquals("2027-01-01", PeriodUnit.MONTH.move(today, 1, today, schedule))
        assertEquals(today, PeriodUnit.MONTH.move("2026-11-01", 1, today, schedule))
        assertEquals("2025-12-01", PeriodUnit.YEAR.move(today, -1, today, schedule))
        assertEquals(today, PeriodUnit.YEAR.move("2025-12-01", 1, today, schedule))
        assertEquals("2026-02-01" to "2026-02-28", PeriodUnit.MONTH.rangeAt("2026-02-10", schedule))
        assertEquals("Februar 2026", titleAt(PeriodUnit.MONTH, "2026-02-10", schedule))
    }

    private fun titleAt(unit: PeriodUnit, date: String, schedule: WorkSchedule) =
        unit.title(date, schedule.employment(schedule.employmentAt(date))).string

    private val employments = WorkSchedule(
        listOf(
            WorkPeriod(1, yearlyVacationAllowance = 24, leftoverExpiry = null),
            WorkPeriod(2, validFrom = "2026-12-29", name = "Neu AG", leftoverExpiry = null, isNewEmployer = true)
        )
    )

    @Test
    fun `moving between the employers ends at the first and the last`() {
        val unit = PeriodUnit.EMPLOYMENT
        val today = "2026-12-30"
        assertEquals("2026-12-28", unit.move(today, -1, today, employments))
        assertEquals("2026-12-28", unit.move("2026-12-28", -1, today, employments))
        assertEquals(today, unit.move("2020-01-01", 1, today, employments))
        assertEquals("2026-12-29", unit.move("2020-01-01", 1, "2026-12-01", employments))
        assertEquals(listOf(true, false), listOf(-1, 1).map { unit.canMove(today, it, employments) })
        assertEquals("Bis 28.12.26" to "Neu AG", titleAt(unit, "2020-01-01", employments) to titleAt(unit, today, employments))
        assertEquals("2026-12-29" to "2100-12-31", unit.rangeAt(today, employments))
    }

    @Test
    fun `the total covers all periods with the same employer`() {
        val today = "2027-01-10"
        val schedule = WorkSchedule(
            listOf(
                WorkPeriod(1, name = "Alt"),
                WorkPeriod(2, validFrom = "2026-12-28", name = "Vollzeit", isNewEmployer = true, paidOutHours = 1.0),
                WorkPeriod(3, validFrom = "2026-12-29", name = "Teilzeit", dailyTargetHours = 6.0, paidOutHours = 0.5)
            )
        )
        val unit = PeriodUnit.EMPLOYMENT
        assertEquals("2026-12-28" to "2100-12-31", unit.rangeAt(today, schedule))
        assertEquals("Ab 28.12.26" to "Alt", titleAt(unit, today, schedule) to titleAt(unit, "2026-12-01", schedule))
        assertEquals("2026-12-27", unit.move(today, -1, today, schedule))
        assertEquals(today, unit.move("2026-12-27", 1, today, schedule))

        val accounts = VacationAccounts(schedule, emptyList(), absences, 2026, today)
        val report = PeriodReport.create(unit, today, today, 0, schedule, accounts, sessions, absences, emptyList(), emptyList())
        assertEquals(1.5, report.overview.paidOutHours, 0.0)
        val totals = Totals.calculate(sessions, absences, schedule, accounts, today, 0)!!
        assertEquals(report.overview.overtimeHours, totals.overtimeHours!!, 0.0)
        assertEquals(accounts.of(2027).remaining, totals.vacationDays, 0.0)
        assertEquals(null, Totals.calculate(emptyList(), emptyList(), schedule, accounts, today, 0))
    }

    @Test
    fun `an employment sums up everything from its start to its end`() {
        val locations = listOf(WorkLocation(1, "Office"), WorkLocation(2, "Home", isHome = true))
        val sessions = sessions + session(7, "2026-12-30", 1.0).copy(locationId = 2)
        val employments = WorkSchedule(employments.periods.map { if (it.name.isEmpty()) it.copy(paidOutHours = 3.5) else it })
        fun create(unit: PeriodUnit, date: String) = PeriodReport.create(
            unit, date, "2027-01-10", 0, employments, VacationAccounts(employments, emptyList(), absences, 2026, "2027-01-10"),
            sessions, absences, locations, emptyList()
        )
        fun employment(date: String) = create(PeriodUnit.EMPLOYMENT, date)
        val old = employment("2026-12-28")
        assertEquals("Bis 28.12.26" to null, old.title.string to old.subtitle)
        assertEquals(14.0, old.overview.workedTime.roundedHours, 0.0)
        assertEquals(2.5, old.overview.overtimeHours, 0.0)
        assertEquals(listOf("− Ausgezahlt: 3h 30m", "= Überstunden: 2h 30m"), old.overview.calculationTexts.takeLast(2).map { "${it.label.string}: ${it.value}" })
        assertEquals(0.0, create(PeriodUnit.YEAR, "2026-12-28").overview.paidOutHours, 0.0)
        assertEquals(24.0, old.vacationAtEnd!!, 0.0)
        assertEquals(listOf("Office" to 2), old.placeDays!!.map { it.name.string to it.days })

        val new = employment("2027-01-10")
        assertEquals("Neu AG" to "Ab 29.12.26", new.title.string to new.subtitle?.string)
        assertEquals(2.0, new.overview.vacationDays, 0.0)
        assertEquals(null, new.vacationAtEnd)
        assertEquals(0.0, new.overview.paidOutHours, 0.0)
        assertEquals(listOf("Office" to 3, "Homeoffice" to 1), new.placeDays!!.map { it.name.string to it.days })
        assertTrue("\nArbeitsorte:\n• Office: 3 Tage\n• Homeoffice: 1 Tag\n" in new.text.string)
        assertTrue("Straßenstrecke" !in new.text.string)
    }

    @Test
    fun `an employment shows the days per place and no tax details`() {
        val report = PeriodReport.create(
            PeriodUnit.EMPLOYMENT, "2026-12-28", "2027-01-10", 0, employments, VacationAccounts(employments, emptyList(), absences, 2026, "2027-01-10"),
            sessions, absences, listOf(WorkLocation(1, "Office")), emptyList()
        )
        compose.setContent {
            StatisticsScreen(
                StatisticsUiState(PeriodUnit.EMPLOYMENT, report, false, Dates.monthOf("2026-12-28"), 2016..2027, hasPrevious = false),
                onUnitChange = {}, onMove = {}, onJump = {}, onToday = {}
            )
        }
        compose.onNodeWithTag("period_previous").assertIsNotEnabled()
        compose.onNodeWithTag("period_title").assertHasNoClickAction()
        compose.onNodeWithTag("statistics_screen").performScrollToNode(hasText("Rest am Ende: 24 Tage"))
        compose.onNodeWithTag("statistics_screen").performScrollToNode(hasTestTag("place_days_card"))
        compose.onNodeWithTag("workplaces_card").assertDoesNotExist()
    }

    @Test
    fun `too much vacation is shown instead of what is left`() {
        val schedule = WorkSchedule(listOf(WorkPeriod(yearlyVacationAllowance = 0)))
        val report = PeriodReport.create(
            PeriodUnit.YEAR, "2026-12-30", "2026-12-30", 0, schedule, VacationAccounts(schedule, emptyList(), absences, 2026, "2026-12-30"),
            sessions, absences, emptyList(), emptyList()
        )
        val days = report.vacation.taken
        assertTrue(days > 0)
        compose.setContent {
            StatisticsScreen(
                StatisticsUiState(PeriodUnit.YEAR, report, true, Dates.monthOf("2026-12-30"), 2016..2027),
                onUnitChange = {}, onMove = {}, onJump = {}, onToday = {}
            )
        }
        compose.onNodeWithTag("statistics_screen").performScrollToNode(hasText("Zu viel genommen: ", substring = true))
    }

    @Test
    fun `the week lists every day`() {
        val today = "2026-12-30"
        var unit by mutableStateOf(PeriodUnit.MONTH)
        var date by mutableStateOf(today)
        compose.setContent {
            StatisticsScreen(
                state(unit, date, today),
                onUnitChange = { unit = it },
                onMove = { date = unit.move(date, it, today, schedule) },
                onJump = { date = unit.dateIn(it, today) },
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
        assertDay("2026-12-28", "Mo, 28.12.", "9h 00m")
        assertDay("2026-12-29", "Di, 29.12.", "7h 00m")
        assertDay("2026-12-31", "–", "Urlaub")
        assertDay("2027-01-01", "–", "Neujahr")
        assertDay("2027-01-02", "Sa, 02.01.", "2h 00m")

        compose.onNodeWithTag("statistics_screen").performScrollToNode(hasTestTag("period_next"))
        compose.onNodeWithTag("period_next").performClick()
        compose.onNodeWithTag("period_title").assertTextEquals("KW 1")
    }

    @Test
    fun `tapping the title jumps to another year and month`() {
        val today = "2026-12-30"
        var unit by mutableStateOf(PeriodUnit.MONTH)
        var date by mutableStateOf(today)
        compose.setContent {
            StatisticsScreen(
                state(unit, date, today),
                onUnitChange = { unit = it },
                onMove = {},
                onJump = { date = unit.dateIn(it, today) },
                onToday = {}
            )
        }
        fun pick(vararg tags: String) {
            compose.onNodeWithTag("period_title").performClick()
            tags.forEach { compose.onNodeWithTag(it).performScrollTo().performClick() }
            compose.onNodeWithTag("dismiss_dialog").assertDoesNotExist()
        }
        fun assertTitle(title: String) = compose.onNodeWithTag("period_title").assertTextEquals(title)

        pick("pick_year_2016", "pick_month_4")
        assertTitle("April 2016")

        compose.onNodeWithTag("stats_WEEK").performClick()
        pick("pick_year_2021", "pick_month_1")
        assertTitle("KW 1")
        assertEquals("2021-01-04", date)
        pick("pick_year_2026", "pick_month_12")
        assertEquals(today, date)

        compose.onNodeWithTag("stats_YEAR").performClick()
        pick("pick_year_2019")
        assertTitle("2019")
    }

    @Test
    fun `all years with entries can be selected`() {
        val today = "2026-12-30"
        assertEquals(2026..2027, selectableYears(emptyList(), emptyList(), today, today))
        assertEquals(2016..2027, selectableYears(listOf(session(1, "2018-05-02", 8.0)), absences("2016-04-01"), today, today))
        assertEquals(2014..2030, selectableYears(emptyList(), absences("2030-01-01"), today, shown = "2014-01-01"))
    }

    @Test
    fun `swiping sideways changes the period`() {
        val today = "2026-12-30"
        var unit by mutableStateOf(PeriodUnit.MONTH)
        var date by mutableStateOf(today)
        compose.setContent {
            StatisticsScreen(
                state(unit, date, today),
                onUnitChange = { unit = it },
                onMove = { date = unit.move(date, it, today, schedule) },
                onJump = { date = unit.dateIn(it, today) },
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
        assertTitle("KW 44")
        swipe { swipeLeft() }
        assertTitle("KW 45")
    }

    @Test
    fun `the period stays visible while scrolling`() {
        val today = "2026-12-30"
        compose.setContent {
            StatisticsScreen(
                state(PeriodUnit.WEEK, today, today),
                onUnitChange = {}, onMove = {}, onJump = {}, onToday = {}
            )
        }
        compose.onNode(hasText("Rundung", substring = true) and hasAnyAncestor(hasTestTag("kpi_worked_hours"))).assertExists()
        compose.onNodeWithTag("statistics_screen").performScrollToNode(hasTestTag("share_summary_button"))
        compose.onNodeWithTag("stats_view_mode_toggle").assertIsNotDisplayed()
        compose.onNodeWithTag("period_title").assertIsDisplayed()
        compose.onNodeWithTag("period_today").assertIsDisplayed()

        fun bounds(tag: String) = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot()
        val center = (bounds("period_previous").left + bounds("period_next").right).value / 2
        listOf("period_title", "period_today").forEach {
            assertEquals(center, (bounds(it).left + bounds(it).right).value / 2, 1f)
        }
        assertTrue(bounds("period_today").top >= bounds("period_title").bottom)
    }
}
