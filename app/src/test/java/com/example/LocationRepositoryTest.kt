package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.WorkDatabase
import com.example.data.model.WorkSession
import com.example.data.repository.WorkRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LocationRepositoryTest {

    private val db = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(),
        WorkDatabase::class.java
    ).build()
    private val repository = WorkRepository(db)

    @After
    fun tearDown() = db.close()

    private suspend fun location(name: String) = repository.getActiveLocations().single { it.name == name }
    private suspend fun names() = repository.getActiveLocations().map { it.name }
    private suspend fun sessions() = repository.allSessions.first().sortedBy { it.id }
    private suspend fun record(locationId: Long) =
        repository.insertManualSession(WorkSession(date = "2026-06-01", startTimeMillis = 0, endTimeMillis = 1, locationId = locationId))

    @Test
    fun `used locations are archived and unused ones deleted`() = runBlocking {
        val office = location("Office")
        repository.assignTag(office.id, "AA:BB")
        record(office.id)
        repository.insertLocation("Kunde", null, null, isHome = false)
        assertFalse(repository.deleteLocation(location("Kunde")))
        assertTrue(repository.deleteLocation(office))
        assertEquals(listOf("Home"), names())
        assertFalse(repository.isRegisteredTag("AA:BB"))
        assertEquals(listOf("Home", "Office"), repository.allLocations.first().map { it.name })
        assertEquals(office.id, sessions().single().locationId)

        // The name can be used for the new office, the old one then cannot return under it
        assertTrue(repository.insertLocation("office", null, null, isHome = false))
        assertFalse(repository.restoreLocation(office))
        assertFalse(repository.renameLocation(location("Home").id, "Office"))
        assertTrue(repository.renameLocation(location("office").id, "Neubau"))
        assertTrue(repository.restoreLocation(office))
        assertEquals(setOf("Home", "Neubau", "Office"), names().toSet())
    }

    @Test
    fun `recorded distance stays after moving`() = runBlocking {
        val home = location("Home").id
        val office = location("Office").id
        record(office)
        record(home)
        repository.updateCoordinates(office, 50.1, 8.0)
        assertNull(sessions()[0].distanceKm)
        // The first known position also completes earlier sessions
        repository.updateCoordinates(home, 50.0, 8.0)
        assertEquals(11.1, sessions()[0].distanceKm!!, 0.1)
        assertNull(sessions()[1].distanceKm)

        repository.updateCoordinates(home, 50.05, 8.0)
        record(office)
        assertEquals(listOf(11.1, null, 5.6), sessions().map { s -> s.distanceKm?.let { Math.round(it * 10) / 10.0 } })

        // Editing keeps the distance unless the location changes
        repository.updateSession(sessions()[0].copy(notes = "x"))
        assertEquals(11.1, sessions()[0].distanceKm!!, 0.1)
        repository.updateSession(sessions()[0].copy(locationId = home))
        assertNull(sessions()[0].distanceKm)
        repository.updateSession(sessions()[0].copy(locationId = office))
        assertEquals(5.6, sessions()[0].distanceKm!!, 0.1)
    }
}
