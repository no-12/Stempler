package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.WorkDatabase
import com.example.data.model.UserProfile
import com.example.data.model.WorkSession
import com.example.data.repository.TagScanResult
import com.example.data.repository.WorkRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TagScanTest {

    private val db = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(),
        WorkDatabase::class.java
    ).build()
    private val repository = WorkRepository(db)

    @After
    fun tearDown() = db.close()

    private suspend fun registerTag() = repository.saveProfile(UserProfile(registeredTagUid = "04:5B"))
    private suspend fun scan(uid: String) = repository.handleTagScan(uid) { "Office" }
    private suspend fun sessions(): List<WorkSession> = repository.allSessions.first()

    @Test
    fun `second scan clocks out even if nothing observes the active session`() = runBlocking {
        registerTag()
        assertTrue(scan("04:5B") is TagScanResult.Started)
        assertEquals(TagScanResult.Stopped, scan("04:5B"))
        assertNotNull(sessions().single().endTimeMillis)
    }

    @Test
    fun `scan during a pause resumes work`() = runBlocking {
        registerTag()
        repository.startWork("Office")
        repository.pauseWork(sessions().single())
        assertEquals(TagScanResult.Resumed, scan("04:5B"))
        val session = sessions().single()
        assertNull(session.currentPauseStartMillis)
        assertNull(session.endTimeMillis)
    }

    @Test
    fun `only the registered tag stamps, regardless of notation`() = runBlocking {
        repository.saveProfile(UserProfile(registeredTagUid = "045b3a"))
        assertEquals(TagScanResult.UnknownTag, scan("AA:BB:CC"))
        assertTrue(sessions().isEmpty())
        assertTrue(scan("04:5B:3A") is TagScanResult.Started)
    }

    @Test
    fun `without a registered tag every scan is ignored`() = runBlocking {
        listOf("", " ", ":").forEach {
            repository.saveProfile(UserProfile(registeredTagUid = it))
            assertEquals(TagScanResult.NoTagRegistered, scan("04:5B"))
        }
        assertTrue(sessions().isEmpty())

        // Also a session that was started by hand keeps running
        repository.startWork("Office")
        assertEquals(TagScanResult.NoTagRegistered, scan("04:5B"))
        assertNull(sessions().single().endTimeMillis)
    }

    @Test
    fun `work cannot be started twice`() = runBlocking {
        assertNotNull(repository.startWork("Office"))
        assertNull(repository.startWork("Home"))
        assertEquals(1, sessions().size)
    }

    @Test
    fun `workplace is corrected once the position is known`() = runBlocking {
        registerTag()
        val started = (scan("04:5B") as TagScanResult.Started).session
        assertEquals("Auto", started.transportation)
        assertTrue(repository.correctWorkplace(started, "Home"))
        assertEquals("Home", sessions().single().workplace)
        assertNull(sessions().single().transportation)
        // The session no longer looks like it did when it was started
        assertFalse(repository.correctWorkplace(started, "Office"))
    }
}
