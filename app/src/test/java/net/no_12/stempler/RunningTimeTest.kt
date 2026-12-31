package net.no_12.stempler

import android.content.Context
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import net.no_12.stempler.data.local.WorkDatabase
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.domain.netMinutes
import net.no_12.stempler.ui.Notifier
import net.no_12.stempler.ui.screens.HistoryViewModel
import net.no_12.stempler.ui.screens.StatisticsViewModel
import net.no_12.stempler.util.Dates
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** While work is running, the calendar and the overview follow the time although no entry changes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RunningTimeTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, WorkDatabase::class.java).build()
    private val repository = WorkRepository(db)
    private val scope = CoroutineScope(Dispatchers.Main)

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
    }

    private fun waitUntil(condition: () -> Boolean) {
        val end = System.nanoTime() + 20_000_000_000
        while (!condition() && System.nanoTime() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
        assertTrue(condition())
    }

    /** @param minutes shown for the running session */
    private fun <T : Any> assertCounts(states: Flow<T?>, minutes: (T) -> Int?) {
        runBlocking { repository.ensureDefaultLocationsAndProfile() }
        var state: T? = null
        scope.launch { states.collect { state = it } }
        waitUntil { state != null }

        // The real clock, which the test cannot move: the first full minute is reached after a few seconds.
        // However long loading takes, the state keeps its time until the looper moves on.
        val start = System.currentTimeMillis() - 54_000
        val before = state
        runBlocking { repository.insertManualSession(WorkSession(date = Dates.today(), startTimeMillis = start)) }
        waitUntil { state != before }
        assertEquals(0, minutes(state!!))
        Thread.sleep((start + 60_500 - System.currentTimeMillis()).coerceAtLeast(0))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(61))
        waitUntil { minutes(state!!)!! >= 1 }
    }

    @Test
    fun `the calendar follows the time`() =
        assertCounts(HistoryViewModel(repository, Notifier(context)).uiState) { it.sessions.singleOrNull()?.netMinutes(it.now) }

    @Test
    fun `the overview follows the time`() =
        assertCounts(StatisticsViewModel(repository, SavedStateHandle()).uiState) { it.report.overview.workedTime.netMinutes }
}
