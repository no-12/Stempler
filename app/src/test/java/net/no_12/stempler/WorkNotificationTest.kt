package net.no_12.stempler

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.text.format.DateFormat
import android.widget.FrameLayout
import android.widget.TextClock
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import java.util.Calendar
import java.util.TimeZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import net.no_12.stempler.data.local.WorkDatabase
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.ui.WorkNotification
import net.no_12.stempler.ui.theme.Appearance
import net.no_12.stempler.ui.theme.AppearanceSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Uses the real container, so that the buttons go through the receiver of the manifest. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkNotificationTest {

    @get:Rule
    val freshDatabase = FreshDatabaseRule()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val repository by lazy { testRepository(WorkDatabase.getDatabase(context)) }

    private val running get() = shadowOf(manager).getNotification(WorkNotification.RUNNING_ID)
    private val stopped get() = shadowOf(manager).getNotification(WorkNotification.STOPPED_ID)

    private val Notification?.title get() = this?.extras?.getString(Notification.EXTRA_TITLE)
    private val Notification.text get() = extras.getCharSequence(Notification.EXTRA_TEXT).toString()
    private val Notification.buttons get() = actions.map { it.title.toString() }

    private fun Notification?.press(button: String) = this!!.actions.single { it.title == button }.actionIntent.send()

    /** What the clock shows then. */
    private fun Notification.elapsedAt(millis: Long): String {
        val clock = contentView.apply(context, FrameLayout(context)).findViewById<TextClock>(R.id.elapsed)
        val time = Calendar.getInstance(TimeZone.getTimeZone(clock.timeZone)).apply { timeInMillis = millis }
        assertEquals(clock.format24Hour.toString(), clock.format12Hour.toString())
        return DateFormat.format(clock.format24Hour, time).toString()
    }

    private fun startApp() {
        AppearanceSettings(context).set(Appearance(showWorkNotification = true))
        context.appContainer
    }

    private fun session() = runBlocking { repository.allSessions.first() }.single()

    /** Started an hour ago, with ten minutes of pause. */
    private fun startWork(place: String? = "Büro"): WorkSession = runBlocking {
        val id = repository.getActiveLocations().firstOrNull { it.name == place }?.id
        val start = System.currentTimeMillis() - 3_600_000L
        repository.insertManualSession(WorkSession(date = "2026-12-29", startTimeMillis = start, pauseDurationSeconds = 600, locationId = id))
        session()
    }

    @Test
    fun `work is paused, resumed and ended from the notification`() {
        startApp()
        val session = startWork()
        waitUntil { running.title == "Arbeit läuft: Büro" }
        assertEquals(listOf("Pause", "Feierabend"), running.buttons)
        val zero = session.startTimeMillis + 600_000L
        assertEquals("0h 00m", running.elapsedAt(zero))
        assertEquals("0h 50m", running.elapsedAt(zero + 50 * 60_000L))
        assertEquals("15h 07m", running.elapsedAt(zero + (15 * 60 + 7) * 60_000L))
        assertTrue(NotificationCompat.getOngoing(running))

        running.press("Pause")
        waitUntil { running.title == "Pause läuft" }
        assertEquals(listOf("Weiter", "Feierabend"), running.buttons)
        assertEquals("0h 30m", running.elapsedAt(session().currentPauseStartMillis!! + 30 * 60_000L))

        running.press("Weiter")
        waitUntil { running.title == "Arbeit läuft: Büro" }
        assertNull(session().currentPauseStartMillis)

        running.press("Feierabend")
        waitUntil { stopped != null && running == null }
        assertEquals("Feierabend gespeichert", stopped.title)
        assertEquals("Arbeitszeit: 0h 50m", stopped.text)
        assertTrue(session().endTimeMillis != null)

        stopped.press("Rückgängig")
        waitUntil { running.title == "Arbeit läuft: Büro" }
        assertNull(stopped)
        assertNull(session().endTimeMillis)
    }

    @Test
    fun `the clock counts from every time of the day`() {
        startApp()
        listOf(0, 1, 11 * 60 + 59, 12 * 60, 12 * 60 + 1, 23 * 60 + 59).forEach { minute ->
            val start = 1_798_000_000_000L / 86_400_000L * 86_400_000L + minute * 60_000L
            runBlocking {
                repository.deleteEntries(repository.allSessions.first().map { it.id }.toSet(), emptySet())
                repository.insertManualSession(WorkSession(date = "2026-12-22", startTimeMillis = start))
            }
            waitUntil({ "minute $minute" }) { running?.elapsedAt(start + 61 * 60_000L) == "1h 01m" }
        }
    }

    @Test
    fun `undo says if it is too late`() {
        startApp()
        startWork()
        waitUntil { running != null }
        running.press("Feierabend")
        waitUntil { stopped != null && running == null }
        runBlocking { repository.deleteEntries(setOf(session().id), emptySet()) }
        stopped.press("Rückgängig")
        waitUntil { stopped.title == "Rückgängig machen ist nicht mehr möglich" }
        assertNull(running)
    }

    @Test
    fun `the lock screen does not show the place`() {
        startApp()
        startWork()
        waitUntil { running != null }
        assertEquals(Notification.VISIBILITY_PRIVATE, running.visibility)
        assertEquals("Arbeit läuft", running.publicVersion.title)
        assertEquals(running.buttons, running.publicVersion.buttons)
    }

    @Test
    fun `it follows changes made in the app and the switch`() {
        val appearance = MutableStateFlow(Appearance())
        val scope = CoroutineScope(Dispatchers.Main)
        val notification = WorkNotification(context, repository, appearance)
        notification.start(scope)
        startWork(place = null)
        runBlocking { notification.refresh() }
        assertNull(running)

        appearance.value = Appearance(showWorkNotification = true)
        waitUntil { running.title == "Arbeit läuft" }
        runBlocking { repository.pauseWork() }
        waitUntil { running.title == "Pause läuft" }
        appearance.value = Appearance()
        waitUntil { running == null }
        appearance.value = Appearance(showWorkNotification = true)
        waitUntil { running != null }
        runBlocking { repository.stopWork() }
        waitUntil { running == null }
        assertNull(stopped)
        scope.cancel()
    }

    @Test
    fun `it is back after a restart of the phone`() {
        startApp()
        startWork()
        waitUntil { running != null }
        manager.cancelAll()
        val boot = Intent(Intent.ACTION_BOOT_COMPLETED).setPackage(context.packageName)
        assertFalse(context.packageManager.queryBroadcastReceivers(boot, 0).isEmpty())
        context.sendBroadcast(boot)
        waitUntil { running != null }
    }
}
