package net.no_12.stempler

import android.Manifest
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "de-w411dp-h891dp")
class PlaceSuggestionTest {

    @get:Rule(order = 0)
    val freshDatabase = FreshDatabaseRule()

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<StemplerApp>()
    private val locationManager = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    @Before
    fun savePositions() = runBlocking {
        val repository = app.container.repository
        repository.ensureDefaultLocationsAndProfile()
        repository.getActiveLocations().forEach {
            repository.saveLocation(it.copy(latitude = if (it.isHome) HOME else OFFICE, longitude = 8.0))
        }
    }

    private fun moveTo(latitude: Double) = shadowOf(locationManager).run {
        setProviderEnabled(LocationManager.NETWORK_PROVIDER, true)
        setLastKnownLocation(LocationManager.NETWORK_PROVIDER, Location(LocationManager.NETWORK_PROVIDER).apply {
            this.latitude = latitude
            longitude = 8.0
            accuracy = 20f
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        })
    }

    private fun waitForText(text: String) = compose.waitUntil(20_000) {
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun `the place is suggested anew whenever the app is opened`() {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        moveTo(HOME)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitForText("Vorschlag per Standort: Home")
            compose.onNodeWithTag("allow_location_button").assertDoesNotExist()

            scenario.moveToState(Lifecycle.State.CREATED)
            moveTo(OFFICE)
            scenario.moveToState(Lifecycle.State.RESUMED)
            waitForText("Vorschlag per Standort: Office")

            // Somewhere else the usual workplace is offered, but not as if it was found by the position
            scenario.moveToState(Lifecycle.State.CREATED)
            moveTo(ELSEWHERE)
            scenario.moveToState(Lifecycle.State.RESUMED)
            waitForText("Vorschlag: Office")
        }
    }

    @Test
    fun `without the permission it is offered to grant it`() {
        moveTo(HOME)
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForText("Vorschlag: Office")
            compose.waitUntil(20_000) { compose.onAllNodesWithTag("allow_location_button").fetchSemanticsNodes().isNotEmpty() }
        }
    }

    private companion object {
        const val HOME = 50.0
        const val OFFICE = 50.1
        const val ELSEWHERE = 51.0
    }
}
