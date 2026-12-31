package net.no_12.stempler

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import net.no_12.stempler.DevicePosition.ELSEWHERE
import net.no_12.stempler.DevicePosition.HOME
import net.no_12.stempler.DevicePosition.OFFICE
import net.no_12.stempler.DevicePosition.moveTo
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "de-w411dp-h891dp")
class PlaceSuggestionTest {

    @get:Rule(order = 0)
    val freshDatabase = FreshDatabaseRule()

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<StemplerApp>()

    @Before
    fun savePositions() = runBlocking {
        val repository = app.container.repository
        repository.ensureDefaultLocationsAndProfile()
        repository.getActiveLocations().forEach {
            repository.saveLocation(it.copy(latitude = if (it.isHome) HOME else OFFICE, longitude = 8.0))
        }
    }

    private fun waitForText(text: String) = compose.waitUntil(20_000) {
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun `the place is suggested anew whenever the app is opened`() {
        DevicePosition.allow()
        moveTo(HOME)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitForText("Per Standort erkannt: Zuhause")
            compose.onNodeWithTag("allow_location_button").assertDoesNotExist()

            scenario.moveToState(Lifecycle.State.CREATED)
            moveTo(OFFICE)
            scenario.moveToState(Lifecycle.State.RESUMED)
            waitForText("Per Standort erkannt: Büro")

            // Somewhere else the app does not guess
            scenario.moveToState(Lifecycle.State.CREATED)
            moveTo(ELSEWHERE)
            scenario.moveToState(Lifecycle.State.RESUMED)
            waitForText("Arbeitsort unbekannt")
            waitForText("Kein Arbeitsort in der Nähe. Du kannst den Ort selbst wählen.")
            compose.onNodeWithTag("undetectable_locations").assertDoesNotExist()
        }
    }

    @Test
    fun `without the permission it is offered to grant it`() {
        moveTo(HOME)
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForText("Standort nicht freigegeben. Du kannst den Ort selbst wählen.")
            compose.waitUntil(20_000) { compose.onAllNodesWithTag("allow_location_button").fetchSemanticsNodes().isNotEmpty() }
        }
    }
}
