package net.no_12.stempler

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import net.no_12.stempler.data.local.WorkDatabase
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.data.model.commuteDistance
import net.no_12.stempler.data.repository.WorkRepository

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

    private suspend fun distances() =
        sessions().map { s -> repository.allLocations.first().commuteDistance(s, repository.roadDistances.first())?.let { Math.round(it.km * 10) / 10.0 } }

    @Test
    fun `distance follows the locations of the session`() = runBlocking {
        val home = location("Home").id
        val office = location("Office").id
        record(office)
        record(home)
        move(office, 50.1)
        assertEquals(listOf(null, null), distances())
        move(home, 50.0)
        assertEquals(listOf(11.1, null), distances())
        move(home, 50.05)
        assertEquals(listOf(5.6, null), distances())

        sessions()[0].let { repository.updateSession(it, it.copy(locationId = home)) }
        assertEquals(listOf(null, null), sessions().map { it.homeId })
        sessions()[0].let { repository.updateSession(it, it.copy(locationId = office)) }
        assertEquals(listOf(5.6, null), distances())
    }

    @Test
    fun `road distance belongs to home and workplace`() = runBlocking {
        val oldHome = location("Home").id
        val office = location("Office")
        move(oldHome, 50.0)
        move(office.id, 50.1)
        record(office.id)
        repository.saveLocation(location("Office"), mapOf(oldHome to 14.5))
        assertEquals(listOf(14.5), distances())

        // The straight line until the road distance from the new home is known
        repository.saveLocation(WorkLocation(name = "Neu", latitude = 50.05, longitude = 8.0, isHome = true))
        record(office.id)
        assertEquals(listOf(14.5, 5.6), distances())
        repository.saveLocation(location("Office"), mapOf(oldHome to 15.0, location("Neu").id to 7.0))
        assertEquals(listOf(15.0, 7.0), distances())
        repository.saveLocation(location("Office"), mapOf(oldHome to null))
        assertEquals(listOf(11.1, 7.0), distances())

        // New locations get theirs at once, unused ones are deleted with it
        repository.saveLocation(WorkLocation(name = "Kunde"), mapOf(location("Neu").id to 30.0))
        assertEquals(30.0, repository.roadDistances.first().single { it.locationId != office.id }.km, 0.0)
        assertFalse(repository.deleteLocation(location("Kunde")))
        assertEquals(listOf(office.id), repository.roadDistances.first().map { it.locationId })
    }

    @Test
    fun `archived locations can be renamed without affecting active ones`() = runBlocking {
        val home = location("Home")
        repository.saveLocation(home.copy(tagUid = "AA:BB"))
        record(home.id)
        repository.saveLocation(WorkLocation(name = "Neu", isHome = true))
        val archived = repository.allLocations.first().single { it.id == home.id }
        // The name of an active one is allowed as well, but then it cannot be restored
        assertTrue(repository.saveLocation(archived.copy(name = "Office")))
        assertFalse(repository.restoreLocation(archived.copy(name = "Office")))
        assertTrue(repository.saveLocation(archived.copy(name = "Altbau")))
        assertEquals(setOf("Neu", "Office"), names().toSet())
        assertEquals("Neu", repository.getActiveLocations().single { it.isHome }.name)
        assertEquals("Altbau", repository.allLocations.first().single { it.id == sessions().single().locationId }.name)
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
        assertEquals(5.6, distances()[1]!!, 0.0)
        assertEquals(home.id, sessions()[1].homeId)

        // An entry from the time before moving can use the previous home
        sessions()[1].let { repository.updateSession(it, it.copy(homeId = old)) }
        assertEquals(11.1, distances()[1]!!, 0.0)
        sessions()[1].let { repository.updateSession(it, it.copy(homeId = home.id)) }
        assertEquals(5.6, distances()[1]!!, 0.0)
        repository.insertManualSession(
            WorkSession(date = "2026-05-01", startTimeMillis = 0, endTimeMillis = 1, locationId = location("Office").id, homeId = old)
        )
        assertEquals(11.1, distances()[2]!!, 0.0)

        // Editing it replaces nothing, restoring the old one does
        assertTrue(repository.saveLocation(home.copy(name = "Neue Wohnung")))
        assertEquals(home.id, repository.getActiveLocations().single { it.isHome }.id)
        assertTrue(repository.restoreLocation(repository.allLocations.first().single { it.id == old }))
        assertEquals(old, repository.getActiveLocations().single { it.isHome }.id)
    }
}
