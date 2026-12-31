package net.no_12.stempler.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.BackupData
import net.no_12.stempler.data.model.RoadDistance
import net.no_12.stempler.data.model.UserProfile
import net.no_12.stempler.data.model.VacationAdjustment
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.data.model.WorkSession

/** Reads and replaces the whole content of the database. A new table must be added here and in [BackupData]. */
@Dao
abstract class BackupDao {
    @Transaction
    open suspend fun readAll() =
        BackupData(locations(), roadDistances(), sessions(), absences(), periods(), vacationAdjustments(), profile())

    /** Keeps all ids. Everything else refers to locations, so they are deleted last and inserted first. */
    @Transaction
    open suspend fun replaceAll(data: BackupData) {
        deleteSessions()
        deleteRoadDistances()
        deletePeriods()
        deleteAbsences()
        deleteVacationAdjustments()
        deleteProfile()
        deleteLocations()

        insertLocations(data.locations)
        insertRoadDistances(data.roadDistances)
        insertPeriods(data.periods)
        insertSessions(data.sessions)
        insertAbsences(data.absences)
        insertVacationAdjustments(data.vacationAdjustments)
        data.profile?.let { insertProfile(it) }
    }

    @Query("SELECT * FROM work_locations ORDER BY id") protected abstract suspend fun locations(): List<WorkLocation>
    @Query("SELECT * FROM road_distances ORDER BY homeId, locationId") protected abstract suspend fun roadDistances(): List<RoadDistance>
    @Query("SELECT * FROM work_sessions ORDER BY startTimeMillis") protected abstract suspend fun sessions(): List<WorkSession>
    @Query("SELECT * FROM absences ORDER BY startDate") protected abstract suspend fun absences(): List<Absence>
    @Query("SELECT * FROM work_periods ORDER BY validFrom") protected abstract suspend fun periods(): List<WorkPeriod>
    @Query("SELECT * FROM vacation_adjustments ORDER BY year") protected abstract suspend fun vacationAdjustments(): List<VacationAdjustment>
    @Query("SELECT * FROM user_profile WHERE id = 1") protected abstract suspend fun profile(): UserProfile?

    @Insert protected abstract suspend fun insertLocations(rows: List<WorkLocation>)
    @Insert protected abstract suspend fun insertRoadDistances(rows: List<RoadDistance>)
    @Insert protected abstract suspend fun insertSessions(rows: List<WorkSession>)
    @Insert protected abstract suspend fun insertAbsences(rows: List<Absence>)
    @Insert protected abstract suspend fun insertPeriods(rows: List<WorkPeriod>)
    @Insert protected abstract suspend fun insertVacationAdjustments(rows: List<VacationAdjustment>)
    @Insert protected abstract suspend fun insertProfile(row: UserProfile)

    @Query("DELETE FROM work_locations") protected abstract suspend fun deleteLocations()
    @Query("DELETE FROM road_distances") protected abstract suspend fun deleteRoadDistances()
    @Query("DELETE FROM work_sessions") protected abstract suspend fun deleteSessions()
    @Query("DELETE FROM absences") protected abstract suspend fun deleteAbsences()
    @Query("DELETE FROM work_periods") protected abstract suspend fun deletePeriods()
    @Query("DELETE FROM vacation_adjustments") protected abstract suspend fun deleteVacationAdjustments()
    @Query("DELETE FROM user_profile") protected abstract suspend fun deleteProfile()
}
