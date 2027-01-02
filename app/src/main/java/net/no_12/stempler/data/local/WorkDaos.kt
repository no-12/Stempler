package net.no_12.stempler.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.RoadDistance
import net.no_12.stempler.data.model.UserProfile
import net.no_12.stempler.data.model.VacationAdjustment
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.data.model.WorkSession

@Dao
interface WorkSessionDao {
    @Query("SELECT * FROM work_sessions ORDER BY startTimeMillis DESC")
    fun getAllSessions(): Flow<List<WorkSession>>

    @Query("SELECT * FROM work_sessions WHERE id = :id")
    suspend fun getSession(id: Long): WorkSession?

    @Query("SELECT * FROM work_sessions WHERE endTimeMillis IS NULL ORDER BY startTimeMillis DESC LIMIT 1")
    suspend fun getActiveSession(): WorkSession?

    @Query("SELECT * FROM work_sessions WHERE endTimeMillis IS NULL ORDER BY startTimeMillis DESC LIMIT 1")
    fun observeActiveSession(): Flow<WorkSession?>

    @Query("SELECT * FROM work_sessions WHERE startTimeMillis <= :time AND endTimeMillis > :time")
    suspend fun getSessionsAt(time: Long): List<WorkSession>

    @Query("SELECT * FROM work_sessions WHERE startTimeMillis >= :from AND startTimeMillis < :to AND endTimeMillis IS NOT NULL ORDER BY startTimeMillis")
    suspend fun getSessionsStartingIn(from: Long, to: Long): List<WorkSession>

    @Query("SELECT EXISTS(SELECT 1 FROM work_sessions WHERE locationId = :locationId OR homeId = :locationId)")
    suspend fun isLocationUsed(locationId: Long): Boolean

    @Query("SELECT locationId FROM work_sessions WHERE locationId IS NOT NULL UNION SELECT homeId FROM work_sessions WHERE homeId IS NOT NULL")
    fun observeUsedLocationIds(): Flow<List<Long>>

    @Query("UPDATE work_sessions SET homeId = :homeId WHERE homeId IS NULL AND locationId NOT IN (SELECT id FROM work_locations WHERE isHome = 1)")
    suspend fun fillUnknownHome(homeId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: WorkSession): Long

    @Update
    suspend fun updateSession(session: WorkSession)

    @Query("DELETE FROM work_sessions WHERE id = :id")
    suspend fun deleteSessionById(id: Long)
}

@Dao
interface AbsenceDao {
    @Query("SELECT * FROM absences ORDER BY date DESC, id")
    fun getAllAbsences(): Flow<List<Absence>>

    @Query("SELECT * FROM absences WHERE date BETWEEN :from AND :to")
    suspend fun getAbsences(from: String, to: String): List<Absence>

    @Query("SELECT * FROM absences WHERE id = :id")
    suspend fun getAbsence(id: Long): Absence?

    @Insert
    suspend fun insertAbsences(absences: List<Absence>)

    @Update
    suspend fun updateAbsence(absence: Absence)

    @Query("DELETE FROM absences WHERE id = :id")
    suspend fun deleteAbsenceById(id: Long)
}

@Dao
interface UserProfileDao {
    @Query("SELECT * FROM user_profile WHERE id = 1 LIMIT 1")
    fun observeProfile(): Flow<UserProfile?>

    @Query("SELECT * FROM user_profile WHERE id = 1 LIMIT 1")
    suspend fun getProfile(): UserProfile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateProfile(profile: UserProfile)
}

@Dao
interface WorkLocationDao {
    @Query("UPDATE work_locations SET isArchived = 1, tagUid = '' WHERE id = :id")
    suspend fun archive(id: Long)

    @Query("UPDATE work_locations SET isArchived = 0 WHERE id = :id")
    suspend fun restore(id: Long)

    @Query("SELECT * FROM work_locations ORDER BY id ASC")
    fun getAllLocations(): Flow<List<WorkLocation>>

    @Query("SELECT * FROM work_locations ORDER BY id ASC")
    suspend fun getAllLocationsList(): List<WorkLocation>

    @Upsert
    suspend fun saveLocation(location: WorkLocation): Long // the new id, -1 for an update

    @Delete
    suspend fun deleteLocation(location: WorkLocation)
}

@Dao
interface WorkPeriodDao {
    // NULL sorts first
    @Query("SELECT * FROM work_periods ORDER BY validFrom ASC")
    fun observePeriods(): Flow<List<WorkPeriod>>

    @Query("SELECT * FROM work_periods ORDER BY validFrom ASC")
    suspend fun getPeriods(): List<WorkPeriod>

    @Upsert
    suspend fun savePeriod(period: WorkPeriod): Long

    @Delete
    suspend fun deletePeriod(period: WorkPeriod)
}

@Dao
interface VacationAdjustmentDao {
    @Query("SELECT * FROM vacation_adjustments")
    fun observeAdjustments(): Flow<List<VacationAdjustment>>

    @Insert
    suspend fun insertAdjustments(adjustments: List<VacationAdjustment>)

    @Query("DELETE FROM vacation_adjustments WHERE periodId = :periodId")
    suspend fun deleteAdjustments(periodId: Long)
}

@Dao
interface RoadDistanceDao {
    @Query("SELECT * FROM road_distances")
    fun observeRoadDistances(): Flow<List<RoadDistance>>

    @Upsert
    suspend fun saveRoadDistance(distance: RoadDistance)

    @Query("DELETE FROM road_distances WHERE homeId = :homeId AND locationId = :locationId")
    suspend fun deleteRoadDistance(homeId: Long, locationId: Long)
}
