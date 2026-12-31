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
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.data.repository.WorkRepository

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkPeriodRepositoryTest {

    private val db = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(),
        WorkDatabase::class.java
    ).build()
    private val repository = WorkRepository(db)

    @After
    fun tearDown() = db.close()

    private suspend fun periods() = repository.schedule.first().periods
    private suspend fun starts() = periods().map { it.validFrom to it.dailyTargetHours }

    @Test
    fun `periods are added, corrected and deleted without leaving a gap`() = runBlocking {
        repository.ensureDefaultLocationsAndProfile()
        repository.ensureDefaultLocationsAndProfile()
        assertEquals(listOf(null to 8.0), starts())
        assertFalse(repository.deletePeriod(periods().single()))

        assertTrue(repository.savePeriod(WorkPeriod(validFrom = "2026-07-01", dailyTargetHours = 6.0)))
        assertTrue(repository.savePeriod(WorkPeriod(validFrom = "2025-01-01", dailyTargetHours = 7.0)))
        assertFalse(repository.savePeriod(WorkPeriod(validFrom = "2025-01-01", dailyTargetHours = 1.0)))
        assertEquals(listOf(null to 8.0, "2025-01-01" to 7.0, "2026-07-01" to 6.0), starts())

        assertTrue(repository.savePeriod(periods()[1].copy(dailyTargetHours = 7.5)))
        assertTrue(repository.deletePeriod(periods()[0]))
        assertEquals(listOf(null to 7.5, "2026-07-01" to 6.0), starts())
        assertTrue(repository.deletePeriod(periods()[1]))
        assertEquals(listOf(null to 7.5), starts())
    }

    @Test
    fun `primary workplace is kept when archived and cleared when deleted`() = runBlocking {
        repository.ensureDefaultLocationsAndProfile()
        repository.saveLocation(WorkLocation(name = "Kunde"))
        val (_, office, customer) = repository.getActiveLocations()
        repository.insertManualSession(WorkSession(date = "2026-06-01", startTimeMillis = 0, endTimeMillis = 1, locationId = office.id))
        repository.savePeriod(periods().single().copy(primaryWorkplaceId = office.id))
        repository.savePeriod(WorkPeriod(validFrom = "2026-07-01", primaryWorkplaceId = customer.id))
        repository.deleteLocation(office)
        repository.deleteLocation(customer)
        assertEquals(listOf(office.id, null), periods().map { it.primaryWorkplaceId })
    }

    @Test
    fun `vacation adjustment is stored per year and removed with zero`() = runBlocking {
        repository.saveVacationAdjustment(2026, 2.0)
        repository.saveVacationAdjustment(2026, 1.5)
        repository.saveVacationAdjustment(2027, -1.0)
        assertEquals(mapOf(2026 to 1.5, 2027 to -1.0), repository.vacationAdjustments.first())
        repository.saveVacationAdjustment(2026, 0.0)
        assertEquals(mapOf(2027 to -1.0), repository.vacationAdjustments.first())
    }
}
