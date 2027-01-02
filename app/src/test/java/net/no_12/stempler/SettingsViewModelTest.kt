package net.no_12.stempler

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import net.no_12.stempler.data.local.WorkDatabase
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.location.LocationHelper
import net.no_12.stempler.location.PlaceSuggester
import net.no_12.stempler.ui.Notifier
import net.no_12.stempler.ui.TagReader
import net.no_12.stempler.ui.TagTarget
import net.no_12.stempler.ui.screens.SettingsUiState
import net.no_12.stempler.ui.screens.SettingsViewModel
import net.no_12.stempler.ui.theme.AppearanceSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsViewModelTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, WorkDatabase::class.java).build()
    private val repository = testRepository(db)
    private val scope = CoroutineScope(Dispatchers.Main)
    private val notifier = Notifier(context)
    private val viewModel = SettingsViewModel(
        repository, PlaceSuggester(LocationHelper(context), repository, scope), TagReader(context), notifier, AppearanceSettings(context)
    )
    private val messages = mutableListOf<String>()
    private var state: SettingsUiState? = null

    @Before
    fun setUp() {
        runBlocking { repository.ensureDefaultLocationsAndProfile() }
        scope.launch { notifier.messages.collect { messages += it.text } }
        scope.launch { viewModel.uiState.collect { state = it } }
        waitUntil { state?.locations?.size == 2 }
    }

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
    }

    private fun location(name: String) = state!!.locations.single { it.name == name }

    private fun assertMessage(expected: String, action: () -> Unit) {
        messages.clear()
        action()
        waitUntil({ "$expected, but was $messages" }) { messages == listOf(expected) }
    }

    @Test
    fun `periods are saved and deleted, but not twice for the same day`() {
        val period = WorkPeriod(validFrom = "2026-07-01", dailyTargetHours = 6.0)
        assertMessage("Arbeitszeit gespeichert") { viewModel.savePeriod(period) }
        assertMessage("An diesem Tag beginnt schon ein anderer Zeitraum") { viewModel.savePeriod(period) }
        waitUntil { state!!.schedule.periods.size == 2 }
        assertMessage("Zeitraum gelöscht") { viewModel.deletePeriod(state!!.schedule.periods.last()) }
        waitUntil { state!!.schedule.periods.size == 1 }
    }

    @Test
    fun `a location is only removed if nothing needs it`() {
        assertMessage("Arbeitsort 'Kunde' gespeichert") { viewModel.saveLocation(WorkLocation(name = "Kunde"), emptyMap()) }
        assertMessage("Arbeitsort 'kunde' gibt es bereits") { viewModel.saveLocation(WorkLocation(name = "kunde"), emptyMap()) }
        waitUntil { state!!.locations.size == 3 }
        runBlocking {
            repository.insertManualSession(
                WorkSession(date = "2026-06-01", startTimeMillis = 0, endTimeMillis = 1, locationId = location("Kunde").id)
            )
        }
        waitUntil { state!!.usedLocationIds == setOf(location("Kunde").id, location("Zuhause").id) }
        assertMessage("Das Zuhause wird für die Entfernungen gebraucht und lässt sich nur ersetzen.") { viewModel.deleteLocation(location("Zuhause")) }
        assertMessage("Arbeitsort 'Büro' entfernt") { viewModel.deleteLocation(location("Büro")) }
        assertMessage("'Kunde' archiviert, vorhandene Einträge behalten den Ort") { viewModel.deleteLocation(location("Kunde")) }
        waitUntil { location("Kunde").isArchived }
        assertMessage("'Kunde' ist wieder auswählbar") { viewModel.restoreLocation(location("Kunde")) }
    }

    @Test
    fun `a previous home can come back`() {
        val old = location("Zuhause")
        assertMessage("Arbeitsort 'Neu' gespeichert") { viewModel.saveLocation(WorkLocation(name = "Neu", isHome = true), emptyMap()) }
        waitUntil { location("Zuhause").isArchived }
        assertMessage("'Zuhause' ist wieder dein Zuhause") { viewModel.restoreLocation(old) }
        waitUntil { location("Neu").isArchived && !location("Zuhause").isArchived }
    }

    @Test
    fun `transport and tag are kept in the profile`() {
        viewModel.setDefaultTransportation(Transport.BICYCLE)
        waitUntil { state!!.profile.defaultTransportation == Transport.BICYCLE }
        runBlocking { repository.updateProfile { it.copy(registeredTagUid = "04:5B") } }
        waitUntil { state!!.profile.registeredTagUid == "04:5B" }
        assertMessage("NFC-Chip entfernt") { viewModel.removeTag() }
        waitUntil { state!!.profile.registeredTagUid == "" }
        assertEquals(Transport.BICYCLE, state!!.profile.defaultTransportation)
    }

    @Test
    fun `without NFC reading a tag says why it does not work`() {
        val problem = viewModel.startReadingTag(TagTarget.EditedLocation)
        assertNotNull(problem)
        assertMessage(problem!!.string) { viewModel.startReadingTag(TagTarget.AnyPlace) }
    }
}
