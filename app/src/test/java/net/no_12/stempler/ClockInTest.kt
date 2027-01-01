package net.no_12.stempler

import android.content.Context
import android.location.LocationManager
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import net.no_12.stempler.data.backup.AutoBackupFailure
import net.no_12.stempler.data.backup.AutoBackupState
import net.no_12.stempler.data.local.WorkDatabase
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.location.DevicePlace
import net.no_12.stempler.location.LocationHelper
import net.no_12.stempler.location.PlaceSuggester
import net.no_12.stempler.ui.ClockIn
import net.no_12.stempler.ui.Notifier
import net.no_12.stempler.ui.screens.TimeTrackingUiState
import net.no_12.stempler.ui.screens.TimeTrackingViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ClockInTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, WorkDatabase::class.java).build()
    private val repository = testRepository(db)
    private val scope = CoroutineScope(Dispatchers.Main)
    private val placeSuggester = PlaceSuggester(LocationHelper(context), repository, scope)
    private val notifier = Notifier(context)
    private val autoBackup = MutableStateFlow(AutoBackupState())
    private val viewModel =
        TimeTrackingViewModel(repository, placeSuggester, ClockIn(repository, placeSuggester, scope), autoBackup, notifier)
    private val messages = mutableListOf<String>()
    private var state: TimeTrackingUiState? = null

    @Before
    fun setUp() {
        runBlocking {
            repository.getActiveLocations().forEach {
                repository.saveLocation(it.copy(latitude = if (it.isHome) DevicePosition.HOME else DevicePosition.OFFICE, longitude = 8.0))
            }
        }
        DevicePosition.allow()
        scope.launch { notifier.messages.collect { messages += it.text } }
        scope.launch { viewModel.uiState.collect { state = it } }
        waitUntil { state != null }
    }

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
    }

    private fun waitUntil(condition: () -> Boolean) = waitUntil({ "Messages: $messages, state: $state" }, condition)

    private fun session(): WorkSession = runBlocking { repository.allSessions.first() }.single()
    private fun location(isHome: Boolean) = runBlocking { repository.getActiveLocations() }.single { it.isHome == isHome }

    private fun start(message: String) {
        viewModel.startWork(null)
        waitUntil { messages.isNotEmpty() }
        assertEquals(message, messages.single())
    }

    private fun setDefaultTransport(transport: Transport) =
        runBlocking { repository.updateProfile { it.copy(defaultTransportation = transport) } }

    @Test
    fun `at a workplace the default transport counts`() {
        setDefaultTransport(Transport.BICYCLE)
        DevicePosition.moveTo(DevicePosition.OFFICE)
        start("Eingestempelt: Büro (🚲 Fahrrad)")
        assertEquals(Transport.BICYCLE, session().transportation)
        assertEquals(location(isHome = false).id to location(isHome = true).id, session().let { it.locationId to it.homeId })
    }

    @Test
    fun `at home there is no transport`() {
        DevicePosition.moveTo(DevicePosition.HOME)
        start("Eingestempelt: Zuhause")
        assertEquals(location(isHome = true).id to null, session().let { it.locationId to it.transportation })
    }

    @Test
    fun `a chosen home has no transport either`() {
        viewModel.startWork(location(isHome = true))
        waitUntil { messages.isNotEmpty() }
        assertEquals("Eingestempelt: Zuhause", messages.single())
        assertNull(session().transportation)
    }

    @Test
    fun `too far away from every location it is unknown`() {
        DevicePosition.moveTo(DevicePosition.ELSEWHERE)
        start("Eingestempelt, Arbeitsort unbekannt: Kein Arbeitsort in der Nähe")
        waitUntil { state?.unknownPlaceSessions?.size == 1 }
        assertNull(session().locationId)
    }

    @Test
    fun `work starts at once and the position is waited for no longer than ten seconds`() {
        DevicePosition.switchOn()
        val before = System.currentTimeMillis()
        viewModel.startWork(null)
        waitUntil { state?.locatingIds?.isNotEmpty() == true && state?.activeSession != null }
        assertTrue(session().startTimeMillis - before < 5_000)
        assertTrue(messages.isEmpty())
        assertTrue(state!!.unknownPlaceSessions.isEmpty())

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(9))
        assertTrue(messages.isEmpty())
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        waitUntil { messages.isNotEmpty() && state?.unknownPlaceSessions?.size == 1 }
        assertEquals("Eingestempelt, Arbeitsort unbekannt: Standort nicht bestimmbar", messages.single())
    }

    @Test
    fun `a position that arrives after clocking out still counts`() {
        DevicePosition.switchOn()
        viewModel.startWork(null)
        waitUntil { state?.locatingIds?.isNotEmpty() == true }
        viewModel.stopWork()
        waitUntil { messages.isNotEmpty() }
        DevicePosition.moveTo(DevicePosition.OFFICE)
        waitUntil { session().locationId != null }
        assertEquals(location(isHome = false).id, session().locationId)
        assertTrue(session().endTimeMillis != null)
        waitUntil { state?.locatingIds?.isEmpty() == true }
        repeat(20) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
        assertEquals(listOf("Feierabend gespeichert"), messages)
    }

    @Test
    fun `a pause is started and ended once`() {
        runBlocking { repository.startWork(location(isHome = false).id) }
        viewModel.pauseWork()
        waitUntil { messages.lastOrNull() == "Pause gestartet" && session().currentPauseStartMillis != null }
        viewModel.pauseWork()
        viewModel.resumeWork()
        waitUntil { messages.size == 2 && session().currentPauseStartMillis == null }
        assertEquals("Pause beendet – Weiter geht's!", messages.last())
    }

    @Test
    fun `clocking out much too late asks to check the estimated end`() {
        runBlocking {
            repository.insertManualSession(
                WorkSession(date = "2026-06-01", startTimeMillis = System.currentTimeMillis() - 23 * 3_600_000L, locationId = location(isHome = false).id)
            )
        }
        viewModel.stopWork()
        waitUntil { messages.isNotEmpty() }
        assertEquals("Ende geschätzt, bitte prüfen", messages.single())
        assertTrue(session().isEndEstimated)
    }

    @Test
    fun `a chosen location is not compared with the position`() {
        DevicePosition.moveTo(DevicePosition.ELSEWHERE)
        viewModel.startWork(location(isHome = false))
        waitUntil { messages.isNotEmpty() }
        assertEquals("Eingestempelt: Büro (🚗 Auto)", messages.single())
        assertEquals(location(isHome = false).id, session().locationId)
    }

    @Test
    fun `a backup that failed for days is reported`() {
        val day = 24 * 3_600_000L
        val now = System.currentTimeMillis()
        autoBackup.value = AutoBackupState(isEnabled = true, enabledAt = now - 9 * day, lastSuccess = now - 4 * day, failure = AutoBackupFailure.FOLDER_UNREACHABLE)
        waitUntil { state?.backupFailure == AutoBackupFailure.FOLDER_UNREACHABLE }
        autoBackup.value = autoBackup.value.copy(lastSuccess = now - 2 * day)
        waitUntil { state?.backupFailure == null }
    }

    private fun waitForTimeout() {
        waitUntil { state?.locatingIds?.isNotEmpty() == true }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(11))
        waitUntil { messages.isNotEmpty() }
    }

    @Test
    fun `a new position counts more than one from the way to work`() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(5))
        DevicePosition.wasAt(DevicePosition.ELSEWHERE, ageSeconds = 90)
        viewModel.startWork(null)
        waitUntil { state?.locatingIds?.isNotEmpty() == true }
        assertTrue(messages.isEmpty())
        DevicePosition.moveTo(DevicePosition.OFFICE)
        waitUntil { messages.isNotEmpty() }
        assertEquals("Eingestempelt: Büro (🚗 Auto)", messages.single())
    }

    @Test
    fun `an imprecise position does not decide`() {
        DevicePosition.moveTo(DevicePosition.OFFICE, accuracy = 6000f)
        start("Eingestempelt, Arbeitsort unbekannt: Standort zu ungenau")
        assertNull(session().locationId)
    }

    @Test
    fun `the location shown as recognized counts if there is no reception anymore`() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(5))
        DevicePosition.moveTo(DevicePosition.OFFICE)
        placeSuggester.refresh()
        waitUntil { state?.suggestion is DevicePlace.Known }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(3))
        viewModel.startWork(null)
        waitForTimeout()
        assertEquals("Eingestempelt: Büro (🚗 Auto)", messages.single())
    }

    @Test
    fun `an old suggestion is not shown while the position is determined again`() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(5))
        DevicePosition.moveTo(DevicePosition.OFFICE)
        placeSuggester.refresh()
        waitUntil { state?.suggestion is DevicePlace.Known }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(3))
        placeSuggester.refresh()
        assertNull(placeSuggester.suggestion.value)
    }

    @Test
    fun `a precise position from just before counts more than a new imprecise one`() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(5))
        DevicePosition.wasAt(DevicePosition.OFFICE, ageSeconds = 60, provider = LocationManager.GPS_PROVIDER)
        DevicePosition.moveTo(DevicePosition.OFFICE, accuracy = 1500f)
        viewModel.startWork(null)
        waitForTimeout()
        assertEquals("Eingestempelt: Büro (🚗 Auto)", messages.single())
    }
}
