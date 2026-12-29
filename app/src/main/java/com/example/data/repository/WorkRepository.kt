package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.WorkDatabase
import com.example.data.model.Absence
import com.example.data.model.UserProfile
import com.example.data.model.VacationAdjustment
import com.example.data.model.WorkLocation
import com.example.data.model.WorkPeriod
import com.example.data.model.WorkSession
import com.example.data.model.currentHome
import com.example.data.model.distanceKmTo
import com.example.data.model.findByTag
import com.example.data.model.normalizeTagUid
import com.example.data.model.registeredTags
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
    data class Started(val session: WorkSession, val location: WorkLocation, val isPlaceFixedByTag: Boolean) : TagScanResult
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

    /** Including archived ones, which recorded sessions may still refer to. */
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
        if (locationDao.getAllLocationsList().none { !it.isArchived }) {
            locationDao.saveLocation(WorkLocation(name = "Home", isHome = true))
            locationDao.saveLocation(WorkLocation(name = "Office"))
        }

        prof
    }

    fun getSessionsForMonth(monthPrefix: String): Flow<List<WorkSession>> =
        sessionDao.getSessionsForMonth(monthPrefix)

    fun getSessionsForYear(yearPrefix: String): Flow<List<WorkSession>> =
        sessionDao.getSessionsForYear(yearPrefix)

    suspend fun getProfileDirect(): UserProfile =
        ensureDefaultLocationsAndProfile()

    suspend fun updateProfile(change: (UserProfile) -> UserProfile) = db.withTransaction {
        saveProfile(change(getProfileDirect()))
    }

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

    /** All locations that can be selected, never empty. */
    suspend fun getActiveLocations(): List<WorkLocation> {
        ensureDefaultLocationsAndProfile()
        return locationDao.getAllLocationsList().filter { !it.isArchived }
    }

    /**
     * Names are unique among the active locations. There is only one home, so the previous one
     * does not count if [location] replaces it.
     */
    private suspend fun isNameFree(location: WorkLocation): Boolean = getActiveLocations().none {
        it.id != location.id && !(location.isHome && it.isHome) && it.name.equals(location.name, ignoreCase = true)
    }

    /** Archives the previous home if [location] is the new one. Archived, it stays the home of old sessions. */
    private suspend fun replaceHome(location: WorkLocation) {
        if (!location.isHome) return
        getActiveLocations().filter { it.isHome && it.id != location.id }.forEach { locationDao.archive(it.id) }
    }

    /**
     * Creates (id 0) or updates a location. Returns false if another one already has this name.
     * A new home replaces the previous one.
     * A tag stands for one location only, so it is taken away from any other one.
     * Recorded distances stay as they are, so that they are still right after moving.
     */
    suspend fun saveLocation(location: WorkLocation): Boolean = db.withTransaction {
        if (!isNameFree(location)) return@withTransaction false
        replaceHome(location)
        locationDao.getAllLocationsList().filter { it.id != location.id }.findByTag(location.tagUid)
            ?.let { locationDao.saveLocation(it.copy(tagUid = "")) }
        locationDao.saveLocation(location)
        fillUnknownDistances()
        true
    }

    /** Returns false if another location took over the name in the meantime. A home replaces the current one. */
    suspend fun restoreLocation(location: WorkLocation): Boolean = db.withTransaction {
        if (!isNameFree(location)) return@withTransaction false
        replaceHome(location)
        locationDao.restore(location.id)
        true
    }

    private suspend fun fillUnknownDistances() {
        val (homes, others) = locationDao.getAllLocationsList().partition { it.isHome }
        homes.currentHome()?.let { sessionDao.fillUnknownHome(it.id) }
        others.forEach { location ->
            homes.forEach { home ->
                location.distanceKmTo(home)?.let { sessionDao.fillUnknownDistance(location.id, home.id, it) }
            }
        }
    }

    /** Calculates the distance to the home of the session, or to the current one if it has none yet. */
    private suspend fun WorkSession.withDistance(): WorkSession {
        val locations = locationDao.getAllLocationsList()
        val location = locations.first { it.id == locationId }
        if (location.isHome) return copy(homeId = null, distanceKm = null)
        val home = locations.firstOrNull { it.id == homeId } ?: locations.currentHome()
        return copy(homeId = home?.id, distanceKm = home?.let { location.distanceKmTo(it) })
    }

    /** Deletes the location, or archives it if sessions refer to it. Returns whether it was archived. */
    suspend fun deleteLocation(location: WorkLocation): Boolean = db.withTransaction {
        val isUsed = sessionDao.isLocationUsed(location.id)
        if (isUsed) locationDao.archive(location.id) else locationDao.deleteLocation(location)
        isUsed
    }

    /** Starts a session, or returns null if one is already running. */
    suspend fun startWork(
        locationId: Long,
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
            locationId = locationId,
            transportation = transportation,
            notes = "",
            triggeredByTagUid = tagUid
        ).withDistance()
        val id = sessionDao.insertSession(session)
        session.copy(id = id)
    }

    suspend fun isRegisteredTag(tagUid: String): Boolean =
        isRegistered(tagUid, getProfileDirect(), getActiveLocations())

    private fun isRegistered(tagUid: String, profile: UserProfile, locations: List<WorkLocation>): Boolean =
        registeredTags(profile, locations).any { normalizeTagUid(it) == normalizeTagUid(tagUid) }

    /**
     * Clocks in, ends the pause or clocks out, depending on the state stored in the database.
     * The tag of a location also decides the location, but only when clocking in.
     * Must not rely on cached UI state: a scan can cold-start the app before any state is loaded.
     */
    suspend fun handleTagScan(
        tagUid: String,
        suggestLocation: (List<WorkLocation>) -> WorkLocation
    ): TagScanResult = db.withTransaction {
        val profile = getProfileDirect()
        val locations = getActiveLocations()
        if (!isRegistered(tagUid, profile, locations)) return@withTransaction TagScanResult.UnknownTag
        val tagLocation = locations.findByTag(tagUid)

        val active = sessionDao.getActiveSession()
        when {
            active == null -> {
                val place = tagLocation ?: suggestLocation(locations)
                val transport = if (place.isHome) null else profile.defaultTransportation
                TagScanResult.Started(
                    checkNotNull(startWork(place.id, tagUid, transport)),
                    location = place,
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
     * Corrects the location of a session that was started before the position was known.
     * Does nothing if the session ended or its location was changed in the meantime.
     */
    suspend fun correctLocation(started: WorkSession, location: WorkLocation): Boolean = db.withTransaction {
        val active = sessionDao.getActiveSession()
        if (active?.id != started.id || active.locationId != started.locationId || active.locationId == location.id) {
            return@withTransaction false
        }
        val transport = if (location.isHome) null else active.transportation ?: getProfileDirect().defaultTransportation
        sessionDao.updateSession(active.copy(locationId = location.id, transportation = transport).withDistance())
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
        sessionDao.insertSession(session.withDistance())

    suspend fun updateSession(session: WorkSession) = db.withTransaction {
        val old = sessionDao.getSession(session.id)
        val hasMoved = old?.locationId != session.locationId || old.homeId != session.homeId
        sessionDao.updateSession(if (hasMoved) session.withDistance() else session)
    }

    suspend fun deleteSession(id: Long) =
        sessionDao.deleteSessionById(id)

    suspend fun insertAbsence(absence: Absence): Long =
        absenceDao.insertAbsence(absence)

    suspend fun updateAbsence(absence: Absence) =
        absenceDao.updateAbsence(absence)

    suspend fun deleteAbsence(absence: Absence) =
        absenceDao.deleteAbsence(absence)
}
