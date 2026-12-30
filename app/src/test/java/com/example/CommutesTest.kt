package com.example

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.example.data.model.RoadDistance
import com.example.data.model.WorkLocation
import com.example.data.model.WorkSession
import com.example.ui.components.CommutesCard
import com.example.util.Commutes
import com.example.util.WorkBalance
import org.junit.Assert.assertEquals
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
    private val roads = listOf(RoadDistance(1, 3, 23.9), RoadDistance(2, 3, 7.0))

    private fun session(date: String, locationId: Long, homeId: Long?) =
        WorkSession(date = date, startTimeMillis = 0, endTimeMillis = 1, locationId = locationId, homeId = homeId)

    private val sessions = listOf(
        session("2026-01-30", 3, 1),
        session("2026-02-02", 3, 1),
        session("2026-02-02", 3, 1), // second one of the day
        session("2026-02-03", 3, 2),
        session("2026-02-04", 3, 2),
        session("2026-02-04", 4, 2),
        session("2026-02-05", 2, null), // at home
        session("2027-01-01", 3, 2)
    )

    private fun summary(range: Pair<String, String>) =
        Commutes.summarize(sessions, locations, roads, range.first, range.second).map { Triple(it.label, it.days, it.fullRoadKm) }

    @Test
    fun `days are counted per workplace and home`() {
        assertEquals(
            listOf(
                Triple("Office, ab Home", 2, 7),
                Triple("Kunde, ab Home", 1, null), // the straight line does not count
                Triple("Office, ab Alt (archiviert)", 1, 23)
            ),
            summary(WorkBalance.monthRange(2026, 2))
        )
        assertEquals(
            listOf(Triple("Office, ab Alt (archiviert)", 2, 23), Triple("Office, ab Home", 2, 7), Triple("Kunde, ab Home", 1, null)),
            summary(WorkBalance.yearRange(2026))
        )
        assertEquals(emptyList<Any>(), summary(WorkBalance.monthRange(2026, 3)))
    }

    @Test
    fun `missing road distances are pointed out`() {
        val (from, to) = WorkBalance.yearRange(2026)
        compose.setContent { CommutesCard(Commutes.summarize(sessions, locations, roads, from, to)) }
        compose.onNodeWithText("23 km").assertExists()
        compose.onNodeWithText("1 Tag").assertExists()
        compose.onNodeWithText("Strecke fehlt").assertExists()
        compose.onNodeWithText("Fehlende Strecken trägst du im Profil", substring = true).assertExists()
    }
}
