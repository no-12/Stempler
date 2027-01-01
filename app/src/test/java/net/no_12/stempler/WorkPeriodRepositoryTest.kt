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
import net.no_12.stempler.domain.AbsenceInput
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.data.local.WorkDatabase
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.VacationAdjustment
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
        assertTrue(repository.savePeriod(WorkPeriod(validFrom = "2025-01-01", dailyTargetHours = 7.0, isNewEmployer = true)))
        assertFalse(repository.savePeriod(WorkPeriod(validFrom = "2025-01-01", dailyTargetHours = 1.0)))
        assertEquals(listOf(null to 8.0, "2025-01-01" to 7.0, "2026-07-01" to 6.0), starts())

        assertTrue(repository.savePeriod(periods()[1].copy(dailyTargetHours = 7.5)))
        assertTrue(repository.deletePeriod(periods()[0]))
        assertEquals(listOf(null to 7.5, "2026-07-01" to 6.0), starts())
        assertFalse(periods().first().isNewEmployer)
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
    fun `corrections of the vacation are saved and deleted with their period`() = runBlocking {
        repository.ensureDefaultLocationsAndProfile()
        suspend fun stored() = repository.vacationAdjustments.first().toSet()
        val old = periods().single()
        repository.savePeriod(old, mapOf(2025 to 2.0, 2026 to 1.5))
        repository.savePeriod(WorkPeriod(validFrom = "2026-07-01"), mapOf(2026 to 3.0, 2027 to 0.0))
        val new = periods()[1]
        assertFalse(repository.savePeriod(WorkPeriod(validFrom = "2026-07-01"), mapOf(2026 to 9.0)))
        assertEquals(setOf(VacationAdjustment(old.id, 2025, 2.0), VacationAdjustment(old.id, 2026, 1.5), VacationAdjustment(new.id, 2026, 3.0)), stored())

        repository.savePeriod(old, mapOf(2026 to -1.0))
        repository.savePeriod(new.copy(name = "Neu"))
        assertEquals(setOf(VacationAdjustment(old.id, 2026, -1.0), VacationAdjustment(new.id, 2026, 3.0)), stored())
        repository.deletePeriod(new)
        assertEquals(setOf(VacationAdjustment(old.id, 2026, -1.0)), stored())
    }

    @Test
    fun `absences are added once for every work day and deleted together with sessions`() = runBlocking {
        repository.ensureDefaultLocationsAndProfile()
        val input = AbsenceInput("2026-06-05", "2026-06-09", AbsenceType.URLAUB, isHalfDay = false, notes = "")
        suspend fun absences() = repository.allAbsences.first()
        assertEquals(3, repository.addAbsences(input))
        assertEquals(1, repository.addAbsences(input.copy(to = "2026-06-10")))
        assertEquals(0, repository.addAbsences(input))
        assertEquals(listOf("2026-06-10", "2026-06-09", "2026-06-08", "2026-06-05"), absences().map { it.date })

        val place = repository.allLocations.first().first().id
        listOf("2026-06-01", "2026-06-02").forEach {
            repository.insertManualSession(WorkSession(date = it, startTimeMillis = 0, endTimeMillis = 1, locationId = place))
        }
        val session = repository.allSessions.first().first { it.date == "2026-06-01" }
        repository.deleteEntries(setOf(session.id), absences().take(2).map { it.id }.toSet())
        assertEquals(listOf("2026-06-08", "2026-06-05"), absences().map { it.date })
        assertEquals(listOf("2026-06-02"), repository.allSessions.first().map { it.date })
        repository.updateAbsence(absences().first().copy(type = AbsenceType.KRANKHEIT, notes = "Attest"))
        assertEquals(listOf(AbsenceType.KRANKHEIT to "Attest", AbsenceType.URLAUB to ""), absences().map { it.type to it.notes })
        repository.deleteEntries(emptySet(), setOf(absences().first().id))
        assertEquals(listOf("2026-06-05"), absences().map { it.date })
    }

    @Test
    fun `deleted entries are restored as they were unless something else took their place`() = runBlocking {
        repository.ensureDefaultLocationsAndProfile()
        val input = AbsenceInput("2026-06-05", "2026-06-05", AbsenceType.URLAUB, isHalfDay = false, notes = "")
        repository.addAbsences(input)
        val place = repository.allLocations.first().first().id
        repository.insertManualSession(WorkSession(date = "2026-06-01", startTimeMillis = 0, locationId = place, notes = "läuft"))
        val session = repository.allSessions.first().single()
        val absence = repository.allAbsences.first().single()
        suspend fun delete() = repository.deleteEntries(setOf(session.id), setOf(absence.id))

        val deleted = delete()
        assertTrue(repository.restoreEntries(deleted))
        assertEquals(listOf(session), repository.allSessions.first())
        assertEquals(listOf(absence), repository.allAbsences.first())
        assertFalse(repository.restoreEntries(deleted))

        delete()
        repository.addAbsences(input)
        assertFalse(repository.restoreEntries(deleted))
        assertEquals(emptyList<WorkSession>(), repository.allSessions.first())

        val onlySession = deleted.copy(absences = emptyList())
        repository.startWork(place)
        assertFalse(repository.restoreEntries(onlySession))
        repository.stopWork()
        assertFalse(repository.restoreEntries(deleted.copy(sessions = listOf(session.copy(locationId = 99)), absences = emptyList())))
        assertTrue(repository.restoreEntries(onlySession))
    }
}
