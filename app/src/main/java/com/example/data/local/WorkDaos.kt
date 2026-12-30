package com.example.data.local

import androidx.room.*
import com.example.data.model.Absence
import com.example.data.model.RoadDistance
import com.example.data.model.UserProfile
import com.example.data.model.VacationAdjustment
import com.example.data.model.WorkLocation
import com.example.data.model.WorkPeriod
import com.example.data.model.WorkSession
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkSessionDao {
    @Query("SELECT * FROM work_sessions ORDER BY startTimeMillis DESC")
    fun getAllSessions(): Flow<List<WorkSession>>

    @Query("SELECT * FROM work_sessions WHERE date = :date ORDER BY startTimeMillis ASC")
    fun getSessionsForDate(date: String): Flow<List<WorkSession>>

    @Query("SELECT * FROM work_sessions WHERE id = :id")
    suspend fun getSession(id: Long): WorkSession?

    @Query("SELECT * FROM work_sessions WHERE endTimeMillis IS NULL ORDER BY startTimeMillis DESC LIMIT 1")
    suspend fun getActiveSession(): WorkSession?

    @Query("SELECT * FROM work_sessions WHERE endTimeMillis IS NULL ORDER BY startTimeMillis DESC LIMIT 1")
    fun observeActiveSession(): Flow<WorkSession?>

    @Query("SELECT * FROM work_sessions WHERE date LIKE :monthPrefix || '%' ORDER BY date ASC, startTimeMillis ASC")
    fun getSessionsForMonth(monthPrefix: String): Flow<List<WorkSession>>

    @Query("SELECT * FROM work_sessions WHERE date LIKE :yearPrefix || '%' ORDER BY date ASC, startTimeMillis ASC")
    fun getSessionsForYear(yearPrefix: String): Flow<List<WorkSession>>

    @Query("SELECT EXISTS(SELECT 1 FROM work_sessions WHERE locationId = :locationId OR homeId = :locationId)")
    suspend fun isLocationUsed(locationId: Long): Boolean

    /** For sessions that were recorded before there was a home. */
    @Query("UPDATE work_sessions SET homeId = :homeId WHERE homeId IS NULL AND locationId NOT IN (SELECT id FROM work_locations WHERE isHome = 1)")
    suspend fun fillUnknownHome(homeId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: WorkSession): Long

    @Update
    suspend fun updateSession(session: WorkSession)

    @Delete
    suspend fun deleteSession(session: WorkSession)

    @Query("DELETE FROM work_sessions WHERE id = :id")
    suspend fun deleteSessionById(id: Long)
}

@Dao
interface AbsenceDao {
    @Query("SELECT * FROM absences ORDER BY startDate DESC")
    fun getAllAbsences(): Flow<List<Absence>>

    @Query("SELECT * FROM absences WHERE startDate LIKE :yearPrefix || '%' OR endDate LIKE :yearPrefix || '%'")
    fun getAbsencesForYear(yearPrefix: String): Flow<List<Absence>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAbsence(absence: Absence): Long

    @Update
    suspend fun updateAbsence(absence: Absence)

    @Delete
    suspend fun deleteAbsence(absence: Absence)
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
    /** The tag is removed because it must not stamp any more and can be used for another location. */
    @Query("UPDATE work_locations SET isArchived = 1, tagUid = '' WHERE id = :id")
    suspend fun archive(id: Long)

    @Query("UPDATE work_locations SET isArchived = 0 WHERE id = :id")
    suspend fun restore(id: Long)

    @Query("SELECT * FROM work_locations ORDER BY id ASC")
    fun getAllLocations(): Flow<List<WorkLocation>>

    @Query("SELECT * FROM work_locations ORDER BY id ASC")
    suspend fun getAllLocationsList(): List<WorkLocation>

    @Query("SELECT * FROM work_locations WHERE id = :id LIMIT 1")
    suspend fun getLocationById(id: Long): WorkLocation?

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
    suspend fun savePeriod(period: WorkPeriod)

    @Delete
    suspend fun deletePeriod(period: WorkPeriod)
}

@Dao
interface VacationAdjustmentDao {
    @Query("SELECT * FROM vacation_adjustments")
    fun observeAdjustments(): Flow<List<VacationAdjustment>>

    @Upsert
    suspend fun saveAdjustment(adjustment: VacationAdjustment)

    @Query("DELETE FROM vacation_adjustments WHERE year = :year")
    suspend fun deleteAdjustment(year: Int)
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
