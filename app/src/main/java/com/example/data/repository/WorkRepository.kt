package com.example.data.repository

import com.example.data.local.AbsenceDao
import com.example.data.local.UserProfileDao
import com.example.data.local.WorkLocationDao
import com.example.data.local.WorkSessionDao
import com.example.data.model.Absence
import com.example.data.model.UserProfile
import com.example.data.model.WorkLocation
import com.example.data.model.WorkSession
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class WorkRepository(
    private val sessionDao: WorkSessionDao,
    private val absenceDao: AbsenceDao,
    private val profileDao: UserProfileDao,
    private val locationDao: WorkLocationDao
) {
    val allSessions: Flow<List<WorkSession>> = sessionDao.getAllSessions()
    val activeSession: Flow<WorkSession?> = sessionDao.observeActiveSession()
    val profile: Flow<UserProfile?> = profileDao.observeProfile()
    val allAbsences: Flow<List<Absence>> = absenceDao.getAllAbsences()
    val allLocations: Flow<List<WorkLocation>> = locationDao.getAllLocations()

    suspend fun ensureDefaultLocationsAndProfile(): UserProfile {
        // Ensure default profile
        val prof = profileDao.getProfile() ?: run {
            val defaultProfile = UserProfile()
            profileDao.insertOrUpdateProfile(defaultProfile)
            defaultProfile
        }

        // Ensure default locations (Home and Office) as requested
        val existingLocations = locationDao.getAllLocationsList()
        if (existingLocations.isEmpty()) {
            locationDao.insertLocation(WorkLocation(name = "Home"))
            locationDao.insertLocation(WorkLocation(name = "Office"))
        }

        return prof
    }

    fun getSessionsForMonth(monthPrefix: String): Flow<List<WorkSession>> =
        sessionDao.getSessionsForMonth(monthPrefix)

    fun getSessionsForYear(yearPrefix: String): Flow<List<WorkSession>> =
        sessionDao.getSessionsForYear(yearPrefix)

    suspend fun getProfileDirect(): UserProfile =
        ensureDefaultLocationsAndProfile()

    suspend fun saveProfile(profile: UserProfile) {
        profileDao.insertOrUpdateProfile(profile)
    }

    suspend fun getActiveSessionDirect(): WorkSession? = sessionDao.getActiveSession()

    suspend fun getAllLocationsDirect(): List<WorkLocation> {
        val list = locationDao.getAllLocationsList()
        if (list.isEmpty()) {
            ensureDefaultLocationsAndProfile()
            return locationDao.getAllLocationsList()
        }
        return list
    }

    suspend fun insertLocation(name: String, lat: Double? = null, lng: Double? = null): Long {
        return locationDao.insertLocation(
            WorkLocation(name = name, latitude = lat, longitude = lng)
        )
    }

    suspend fun updateLocation(location: WorkLocation) {
        locationDao.updateLocation(location)
    }

    suspend fun deleteLocation(location: WorkLocation) {
        locationDao.deleteLocation(location)
    }

    suspend fun startWork(workplace: String, tagUid: String? = null, transportation: String? = null): WorkSession {
        val now = System.currentTimeMillis()
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val dateStr = dateFormat.format(Date(now))

        val session = WorkSession(
            date = dateStr,
            startTimeMillis = now,
            endTimeMillis = null,
            pauseDurationMinutes = 0,
            currentPauseStartMillis = null,
            workplace = workplace,
            transportation = transportation,
            notes = "",
            triggeredByTagUid = tagUid
        )
        val id = sessionDao.insertSession(session)
        return session.copy(id = id)
    }

    suspend fun pauseWork(session: WorkSession) {
        if (session.currentPauseStartMillis != null) return
        val now = System.currentTimeMillis()
        val updated = session.copy(currentPauseStartMillis = now)
        sessionDao.updateSession(updated)
    }

    suspend fun resumeWork(session: WorkSession) {
        val pauseStart = session.currentPauseStartMillis ?: return
        val now = System.currentTimeMillis()
        val additionalMinutes = ((now - pauseStart) / 60000L).toInt().coerceAtLeast(0)
        val updated = session.copy(
            currentPauseStartMillis = null,
            pauseDurationMinutes = session.pauseDurationMinutes + additionalMinutes
        )
        sessionDao.updateSession(updated)
    }

    suspend fun stopWork(session: WorkSession, notes: String? = null) {
        val now = System.currentTimeMillis()
        var totalPause = session.pauseDurationMinutes
        if (session.currentPauseStartMillis != null) {
            val additionalMinutes = ((now - session.currentPauseStartMillis) / 60000L).toInt().coerceAtLeast(0)
            totalPause += additionalMinutes
        }
        val updated = session.copy(
            endTimeMillis = now,
            currentPauseStartMillis = null,
            pauseDurationMinutes = totalPause,
            notes = notes ?: session.notes
        )
        sessionDao.updateSession(updated)
    }

    suspend fun insertManualSession(session: WorkSession): Long =
        sessionDao.insertSession(session)

    suspend fun updateSession(session: WorkSession) =
        sessionDao.updateSession(session)

    suspend fun deleteSession(id: Long) =
        sessionDao.deleteSessionById(id)

    suspend fun insertAbsence(absence: Absence): Long =
        absenceDao.insertAbsence(absence)

    suspend fun updateAbsence(absence: Absence) =
        absenceDao.updateAbsence(absence)

    suspend fun deleteAbsence(absence: Absence) =
        absenceDao.deleteAbsence(absence)
}
