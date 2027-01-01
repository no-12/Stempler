package net.no_12.stempler

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import net.no_12.stempler.data.backup.AutoBackup
import net.no_12.stempler.data.backup.AutoBackupSettings
import net.no_12.stempler.data.backup.BackupFile
import net.no_12.stempler.data.backup.BackupFolder
import net.no_12.stempler.data.backup.SecretStore
import net.no_12.stempler.data.local.WorkDatabase
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.location.LocationHelper
import net.no_12.stempler.location.PlaceSuggester
import net.no_12.stempler.ui.Notifier
import net.no_12.stempler.ui.screens.BackupViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Export and import are covered by [BackupImportTest]. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupViewModelTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, WorkDatabase::class.java).build()
    private val repository = WorkRepository(db)
    private val scope = CoroutineScope(Dispatchers.Main)
    private val notifier = Notifier(context)
    private val secrets = object : SecretStore {
        override fun protect(secret: String) = secret.reversed()
        override fun reveal(protected: String) = protected.reversed()
    }
    private val files = BackupFile(context)
    private val autoBackup = AutoBackup(
        repository, AutoBackupSettings(context), BackupFolder(context), files, secrets, setScheduled = {}, now = System::currentTimeMillis
    )
    private val viewModel =
        BackupViewModel(repository, files, autoBackup, PlaceSuggester(LocationHelper(context), repository, scope), notifier)
    private val messages = mutableListOf<String>()
    private val folder = TestFolder(File(context.cacheDir, "Sicherung"))

    @Before
    fun setUp() {
        runBlocking { repository.ensureDefaultLocationsAndProfile() }
        scope.launch { notifier.messages.collect { messages += it.text } }
    }

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
    }

    private fun assertMessage(expected: String, action: () -> Unit) {
        messages.clear()
        action()
        waitUntil({ "$expected, but was $messages" }) { messages == listOf(expected) && !viewModel.uiState.value.isBusy }
    }

    private val state get() = viewModel.uiState.value.autoBackup

    @Test
    fun `switching on and every change back up at once`() {
        assertMessage("Das wurde unterbrochen. Bitte versuche es noch einmal.") { viewModel.enableAutoBackup(folder.uri) }
        assertFalse(state.isEnabled)

        viewModel.choosePassword(null)
        assertMessage("Daten gesichert") { viewModel.enableAutoBackup(folder.uri) }
        assertEquals(1, folder.names.size)
        assertMessage("Daten gesichert") { viewModel.changePassword("ein langes Passwort") }
        assertTrue(folder.names.toString(), folder.names.any { it.endsWith(".sql.enc") })
        assertMessage("Daten gesichert") { viewModel.changeMaxCopies(3) }
        assertEquals(3, state.maxCopies)

        viewModel.disableAutoBackup()
        waitUntil { !state.isEnabled }
    }

    @Test
    fun `a failure is reported and can be tried again`() {
        FolderProvider.isFull = true
        viewModel.choosePassword(null)
        assertMessage("Die Sicherung ist fehlgeschlagen.") { viewModel.enableAutoBackup(folder.uri) }
        FolderProvider.isFull = false
        assertMessage("Daten gesichert") { viewModel.backUpNow() }

        val other = TestFolder(File(context.cacheDir, "Anderer"))
        assertMessage("Daten gesichert") { viewModel.changeFolder(other.uri) }
        assertEquals(1, other.names.size)
    }
}
