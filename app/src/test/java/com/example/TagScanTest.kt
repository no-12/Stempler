package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.Transport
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
    private suspend fun scan(uid: String) = repository.handleTagScan(uid) { locations -> locations.single { it.name == "Office" } }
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
        repository.startWork(locationId("Office"))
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
        assertFalse(repository.isRegisteredTag("AA:BB:CC"))
        assertTrue(repository.isRegisteredTag("04:5B:3A"))
        assertTrue(scan("04:5B:3A") is TagScanResult.Started)
    }

    @Test
    fun `without a registered tag every scan is ignored`() = runBlocking {
        listOf("", " ", ":").forEach {
            repository.saveProfile(UserProfile(registeredTagUid = it))
            assertEquals(TagScanResult.UnknownTag, scan("04:5B"))
        }
        assertTrue(sessions().isEmpty())

        // Also a session that was started by hand keeps running
        repository.startWork(locationId("Office"))
        assertEquals(TagScanResult.UnknownTag, scan("04:5B"))
        assertNull(sessions().single().endTimeMillis)
    }

    private suspend fun location(name: String) = repository.getActiveLocations().single { it.name == name }
    private suspend fun locationId(name: String) = location(name).id
    private suspend fun assignTag(name: String, uid: String) = repository.saveLocation(location(name).copy(tagUid = uid))
    private suspend fun tags() = repository.getActiveLocations().associate { it.name to it.tagUid }

    @Test
    fun `tag of a location decides the workplace instead of the position`() = runBlocking {
        assignTag("Home", "AA:BB")
        val started = scan("aabb") as TagScanResult.Started
        assertTrue(started.isPlaceFixedByTag)
        assertEquals("Home", started.location.name)
        assertEquals(locationId("Home"), started.session.locationId)
        assertNull(started.session.transportation)

        // Without a tag in the profile other tags are unknown
        assertEquals(TagScanResult.UnknownTag, scan("04:5B"))

        // The tag of another location clocks out as well and keeps the workplace
        assignTag("Office", "CC:DD")
        assertEquals(TagScanResult.Stopped, scan("CC:DD"))
        assertEquals(locationId("Home"), sessions().single().locationId)
    }

    @Test
    fun `tag without a fixed place keeps working next to location tags`() = runBlocking {
        registerTag()
        assignTag("Home", "AA:BB")
        val started = scan("04:5B") as TagScanResult.Started
        assertFalse(started.isPlaceFixedByTag)
        assertEquals("Office", started.location.name)
    }

    @Test
    fun `a tag belongs to one location only`() = runBlocking {
        assignTag("Home", "AA:BB")
        assignTag("Office", "aabb")
        assertEquals(mapOf("Home" to "", "Office" to "aabb"), tags())
        assertTrue(repository.hasRegisteredTag.first())
        assignTag("Office", "")
        assertFalse(repository.hasRegisteredTag.first())
        assertEquals(TagScanResult.UnknownTag, scan("AA:BB"))
    }

    @Test
    fun `work cannot be started twice`() = runBlocking {
        assertNotNull(repository.startWork(locationId("Office")))
        assertNull(repository.startWork(locationId("Home")))
        assertEquals(1, sessions().size)
    }

    @Test
    fun `workplace is corrected once the position is known`() = runBlocking {
        registerTag()
        val started = (scan("04:5B") as TagScanResult.Started).session
        assertEquals(Transport.CAR, started.transportation)
        assertTrue(repository.correctLocation(started, location("Home")))
        assertEquals(locationId("Home"), sessions().single().locationId)
        assertNull(sessions().single().transportation)
        // The session no longer looks like it did when it was started
        assertFalse(repository.correctLocation(started, location("Office")))
    }

    @Test
    fun `saving an edited entry does not undo clocking out meanwhile`() = runBlocking {
        registerTag()
        scan("04:5B")
        val shown = sessions().single()
        assertEquals(TagScanResult.Stopped, scan("04:5B"))
        val end = sessions().single().endTimeMillis

        repository.updateSession(shown, shown.copy(notes = "Kunde"))
        assertNotNull(end)
        assertEquals(end, sessions().single().endTimeMillis)
        assertEquals("Kunde", sessions().single().notes)

        // What was changed counts, also an earlier end
        repository.updateSession(shown, shown.copy(endTimeMillis = end!! - 1))
        assertEquals(end - 1, sessions().single().endTimeMillis)
    }

    @Test
    fun `saving an entry that was deleted meanwhile does nothing`() = runBlocking {
        val session = repository.startWork(locationId("Office"))!!
        repository.deleteSession(session.id)
        repository.updateSession(session, session.copy(notes = "Kunde"))
        assertTrue(sessions().isEmpty())
    }
}
