package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.WorkDatabase
import com.example.data.model.Absence
import com.example.data.model.UserProfile
import com.example.data.model.VacationAdjustment
import com.example.data.model.WorkLocation
import com.example.data.model.WorkPeriod
import com.example.data.model.WorkSession
import com.example.data.model.findByTag
import com.example.data.model.normalizeTagUid
import com.example.data.model.registeredTags
import com.example.util.TimeUtils
import com.example.util.WorkBalance
import com.example.util.WorkSchedule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map

/** Outcome of an RFID / NFC tag scan. */
sealed interface TagScanResult {
    data class Started(val session: WorkSession, val isPlaceFixedByTag: Boolean) : TagScanResult
    data object Resumed : TagScanResult
    data object Stopped : TagScanResult
    data object UnknownTag : TagScanResult
}

class WorkRepository(private val db: WorkDatabase) {
    private val sessionDao = db.workSessionDao()
    private val absenceDao = db.absenceDao()
    private val profileDao = db.userProfileDao()
    private val locationDao = db.workLocationDao()
    private val periodDao = db.workPeriodDao()
    private val adjustmentDao = db.vacationAdjustmentDao()

    val allSessions: Flow<List<WorkSession>> = sessionDao.getAllSessions()
    val activeSession: Flow<WorkSession?> = sessionDao.observeActiveSession()
    val profile: Flow<UserProfile?> = profileDao.observeProfile()
    val allAbsences: Flow<List<Absence>> = absenceDao.getAllAbsences()
    val allLocations: Flow<List<WorkLocation>> = locationDao.getAllLocations()

    val schedule: Flow<WorkSchedule> = periodDao.observePeriods().filter { it.isNotEmpty() }.map { WorkSchedule(it) }

    /** Year to days. */
    val vacationAdjustments: Flow<Map<Int, Double>> =
        adjustmentDao.observeAdjustments().map { list -> list.associate { it.year to it.days } }

    /** Emits only once the stored profile exists. */
    val hasRegisteredTag: Flow<Boolean> = combine(profile.filterNotNull(), allLocations) { profile, locations ->
        registeredTags(profile, locations).isNotEmpty()
    }.distinctUntilChanged()

