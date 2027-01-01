package net.no_12.stempler

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import net.no_12.stempler.data.local.WorkDatabase
import net.no_12.stempler.data.model.CommuteDistance
import net.no_12.stempler.data.model.RoadDistance
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.data.model.commuteDistance
import net.no_12.stempler.data.repository.DeletedLocation
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    private val repository = testRepository(db)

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
    fun `the home and the last location cannot be deleted`() = runBlocking {
        val home = location("Zuhause")
        assertEquals(DeletedLocation.KEPT_AS_HOME, repository.deleteLocation(home))
        assertEquals(DeletedLocation.REMOVED, repository.deleteLocation(location("Büro")))
        assertEquals(listOf("Zuhause"), names())

        repository.saveLocation(WorkLocation(name = "Kunde"))
        db.workLocationDao().archive(home.id)
        assertEquals(DeletedLocation.KEPT_AS_LAST, repository.deleteLocation(location("Kunde")))
        assertEquals(listOf("Kunde"), names())
    }

    @Test
    fun `used locations are archived and unused ones deleted`() = runBlocking {
        val office = location("Büro")
        repository.saveLocation(office.copy(tagUid = "AA:BB"))
        record(office.id)
        repository.saveLocation(WorkLocation(name = "Kunde"))
        assertEquals(DeletedLocation.REMOVED, repository.deleteLocation(location("Kunde")))
        assertEquals(DeletedLocation.ARCHIVED, repository.deleteLocation(office))
        assertEquals(listOf("Zuhause"), names())
        assertFalse(repository.isRegisteredTag("AA:BB"))
        assertEquals(listOf("Zuhause", "Büro"), repository.allLocations.first().map { it.name })
        assertEquals(office.id, sessions().single().locationId)

        assertTrue(repository.saveLocation(WorkLocation(name = "büro")))
        assertFalse(repository.restoreLocation(office))
        assertFalse(repository.saveLocation(location("Zuhause").copy(name = "Büro")))
        assertTrue(repository.saveLocation(location("büro").copy(name = "Neubau")))
        assertTrue(repository.restoreLocation(office))
        assertEquals(setOf("Zuhause", "Neubau", "Büro"), names().toSet())
    }

    private suspend fun distances() =
        sessions().map { s -> repository.allLocations.first().commuteDistance(s, repository.roadDistances.first())?.let { Math.round(it.km * 10) / 10.0 } }

    @Test
    fun `distance follows the locations of the session`() = runBlocking {
        val home = location("Zuhause").id
        val office = location("Büro").id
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
        val oldHome = location("Zuhause").id
        val office = location("Büro")
        move(oldHome, 50.0)
        move(office.id, 50.1)
        record(office.id)
        repository.saveLocation(location("Büro"), mapOf(oldHome to 14.5))
        assertEquals(listOf(14.5), distances())

        repository.saveLocation(WorkLocation(name = "Neu", latitude = 50.05, longitude = 8.0, isHome = true))
        record(office.id)
        assertEquals(listOf(14.5, 5.6), distances())
        repository.saveLocation(location("Büro"), mapOf(oldHome to 15.0, location("Neu").id to 7.0))
        assertEquals(listOf(15.0, 7.0), distances())
        repository.saveLocation(location("Büro"), mapOf(oldHome to null))
        assertEquals(listOf(11.1, 7.0), distances())

        repository.saveLocation(WorkLocation(name = "Kunde"), mapOf(location("Neu").id to 30.0))
        assertEquals(30.0, repository.roadDistances.first().single { it.locationId != office.id }.km, 0.0)
        assertEquals(DeletedLocation.REMOVED, repository.deleteLocation(location("Kunde")))
        assertEquals(listOf(office.id), repository.roadDistances.first().map { it.locationId })
    }

    @Test
    fun `archived locations can be renamed without affecting active ones`() = runBlocking {
        val home = location("Zuhause")
        repository.saveLocation(home.copy(tagUid = "AA:BB"))
        record(home.id)
        repository.saveLocation(WorkLocation(name = "Neu", isHome = true))
        val archived = repository.allLocations.first().single { it.id == home.id }
        assertTrue(repository.saveLocation(archived.copy(name = "Büro")))
        assertFalse(repository.restoreLocation(archived.copy(name = "Büro")))
        assertTrue(repository.saveLocation(archived.copy(name = "Altbau")))
        assertEquals(setOf("Neu", "Büro"), names().toSet())
        assertEquals("Neu", repository.getActiveLocations().single { it.isHome }.name)
        assertEquals("Altbau", repository.allLocations.first().single { it.id == sessions().single().locationId }.name)
    }

    @Test
    fun `there is only one home`() = runBlocking {
        val old = location("Zuhause").id
        move(old, 50.0)
        move(location("Büro").id, 50.1)
        record(old)
        assertFalse(repository.saveLocation(WorkLocation(name = "Büro", isHome = true)))
        assertTrue(repository.saveLocation(WorkLocation(name = "Zuhause", latitude = 50.05, longitude = 8.0, isHome = true)))
        val home = repository.getActiveLocations().single { it.isHome }
        assertTrue(home.id != old)
        assertEquals(old, sessions().single().locationId)
        record(location("Büro").id)
        assertEquals(5.6, distances()[1]!!, 0.0)
        assertEquals(home.id, sessions()[1].homeId)

        sessions()[1].let { repository.updateSession(it, it.copy(homeId = old)) }
        assertEquals(11.1, distances()[1]!!, 0.0)
        sessions()[1].let { repository.updateSession(it, it.copy(homeId = home.id)) }
        assertEquals(5.6, distances()[1]!!, 0.0)
        repository.insertManualSession(
            WorkSession(date = "2026-05-01", startTimeMillis = 0, endTimeMillis = 1, locationId = location("Büro").id, homeId = old)
        )
        assertEquals(11.1, distances()[2]!!, 0.0)

        assertTrue(repository.saveLocation(home.copy(name = "Neue Wohnung")))
        assertEquals(home.id, repository.getActiveLocations().single { it.isHome }.id)
        assertTrue(repository.restoreLocation(repository.allLocations.first().single { it.id == old }))
        assertEquals(old, repository.getActiveLocations().single { it.isHome }.id)
    }
}

private fun List<WorkLocation>.commuteDistance(session: WorkSession, roads: List<RoadDistance>): CommuteDistance? {
    val location = firstOrNull { it.id == session.locationId }?.takeIf { !it.isHome } ?: return null
    return firstOrNull { it.id == session.homeId }?.let { location.commuteDistance(it, roads) }
}
