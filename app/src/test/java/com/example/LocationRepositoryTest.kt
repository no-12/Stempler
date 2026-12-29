package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.WorkDatabase
import com.example.data.model.WorkLocation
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
    private suspend fun move(id: Long, latitude: Double) =
        repository.saveLocation(repository.getActiveLocations().single { it.id == id }.copy(latitude = latitude, longitude = 8.0))
    private suspend fun names() = repository.getActiveLocations().map { it.name }
    private suspend fun sessions() = repository.allSessions.first().sortedBy { it.id }
    private suspend fun record(locationId: Long) =
        repository.insertManualSession(WorkSession(date = "2026-06-01", startTimeMillis = 0, endTimeMillis = 1, locationId = locationId))

    @Test
    fun `used locations are archived and unused ones deleted`() = runBlocking {
        val office = location("Office")
        repository.saveLocation(office.copy(tagUid = "AA:BB"))
        record(office.id)
        repository.saveLocation(WorkLocation(name = "Kunde"))
        assertFalse(repository.deleteLocation(location("Kunde")))
        assertTrue(repository.deleteLocation(office))
        assertEquals(listOf("Home"), names())
        assertFalse(repository.isRegisteredTag("AA:BB"))
        assertEquals(listOf("Home", "Office"), repository.allLocations.first().map { it.name })
        assertEquals(office.id, sessions().single().locationId)

        // The name can be used for the new office, the old one then cannot return under it
        assertTrue(repository.saveLocation(WorkLocation(name = "office")))
        assertFalse(repository.restoreLocation(office))
        assertFalse(repository.saveLocation(location("Home").copy(name = "Office")))
        assertTrue(repository.saveLocation(location("office").copy(name = "Neubau")))
        assertTrue(repository.restoreLocation(office))
        assertEquals(setOf("Home", "Neubau", "Office"), names().toSet())
    }

    @Test
    fun `recorded distance stays after moving`() = runBlocking {
        val home = location("Home").id
        val office = location("Office").id
        record(office)
        record(home)
        move(office, 50.1)
        assertNull(sessions()[0].distanceKm)
        // The first known position also completes earlier sessions
        move(home, 50.0)
        assertEquals(11.1, sessions()[0].distanceKm!!, 0.1)
        assertNull(sessions()[1].distanceKm)

        move(home, 50.05)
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

    @Test
    fun `there is only one home`() = runBlocking {
        val old = location("Home").id
        move(old, 50.0)
        move(location("Office").id, 50.1)
        record(old)
        // It may have the same name as the one it replaces, but not that of another location
        assertFalse(repository.saveLocation(WorkLocation(name = "Office", isHome = true)))
        assertTrue(repository.saveLocation(WorkLocation(name = "Home", latitude = 50.05, longitude = 8.0, isHome = true)))
        val home = repository.getActiveLocations().single { it.isHome }
        assertTrue(home.id != old)
        assertEquals(old, sessions().single().locationId)
        record(location("Office").id)
        assertEquals(5.6, sessions()[1].distanceKm!!, 0.1)
        assertEquals(home.id, sessions()[1].homeId)

        // An entry from the time before moving can use the previous home
        repository.updateSession(sessions()[1].copy(homeId = old))
        assertEquals(11.1, sessions()[1].distanceKm!!, 0.1)
        repository.updateSession(sessions()[1].copy(homeId = home.id))
        assertEquals(5.6, sessions()[1].distanceKm!!, 0.1)
        repository.insertManualSession(
            WorkSession(date = "2026-05-01", startTimeMillis = 0, endTimeMillis = 1, locationId = location("Office").id, homeId = old)
        )
        assertEquals(11.1, sessions()[2].distanceKm!!, 0.1)

        // Editing it replaces nothing, restoring the old one does
        assertTrue(repository.saveLocation(home.copy(name = "Neue Wohnung")))
        assertEquals(home.id, repository.getActiveLocations().single { it.isHome }.id)
        assertTrue(repository.restoreLocation(repository.allLocations.first().single { it.id == old }))
        assertEquals(old, repository.getActiveLocations().single { it.isHome }.id)
    }
}
