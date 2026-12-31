package net.no_12.stempler

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Assert.assertTrue
import net.no_12.stempler.domain.Commutes
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.ui.components.WorkplacesCard
import net.no_12.stempler.domain.HomeOffice
import net.no_12.stempler.domain.HomeOfficeSummary
import net.no_12.stempler.domain.WorkSchedule
import net.no_12.stempler.util.Dates

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "de")
class HomeOfficeTest {

    @get:Rule
    val compose = createComposeRule()

    private val locations = listOf(
        WorkLocation(1, "Alt", isHome = true, isArchived = true),
        WorkLocation(2, "Home", isHome = true),
        WorkLocation(3, "Office"),
        WorkLocation(4, "Kunde")
    )

    // The customer became the primary workplace in July
    private val schedule = WorkSchedule(
        listOf(WorkPeriod(1, primaryWorkplaceId = 3), WorkPeriod(2, validFrom = "2026-07-01", primaryWorkplaceId = 4))
    )

    private fun session(locationId: Long, hours: Int, date: String = "2026-06-01", pause: Int = 0) = WorkSession(
        date = date, startTimeMillis = 0, endTimeMillis = hours * 3_600_000L, pauseDurationSeconds = pause * 60, locationId = locationId
    )

    private fun summarize(vararg sessions: WorkSession, range: Pair<String, String> = Dates.yearRange(2026)) =
        HomeOffice.summarize(sessions.toList(), locations, schedule, range.first, range.second, now = 0)

    private val counts = HomeOfficeSummary(1, 0)
    private val countsNot = HomeOfficeSummary(0, 1)

    @Test
    fun `more than half of the working time must be at home`() {
        assertEquals(counts, summarize(session(2, 8)))
        assertEquals(counts, summarize(session(1, 8))) // former home
        assertEquals(counts, summarize(session(2, 3), session(2, 2), session(4, 4)))
        assertEquals(countsNot, summarize(session(2, 4), session(4, 4)))
        assertEquals(counts, summarize(session(2, 4), session(4, 4, pause = 1)))
        assertEquals(countsNot, summarize(session(2, 4, pause = 1), session(4, 4)))
        assertEquals(HomeOfficeSummary(0, 0), summarize(session(4, 8)))
    }

    @Test
    fun `a visit to the primary workplace of that time excludes the day`() {
        assertEquals(countsNot, summarize(session(2, 7), session(3, 1)))
        assertEquals(counts, summarize(session(2, 7), session(4, 1)))
        assertEquals(counts, summarize(session(2, 7, "2026-07-01"), session(3, 1, "2026-07-01")))
        assertEquals(countsNot, summarize(session(2, 7, "2026-07-01"), session(4, 1, "2026-07-01")))
    }

    @Test
    fun `work at an unknown location is neither home nor primary workplace`() {
        val unknown = session(4, 1).copy(locationId = null)
        val noPrimary = WorkSchedule(listOf(WorkPeriod()))
        fun summary(schedule: WorkSchedule, vararg sessions: WorkSession) =
            HomeOffice.summarize(sessions.toList(), locations, schedule, "2026-01-01", "2026-12-31", now = 0)
        listOf(schedule, noPrimary).forEach {
            assertEquals(counts, summary(it, session(2, 7), unknown))
            assertEquals(HomeOfficeSummary(0, 0), summary(it, unknown))
            assertTrue(Commutes.summarize(listOf(unknown), locations, emptyList(), it, "2026-01-01", "2026-12-31").isEmpty())
        }
    }

    @Test
    fun `only days of the selected time are counted`() {
        val sessions = listOf("2025-12-31", "2026-01-01", "2026-01-31", "2026-02-01", "2026-12-31", "2027-01-01")
            .map { session(2, 8, it) }.toTypedArray()
        assertEquals(HomeOfficeSummary(4, 0), summarize(*sessions))
        assertEquals(HomeOfficeSummary(2, 0), summarize(*sessions, range = Dates.monthRange(YearMonth.of(2026, 1))))
    }

    @Test
    fun `card explains what does not count`() {
        var summary by mutableStateOf(HomeOfficeSummary(1, 0))
        var unknownDays by mutableStateOf(0)
        compose.setContent { WorkplacesCard(emptyList(), summary, hasPrimaryWorkplace = false, unknownPlaceDays = unknownDays) }
        compose.onNodeWithText("1 Tag").assertExists()
        compose.onNodeWithText("Für die Homeoffice-Pauschale: ", substring = true).assertDoesNotExist()
        // Nothing to set without any workplace but home
        compose.onNodeWithTag("primary_workplace_hint").assertDoesNotExist()
        compose.onNodeWithTag("tax_info").assertDoesNotExist()

        summary = HomeOfficeSummary(211, 3)
        compose.onNodeWithText("214 Tage").assertExists()
        compose.onNodeWithText("höchstens 210 Tage", substring = true).assertExists()
        compose.onNodeWithTag("tax_info_toggle").performClick()
        compose.onNodeWithText("keine Steuerberatung", substring = true).assertExists()
        compose.onNodeWithText("Für die Homeoffice-Pauschale: 211 Tage").assertExists()

        summary = HomeOfficeSummary(0, 0)
        compose.onNodeWithTag("home_office_row").assertDoesNotExist()
        compose.onNodeWithText("Keine Arbeitstage in diesem Zeitraum.").assertExists()
        compose.onNodeWithTag("unknown_place_row").assertDoesNotExist()

        unknownDays = 3
        compose.onNodeWithText("Arbeitsort unbekannt").assertExists()
        compose.onNodeWithText("3 Tage").assertExists()
        compose.onNodeWithText("Keine Arbeitstage in diesem Zeitraum.").assertDoesNotExist()
    }
}
