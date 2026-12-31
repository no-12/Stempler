package net.no_12.stempler

import android.content.Context
import android.content.pm.PackageManager
import android.nfc.NfcAdapter
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import net.no_12.stempler.data.local.WorkDatabase
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.location.ClockIn
import net.no_12.stempler.location.LocationHelper
import net.no_12.stempler.location.PlaceSuggester
import net.no_12.stempler.ui.MainViewModel
import net.no_12.stempler.ui.Notifier
import net.no_12.stempler.ui.TagReader
import net.no_12.stempler.ui.TagTarget
import net.no_12.stempler.ui.theme.Appearance
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainViewModelTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, WorkDatabase::class.java).build()
    private val repository = WorkRepository(db)
    private val scope = CoroutineScope(Dispatchers.Main)
    private val tagReader = TagReader(context)
    private val notifier = Notifier(context)
    private val messages = mutableListOf<String>()
    private var isTagScanEnabled = false

    private val placeSuggester = PlaceSuggester(LocationHelper(context), repository, scope)

    private val viewModel = MainViewModel(
        repository, placeSuggester, ClockIn(repository, placeSuggester, scope), tagReader, notifier,
        MutableStateFlow(Appearance()), backUp = {}, setTagScanEnabled = { isTagScanEnabled = it }
    )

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
        assertTrue("Messages: $messages", condition())
    }

    private fun scanAfter(seconds: Long) {
        ShadowSystemClock.advanceBy(Duration.ofSeconds(seconds))
        viewModel.handleTagScan("04:5B")
    }

    @Test
    fun `a new tag is saved first and stamps once per touch afterwards`() {
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_NFC, true)
        shadowOf(NfcAdapter.getDefaultAdapter(context)).setEnabled(true)

        tagReader.start(TagTarget.AnyPlace)
        waitUntil { viewModel.isNfcNeeded.value }
        scanAfter(10)
        // Saved before the UI is ready to show messages
        waitUntil { isTagScanEnabled }
        scope.launch { notifier.messages.collect { messages += it.text } }
        waitUntil { messages.size == 1 }
        assertEquals("NFC-Chip gespeichert", messages.single())
        assertEquals("04:5B", runBlocking { repository.profile.first() }.registeredTagUid)

        scanAfter(5)
        waitUntil { messages.size == 2 }
        assertEquals("NFC-Chip erkannt: 04:5B\nEingestempelt, Arbeitsort unbekannt: Standort nicht freigegeben", messages.last())

        // The phone lies on the tag, which is reported every two seconds
        repeat(3) { scanAfter(2) }
        scanAfter(4)
        waitUntil { messages.size == 3 }
        assertEquals("NFC-Chip erkannt: 04:5B\nAusgestempelt und Feierabend!", messages.last())
        assertEquals(1, runBlocking { repository.allSessions.first() }.size)
    }
}
