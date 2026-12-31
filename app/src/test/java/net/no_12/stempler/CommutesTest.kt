package net.no_12.stempler

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.data.model.CommuteTrips
import net.no_12.stempler.data.model.RoadDistance
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.ui.components.WorkplacesCard
import net.no_12.stempler.domain.Commutes
import net.no_12.stempler.domain.HomeOfficeSummary
import net.no_12.stempler.domain.WorkSchedule
import net.no_12.stempler.util.Dates

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "de")
class CommutesTest {

    @get:Rule
    val compose = createComposeRule()

    private val locations = listOf(
        WorkLocation(1, "Alt", 50.0, 8.0, isHome = true, isArchived = true),
        WorkLocation(2, "Home", 50.05, 8.0, isHome = true),
        WorkLocation(3, "Office", 50.1, 8.0),
        WorkLocation(4, "Kunde", 50.2, 8.0)
    )
    private val roads = listOf(RoadDistance(1, 3, 23.9), RoadDistance(2, 3, 7.5))

    private fun session(date: String, locationId: Long, homeId: Long?, transport: Transport? = Transport.CAR, start: Long = 0) = WorkSession(
        date = date, startTimeMillis = start, endTimeMillis = start + 1, locationId = locationId, homeId = homeId, transportation = transport
    )

    // The customer became the primary workplace on February 4th
    private val schedule = WorkSchedule(
        listOf(WorkPeriod(1, primaryWorkplaceId = 3), WorkPeriod(2, validFrom = "2026-02-04", primaryWorkplaceId = 4))
    )

    private val sessions = listOf(
        session("2026-01-30", 3, 1),
        session("2026-02-02", 3, 1, Transport.BICYCLE, start = 5), // second one of the day
        session("2026-02-02", 3, 1),
        session("2026-02-03", 3, 1, Transport.BICYCLE),
        session("2026-02-03", 4, 2, null),
        session("2026-02-04", 3, 2),
        session("2026-02-05", 2, null, null), // at home
        session("2027-01-01", 3, 2)
    )

    private fun summarize(range: Pair<String, String>, schedule: WorkSchedule = this.schedule) =
        Commutes.summarize(sessions, locations, roads, schedule, range.first, range.second)

    @Test
    fun `days are counted per workplace, home and transport`() {
        val year = summarize(Dates.yearRange(2026))
        assertEquals(listOf("Office, ab Alt (archiviert)", "Kunde, ab Home", "Office, ab Home"), year.map { it.label })
        assertEquals(listOf(3, 1, 1), year.map { it.days })
        assertEquals(listOf(true, false, false), year.map { it.isPrimary })
        // Only full kilometers count for the primary workplace, the straight line never does
        assertEquals(listOf("23 km", null, "7,5 km"), year.map { it.roadText })
        assertEquals(listOf("🚗 Auto: 2 • 🚲 Fahrrad: 1", "Ohne Transportmittel: 1", "🚗 Auto: 1"), year.map { it.details.single() })

        assertEquals(listOf(1), summarize(Dates.monthRange(YearMonth.of(2026, 1))).map { it.days })
        assertEquals(emptyList<Any>(), summarize(Dates.monthRange(YearMonth.of(2026, 3))))
    }

    @Test
    fun `primary workplace and other places are separated`() {
        compose.setContent { WorkplacesCard(summarize(Dates.yearRange(2026)), HomeOfficeSummary(1, 0), hasPrimaryWorkplace = true, unknownPlaceDays = 0) }
        compose.onNodeWithText("Erste Tätigkeitsstätte").assertExists()
        compose.onNodeWithText("Auswärtige Arbeitsorte").assertExists()
        compose.onNodeWithText("23 km").assertExists()
        compose.onNodeWithText("3 Tage").assertExists()
        compose.onNodeWithText("Strecke fehlt").assertExists()
        compose.onNodeWithText("Fehlende Strecken trägst du in den Einstellungen", substring = true).assertExists()
        compose.onNodeWithTag("primary_workplace_hint").assertDoesNotExist()
    }

    @Test
    fun `missing primary workplace is pointed out`() {
        val none = WorkSchedule()
        val (from, to) = Dates.yearRange(2026)
        assertFalse(none.hasPrimaryWorkplace(from, to))
        assertTrue(schedule.hasPrimaryWorkplace(from, to))
        compose.setContent { WorkplacesCard(summarize(from to to, none), HomeOfficeSummary(1, 0), hasPrimaryWorkplace = false, unknownPlaceDays = 0) }
        compose.onNodeWithTag("primary_workplace_hint").assertExists()
        compose.onNodeWithText("Auswärtige Arbeitsorte").assertDoesNotExist()
        compose.onNodeWithText("Arbeitswege").assertExists()
    }

    @Test
    fun `ways that differ are counted separately`() {
        fun day(day: Int, locationId: Long, trips: CommuteTrips?, start: Long = 0) =
            session("2026-03-%02d".format(day), locationId, 1, start = start).copy(commuteTrips = trips)

        val primary = WorkSchedule(listOf(WorkPeriod(1, primaryWorkplaceId = 3)))
        val (from, to) = Dates.monthRange(YearMonth.of(2026, 3))
        fun summarize(vararg sessions: WorkSession) = Commutes.summarize(sessions.toList(), locations, roads, primary, from, to)
        val office = summarize(
            day(1, 3, null),
            day(2, 3, CommuteTrips.OUTBOUND),
            day(3, 3, CommuteTrips.RETURN),
            day(4, 3, CommuteTrips.NONE),
            day(5, 3, CommuteTrips.OUTBOUND), day(5, 3, CommuteTrips.RETURN, start = 5), // both ways together
            day(6, 3, CommuteTrips.OUTBOUND), day(6, 3, CommuteTrips.NONE, start = 5)
        ).single()
        assertEquals(2, office.days)
        assertEquals(3, office.oneWayDays)
        assertEquals(listOf("Hin und zurück: 🚗 Auto: 2 Tage", "Nur eine Richtung: 🚗 Auto: 3 Tage", "Ohne Weg ab Zuhause: 1 Tag"), office.details)

        val customer = summarize(
            day(2, 4, CommuteTrips.NONE)
        ).single()
        assertEquals(0, customer.days)
        assertEquals(listOf(1, null), listOf(customer.totalDays, customer.distanceText))
        assertEquals(listOf(6, "23 km"), listOf(office.totalDays, office.distanceText))
        assertFalse(customer.isRoadMissing)
        assertEquals(listOf("Ohne Weg ab Zuhause: 1 Tag"), customer.details)

        // Explained on demand only
        compose.setContent { WorkplacesCard(listOf(office, customer), HomeOfficeSummary(0, 0), hasPrimaryWorkplace = true, unknownPlaceDays = 0) }
        compose.onNodeWithText("Strecke fehlt").assertDoesNotExist()
        listOf("6 Tage", "86 %", "1 Tag", "14 %").forEach { compose.onNodeWithText(it).assertExists() }
        compose.onNodeWithText("ab Alt (archiviert)").assertDoesNotExist()
        compose.onNodeWithTag("home_office_row").assertDoesNotExist()
        compose.onNodeWithText("zur Hälfte", substring = true).assertDoesNotExist()
        compose.onNodeWithTag("tax_info_toggle").performClick()
        compose.onNodeWithText("zur Hälfte", substring = true).assertExists()
    }
}
