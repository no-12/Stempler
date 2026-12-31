package net.no_12.stempler

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import net.no_12.stempler.data.backup.AutoBackup
import net.no_12.stempler.data.backup.AutoBackupSettings
import net.no_12.stempler.data.backup.AutoBackupState
import net.no_12.stempler.data.backup.BackupCopy
import net.no_12.stempler.data.backup.BackupFile
import net.no_12.stempler.data.backup.BackupFolder
import net.no_12.stempler.data.backup.BackupWorker
import net.no_12.stempler.data.backup.SecretStore
import net.no_12.stempler.data.local.WorkDatabase
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.domain.SessionInput
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AutoBackupTest {

    /** Robolectric has no Android keystore. */
    private class TestSecrets : SecretStore {
        var isKeyLost = false
        override fun protect(secret: String) = secret.reversed()
        override fun reveal(protected: String) = if (isKeyLost) throw IOException() else protected.reversed()
    }

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, WorkDatabase::class.java).build()
    private val repository = WorkRepository(db)
    private val files = BackupFile(context)
    private val folder = TestFolder(File(context.cacheDir, "Sicherung"))
    private val secrets = TestSecrets()
    private var isScheduled = false
    private var day = LocalDate.parse("2026-06-01")
    private var time = LocalTime.of(20, 0)
    private val autoBackup = create()
    private val state get() = autoBackup.state.value

    private fun now() = day.atTime(time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun create() = AutoBackup(
        repository, AutoBackupSettings(context), BackupFolder(context), files, secrets,
        setScheduled = { isScheduled = it }, now = ::now
    )

    @After
    fun tearDown() = db.close()

    private suspend fun changeData() {
        val office = repository.getActiveLocations().first { !it.isHome }
        repository.insertManualSession(SessionInput("$day", "08:00", null, "16:30", "30").toSession(office.id))
    }

    private fun name(date: String) = "stempler-auto-${date}_20-00-00.sql"

    @Test
    fun `the last seven different states are kept`() = runBlocking {
        val foreign = File(folder.directory, name("2020-01-01")).apply { writeText("not from this app") }
        autoBackup.enable(folder.uri, null)
        assertTrue(isScheduled)
        repeat(9) {
            changeData()
            assertTrue(autoBackup.run())
            day = day.plusDays(1)
        }
        assertEquals(listOf(foreign.name) + (3..9).map { name("2026-06-0$it") }, folder.names)
        assertEquals(7, state.copies.size)

        // Nothing changed: no new copy, but still a success
        assertTrue(autoBackup.run())
        assertEquals(8, folder.names.size)
        assertEquals(now(), state.lastSuccess)

        // The settings survive a restart of the app
        assertEquals(state, create().state.value)

        val newest = files.read(Uri.parse(state.copies.first().uri))
        assertEquals(9, newest.sessions.size)
        assertEquals("not from this app", foreign.readText())
    }

    @Test
    fun `the number of copies can be changed`() = runBlocking {
        autoBackup.enable(folder.uri, null)
        autoBackup.changeMaxCopies(8)
        repeat(9) {
            changeData()
            autoBackup.run()
            day = day.plusDays(1)
        }
        assertEquals((2..9).map { name("2026-06-0$it") }, folder.names)

        // Also without a change of the data
        autoBackup.changeMaxCopies(3)
        assertTrue(autoBackup.run())
        assertEquals((7..9).map { name("2026-06-0$it") }, folder.names)
        assertEquals(3, state.copies.size)
    }

    @Test
    fun `there is one copy for a day with the latest data`() = runBlocking {
        autoBackup.enable(folder.uri, null)
        repeat(3) {
            changeData()
            day = day.plusDays(1)
            time = time.plusSeconds(1)
            autoBackup.run()
            day = day.minusDays(1)
        }
        assertEquals(listOf("stempler-auto-2026-06-02_20-00-03.sql"), folder.names)
        assertEquals(3, files.read(Uri.parse(state.copies.single().uri)).sessions.size)
        // Deleted by the user
        File(folder.directory, folder.names.single()).delete()
        assertTrue(autoBackup.run())
        assertEquals(1, folder.names.size)
        assertEquals(1, state.copies.size)
        assertEquals(3, files.read(Uri.parse(state.copies.single().uri)).sessions.size)
    }

    @Test
    fun `a failure deletes nothing and is reported`() = runBlocking {
        autoBackup.enable(folder.uri, null)
        repeat(7) {
            changeData()
            autoBackup.run()
            day = day.plusDays(1)
        }
        val before = folder.names
        changeData()
        FolderProvider.isFull = true
        assertFalse(autoBackup.run())
        assertEquals(before, folder.names)
        assertTrue(state.failure!!, "Speicher" in state.failure!!)
        assertFalse(state.isOverdue(now()))
        day = day.plusDays(2)
        assertTrue(state.isOverdue(now()))

        FolderProvider.isFull = false
        assertTrue(autoBackup.run())
        assertNull(state.failure)
        assertFalse(state.isOverdue(now()))

        folder.directory.deleteRecursively()
        assertFalse(autoBackup.run())
        assertTrue(state.failure!!, "Ordner" in state.failure!!)
    }

    @Test
    fun `encrypted copies are never replaced by readable ones`() = runBlocking {
        autoBackup.enable(folder.uri, "ein langes Passwort")
        assertTrue(autoBackup.run())
        assertEquals(listOf("${name("2026-06-01")}.enc"), folder.names)
        val copy = Uri.parse(state.copies.single().uri)
        assertEquals(2, files.read(copy, "ein langes Passwort").locations.size)

        secrets.isKeyLost = true
        day = day.plusDays(1)
        changeData()
        assertFalse(autoBackup.run())
        assertTrue(state.failure!!, "Passwort" in state.failure!!)
        assertEquals(1, folder.names.size)

        // Without a change of the data the new setting still leads to a new copy
        secrets.isKeyLost = false
        autoBackup.run()
        autoBackup.changePassword(null)
        assertTrue(autoBackup.run())
        assertTrue(name("2026-06-02") in folder.names)
    }

    @Test
    fun `switching off and changing the folder keep all files`() = runBlocking {
        autoBackup.enable(folder.uri, null)
        autoBackup.run()
        autoBackup.disable()
        assertFalse(isScheduled)
        assertFalse(autoBackup.run())
        assertEquals(1, folder.names.size)

        val other = TestFolder(File(context.cacheDir, "Andere"))
        autoBackup.enable(other.uri, null)
        assertTrue(autoBackup.run())
        assertEquals(1, folder.names.size)
        assertEquals(1, other.names.size)
        assertEquals(1, state.copies.size)
    }

    @Test
    fun `opening the app only makes up for a missed backup`() = runBlocking {
        autoBackup.runIfDue()
        assertEquals(emptyList<String>(), folder.names)
        autoBackup.enable(folder.uri, null)
        autoBackup.runIfDue()
        changeData()
        autoBackup.runIfDue()
        assertEquals(1, folder.names.size)
        day = day.plusDays(1)
        autoBackup.runIfDue()
        assertEquals(2, folder.names.size)
    }

    @Test
    fun `a damaged settings file does not keep the app from starting`() {
        val settings = AutoBackupSettings(context)
        val state = AutoBackupState(true, "content://a", "x", listOf(BackupCopy("content://b", "2026-06-01")), 30, "h", 1, 2, "f")
        settings.update { state }
        assertEquals(state, AutoBackupSettings(context).state.value)
        // Written before the number could be changed
        val file = File(context.noBackupFilesDir, "auto_backup.json")
        file.writeText(file.readText().replace("\"maxCopies\":30,", ""))
        assertEquals(state.copy(maxCopies = 7), AutoBackupSettings(context).state.value)
        file.writeText("{")
        assertEquals(AutoBackupState(), AutoBackupSettings(context).state.value)
    }

    @Test
    fun `Android starts the backup once a day`() = runBlocking {
        val workManager = WorkManager.getInstance(context)
        fun states() = workManager.getWorkInfosForUniqueWork("auto_backup").get().map { it.state }
        BackupWorker.setScheduled(context, true)
        BackupWorker.setScheduled(context, true)
        assertEquals(listOf(WorkInfo.State.ENQUEUED), states())
        BackupWorker.setScheduled(context, false)
        assertEquals(listOf(WorkInfo.State.CANCELLED), states())

        val container = context.appContainer
        container.autoBackup.enable(folder.uri, null)
        TestListenableWorkerBuilder<BackupWorker>(context).build().doWork()
        assertEquals(1, folder.names.size)
        container.autoBackup.disable()
    }

    @Test
    fun `a folder of an app with errors does not crash this one`() = runBlocking {
        autoBackup.enable(folder.uri, null)
        FolderProvider.isBroken = true
        assertFalse(autoBackup.run())
        assertTrue(state.failure!!, "nicht geschrieben" in state.failure!!)
        assertEquals(emptyList<String>(), folder.names)
    }

    @Test
    fun `files that are only temporarily not listed are still known`() = runBlocking {
        autoBackup.enable(folder.uri, null)
        autoBackup.changeMaxCopies(2)
        repeat(3) {
            changeData()
            FolderProvider.isLoading = it == 2
            assertTrue(autoBackup.run())
            day = day.plusDays(1)
        }
        assertEquals(listOf(name("2026-06-02"), name("2026-06-03")), folder.names)
    }

    @Test
    fun `if another folder cannot be stored the old one stays in use`() = runBlocking {
        autoBackup.enable(folder.uri, null)
        val other = TestFolder(File(context.cacheDir, "Andere"))
        // Nothing can be written to the file of the settings
        val blocker = File(context.noBackupFilesDir, "auto_backup.json.new").apply { mkdirs() }
        assertThrows(IOException::class.java) { runBlocking { autoBackup.changeFolder(other.uri) } }
        assertEquals(listOf(folder.uri), context.contentResolver.persistedUriPermissions.map { it.uri })
        blocker.delete()
        assertTrue(autoBackup.run())
        assertEquals(1, folder.names.size)
    }

    @Test
    fun `a copy is still registered if the backup is stopped while writing`() = runBlocking {
        autoBackup.enable(folder.uri, "ein langes Passwort")
        val job = CoroutineScope(Dispatchers.Default).launch { autoBackup.run() }
        withTimeout(20_000) { while (folder.names.isEmpty()) delay(1) }
        job.cancelAndJoin()
        assertEquals(folder.names, state.copies.map { File(Uri.parse(it.uri).lastPathSegment!!).name })
        assertEquals(1, files.read(Uri.parse(state.copies.single().uri), "ein langes Passwort").periods.size)
    }
}