    suspend fun ensureDefaultLocationsAndProfile(): UserProfile = db.withTransaction {
        // Ensure default profile
        val prof = profileDao.getProfile() ?: run {
            val defaultProfile = UserProfile()
            profileDao.insertOrUpdateProfile(defaultProfile)
            defaultProfile
        }

        if (periodDao.getPeriods().isEmpty()) periodDao.savePeriod(WorkPeriod())

        // Ensure default locations (Home and Office) as requested
        val existingLocations = locationDao.getAllLocationsList()
        if (existingLocations.isEmpty()) {
            locationDao.insertLocation(WorkLocation(name = "Home", isHome = true))
            locationDao.insertLocation(WorkLocation(name = "Office"))
        }

        prof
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

    /** Returns false if another period already starts on the same day. */
    suspend fun savePeriod(period: WorkPeriod): Boolean = db.withTransaction {
        if (periodDao.getPeriods().any { it.id != period.id && it.validFrom == period.validFrom }) {
            return@withTransaction false
        }
        periodDao.savePeriod(period)
        true
    }

    /**
     * The days of a deleted period fall to the one before. The first one has none before, so the
     * next one takes over its start. The last remaining period cannot be deleted.
     */
    suspend fun deletePeriod(period: WorkPeriod): Boolean = db.withTransaction {
        val periods = periodDao.getPeriods()
        val index = periods.indexOfFirst { it.id == period.id }
        if (index < 0 || periods.size == 1) return@withTransaction false
        periodDao.deletePeriod(periods[index])
        if (index == 0) periodDao.savePeriod(periods[1].copy(validFrom = periods[0].validFrom))
        true
    }

    suspend fun saveVacationAdjustment(year: Int, days: Double) {
        if (days == 0.0) adjustmentDao.deleteAdjustment(year)
        else adjustmentDao.saveAdjustment(VacationAdjustment(year, days))
    }

    suspend fun getAllLocationsDirect(): List<WorkLocation> {
        val list = locationDao.getAllLocationsList()
        if (list.isEmpty()) {
            ensureDefaultLocationsAndProfile()
            return locationDao.getAllLocationsList()
        }
        return list
    }

    suspend fun insertLocation(name: String, lat: Double?, lng: Double?, isHome: Boolean): Long {
        return locationDao.insertLocation(
            WorkLocation(name = name, latitude = lat, longitude = lng, isHome = isHome)
        )
    }

    suspend fun updateCoordinates(locationId: Long, latitude: Double, longitude: Double) {
        locationDao.updateCoordinates(locationId, latitude, longitude)
    }

    /**
     * Assigns the tag to the location. A tag stands for one location only, so it is taken away
     * from any other one, which is returned.
     */
    suspend fun assignTag(locationId: Long, tagUid: String): WorkLocation? = db.withTransaction {
        val previous = locationDao.getAllLocationsList().filter { it.id != locationId }.findByTag(tagUid)
        previous?.let { locationDao.updateTag(it.id, "") }
        locationDao.updateTag(locationId, tagUid)
        previous
    }

    suspend fun removeTag(locationId: Long) {
        locationDao.updateTag(locationId, "")
    }

    suspend fun deleteLocation(location: WorkLocation) {
        locationDao.deleteLocation(location)
    }

    /** Starts a session, or returns null if one is already running. */
    suspend fun startWork(
        workplace: String,
        tagUid: String? = null,
        transportation: String? = null
    ): WorkSession? = db.withTransaction {
        if (sessionDao.getActiveSession() != null) return@withTransaction null

        val now = System.currentTimeMillis()

        val session = WorkSession(
            date = WorkBalance.today(),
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
        session.copy(id = id)
    }

    suspend fun isRegisteredTag(tagUid: String): Boolean =
        isRegistered(tagUid, getProfileDirect(), getAllLocationsDirect())

    private fun isRegistered(tagUid: String, profile: UserProfile, locations: List<WorkLocation>): Boolean =
        registeredTags(profile, locations).any { normalizeTagUid(it) == normalizeTagUid(tagUid) }

    /**
     * Clocks in, ends the pause or clocks out, depending on the state stored in the database.
     * The tag of a location also decides the workplace, but only when clocking in.
     * Must not rely on cached UI state: a scan can cold-start the app before any state is loaded.
     */
    suspend fun handleTagScan(
        tagUid: String,
        suggestWorkplace: (List<WorkLocation>) -> String
    ): TagScanResult = db.withTransaction {
        val profile = getProfileDirect()
        val locations = getAllLocationsDirect()
        if (!isRegistered(tagUid, profile, locations)) return@withTransaction TagScanResult.UnknownTag
        val tagLocation = locations.findByTag(tagUid)

        val active = sessionDao.getActiveSession()
        when {
            active == null -> {
                val place = tagLocation?.name ?: suggestWorkplace(locations)
                val transport = if (TimeUtils.isHomeWorkplace(place, locations)) null else profile.defaultTransportation
                TagScanResult.Started(
                    checkNotNull(startWork(place, tagUid, transport)),
                    isPlaceFixedByTag = tagLocation != null
                )
            }
            active.currentPauseStartMillis != null -> {
                resumeWork(active)
                TagScanResult.Resumed
            }
            else -> {
                stopWork(active)
                TagScanResult.Stopped
            }
        }
    }

    /**
     * Corrects the workplace of a session that was started before the position was known.
     * Does nothing if the session ended or its workplace was changed in the meantime.
     */
    suspend fun correctWorkplace(started: WorkSession, workplace: String): Boolean = db.withTransaction {
        val active = sessionDao.getActiveSession()
        if (active?.id != started.id || active.workplace != started.workplace || active.workplace == workplace) {
            return@withTransaction false
        }
        val isHome = TimeUtils.isHomeWorkplace(workplace, getAllLocationsDirect())
        val transport = if (isHome) null else active.transportation ?: getProfileDirect().defaultTransportation
        sessionDao.updateSession(active.copy(workplace = workplace, transportation = transport))
        true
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
