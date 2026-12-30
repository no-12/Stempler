package com.example

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.data.model.RoadDistance
import com.example.data.model.WorkLocation
import com.example.data.model.WorkPeriod
import com.example.data.model.WorkSession
import com.example.ui.components.CommutesCard
import com.example.util.Commutes
import com.example.util.WorkBalance
import com.example.util.WorkSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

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

    private fun session(date: String, locationId: Long, homeId: Long?, transport: String? = "Auto", start: Long = 0) = WorkSession(
        date = date, startTimeMillis = start, endTimeMillis = start + 1, locationId = locationId, homeId = homeId, transportation = transport
    )

    // The customer became the primary workplace on February 4th
    private val schedule = WorkSchedule(
        listOf(WorkPeriod(1, primaryWorkplaceId = 3), WorkPeriod(2, validFrom = "2026-02-04", primaryWorkplaceId = 4))
    )

    private val sessions = listOf(
        session("2026-01-30", 3, 1),
        session("2026-02-02", 3, 1, "Fahrrad", start = 5), // second one of the day
        session("2026-02-02", 3, 1),
        session("2026-02-03", 3, 1, "Fahrrad"),
        session("2026-02-03", 4, 2, null),
        session("2026-02-04", 3, 2),
        session("2026-02-05", 2, null, null), // at home
        session("2027-01-01", 3, 2)
    )

    private fun summarize(range: Pair<String, String>, schedule: WorkSchedule = this.schedule) =
        Commutes.summarize(sessions, locations, roads, schedule, range.first, range.second)

    @Test
    fun `days are counted per workplace, home and transport`() {
        val year = summarize(WorkBalance.yearRange(2026))
        assertEquals(listOf("Office, ab Alt (archiviert)", "Kunde, ab Home", "Office, ab Home"), year.map { it.label })
        assertEquals(listOf(3, 1, 1), year.map { it.days })
        assertEquals(listOf(true, false, false), year.map { it.isPrimary })
        // Only full kilometers count for the primary workplace, the straight line never does
        assertEquals(listOf("23 km", null, "7,5 km"), year.map { it.roadText })
        assertEquals(listOf("🚗 Auto: 2 • 🚲 Fahrrad: 1", "Ohne Transportmittel: 1", "🚗 Auto: 1"), year.map { it.transportText })

        assertEquals(listOf(1), summarize(WorkBalance.monthRange(2026, 1)).map { it.days })
        assertEquals(emptyList<Any>(), summarize(WorkBalance.monthRange(2026, 3)))
    }

    @Test
    fun `primary workplace and other places are separated`() {
        compose.setContent { CommutesCard(summarize(WorkBalance.yearRange(2026)), hasPrimaryWorkplace = true) }
        compose.onNodeWithText("Erste Tätigkeitsstätte").assertExists()
        compose.onNodeWithText("Auswärtige Arbeitsorte").assertExists()
        compose.onNodeWithText("23 km").assertExists()
        compose.onNodeWithText("3 Tage").assertExists()
        compose.onNodeWithText("Strecke fehlt").assertExists()
        compose.onNodeWithText("Fehlende Strecken trägst du im Profil", substring = true).assertExists()
        compose.onNodeWithTag("primary_workplace_hint").assertDoesNotExist()
    }

    @Test
    fun `missing primary workplace is pointed out`() {
        val none = WorkSchedule()
        val (from, to) = WorkBalance.yearRange(2026)
        assertFalse(none.hasPrimaryWorkplace(from, to))
        assertTrue(schedule.hasPrimaryWorkplace(from, to))
        compose.setContent { CommutesCard(summarize(from to to, none), hasPrimaryWorkplace = false) }
        compose.onNodeWithTag("primary_workplace_hint").assertExists()
        compose.onNodeWithText("Auswärtige Arbeitsorte").assertDoesNotExist()
    }
}
