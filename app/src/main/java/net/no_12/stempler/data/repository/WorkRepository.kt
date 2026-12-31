package net.no_12.stempler.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.data.local.WorkDatabase
import net.no_12.stempler.data.backup.SqlDump
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.BackupData
import net.no_12.stempler.data.model.RoadDistance
import net.no_12.stempler.data.model.UserProfile
import net.no_12.stempler.data.model.VacationAdjustment
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.data.model.currentHome
import net.no_12.stempler.data.model.findByTag
import net.no_12.stempler.data.model.normalizeTagUid
import net.no_12.stempler.data.model.registeredTags
import net.no_12.stempler.domain.AbsenceInput
import net.no_12.stempler.domain.VacationAccounts
import net.no_12.stempler.domain.WorkSchedule
import net.no_12.stempler.domain.movedMessage
import net.no_12.stempler.domain.shortenedMessage
import net.no_12.stempler.domain.shortenedTo
import net.no_12.stempler.domain.startingAt
import net.no_12.stempler.domain.startsWithin
import net.no_12.stempler.util.Dates

/** @property shortened entries as they were before, which covered the time of clocking in and now end there */
data class StartedWork(val session: WorkSession, val shortened: List<WorkSession>)

/** One line for each shortened entry, to add to the message about clocking in. */
fun StartedWork.shortenedMessages(): String =
    shortened.joinToString("") { "\n" + shortenedMessage(it, session.startTimeMillis) }

/** Tells the user that they clocked in at [location]. */
fun StartedWork.messageAt(location: WorkLocation, transportation: Transport? = session.transportation): String =
    "Eingestempelt: ${location.nameWith(transportation)}" + shortenedMessages()

/**
 * A session [before] and [after] clocking out.
 *
 * @property moved entries as they were before, which covered some of the same time and now start afterwards
 */
data class StoppedWork(val before: WorkSession, val after: WorkSession, val moved: List<WorkSession>) {
    val end: Long get() = checkNotNull(after.endTimeMillis)
}

/** One line for each moved entry, to add to the message about clocking out. */
fun StoppedWork.movedMessages(): String = moved.joinToString("") { "\n" + movedMessage(it, end) }

/** What was deleted, to be able to restore it. */
data class DeletedEntries(val sessions: List<WorkSession>, val absences: List<Absence>)

/** Outcome of an NFC tag scan. */
sealed interface TagScanResult {
    /**
     * @property location the one the tag stands for, null if the position has to decide
     * @property forgotten the previous session, which was ended first because clocking out was forgotten
     */
    data class Started(
        val work: StartedWork,
        val location: WorkLocation?,
        val forgotten: WorkSession?
    ) : TagScanResult
    data object Resumed : TagScanResult
    data class Stopped(val work: StoppedWork) : TagScanResult
    data object UnknownTag : TagScanResult
}

class WorkRepository(private val db: WorkDatabase) {
    private val sessionDao = db.workSessionDao()
    private val absenceDao = db.absenceDao()
    private val profileDao = db.userProfileDao()
    private val locationDao = db.workLocationDao()
    private val periodDao = db.workPeriodDao()
    private val adjustmentDao = db.vacationAdjustmentDao()
    private val roadDistanceDao = db.roadDistanceDao()

    val allSessions: Flow<List<WorkSession>> = sessionDao.getAllSessions()
    val activeSession: Flow<WorkSession?> = sessionDao.observeActiveSession()
    /** Emits only once the stored profile exists. */
    val profile: Flow<UserProfile> = profileDao.observeProfile().filterNotNull()
    val allAbsences: Flow<List<Absence>> = absenceDao.getAllAbsences()

    /** Including archived ones, which recorded sessions may still refer to. */
    val allLocations: Flow<List<WorkLocation>> = locationDao.getAllLocations()

    val roadDistances: Flow<List<RoadDistance>> = roadDistanceDao.observeRoadDistances()

    val schedule: Flow<WorkSchedule> = periodDao.observePeriods().filter { it.isNotEmpty() }.map { WorkSchedule(it) }

    /** Year to days. */
    val vacationAdjustments: Flow<Map<Int, Double>> =
        adjustmentDao.observeAdjustments().map { list -> list.associate { it.year to it.days } }

    /** Emits only once the stored profile exists. */
    val hasRegisteredTag: Flow<Boolean> = combine(profile, allLocations) { profile, locations ->
        registeredTags(profile, locations).isNotEmpty()
    }.distinctUntilChanged()

    fun vacationAccounts(today: Flow<String>): Flow<VacationAccounts> =
        combine(schedule, vacationAdjustments, allAbsences, allSessions, today) { schedule, adjustments, absences, sessions, day ->
            val firstDay = (sessions.map { it.date } + absences.map { it.date }).minOrNull()
            VacationAccounts(schedule, adjustments, absences, firstDay?.let(Dates::yearOf), day)
        }

    suspend fun ensureDefaultLocationsAndProfile(): UserProfile = db.withTransaction {
        // Ensure default profile
        val prof = profileDao.getProfile() ?: run {
            val defaultProfile = UserProfile()
            profileDao.insertOrUpdateProfile(defaultProfile)
            defaultProfile
        }

        if (periodDao.getPeriods().isEmpty()) periodDao.savePeriod(WorkPeriod())

        // Ensure default locations (home and office) as requested
        if (locationDao.getAllLocationsList().none { !it.isArchived }) {
            locationDao.saveLocation(WorkLocation(name = "Zuhause", isHome = true))
            locationDao.saveLocation(WorkLocation(name = "Büro"))
        }

        prof
    }

    /** The whole database as SQL text. */
    suspend fun exportDump(): String {
        ensureDefaultLocationsAndProfile()
        return SqlDump.write(db, Dates.today())
    }

    /** Replaces all data or, if anything goes wrong, nothing. */
    suspend fun replaceAll(data: BackupData) = db.withTransaction {
        db.backupDao().replaceAll(data)
        ensureDefaultLocationsAndProfile()
    }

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
     * Archived locations may have any name because their label tells them apart.
     *
     * @param roadKm road distances by the id of the home, null deletes one
     */
    suspend fun saveLocation(location: WorkLocation, roadKm: Map<Long, Double?> = emptyMap()): Boolean = db.withTransaction {
        if (!location.isArchived) {
            if (!isNameFree(location)) return@withTransaction false
            replaceHome(location)
        }
        locationDao.getAllLocationsList().filter { it.id != location.id }.findByTag(location.tagUid)
            ?.let { locationDao.saveLocation(it.copy(tagUid = "")) }
        val newId = locationDao.saveLocation(location)
        val id = if (location.id == 0L) newId else location.id
        roadKm.forEach { (homeId, km) ->
            if (km == null) roadDistanceDao.deleteRoadDistance(homeId, id)
            else roadDistanceDao.saveRoadDistance(RoadDistance(homeId, id, km))
        }
        locationDao.getAllLocationsList().currentHome()?.let { sessionDao.fillUnknownHome(it.id) }
        true
    }

    /** Returns false if another location took over the name in the meantime. A home replaces the current one. */
    suspend fun restoreLocation(location: WorkLocation): Boolean = db.withTransaction {
        if (!isNameFree(location)) return@withTransaction false
        replaceHome(location)
        locationDao.restore(location.id)
        true
    }

    /** Fills in the current home if the session needs one and has none yet. An unknown location has no commute. */
    private suspend fun WorkSession.withHome(): WorkSession {
        if (locationId == null) return copy(homeId = null, transportation = null, commuteTrips = null)
        val locations = locationDao.getAllLocationsList()
        val isAtHome = locations.first { it.id == locationId }.isHome
        return copy(homeId = if (isAtHome) null else homeId ?: locations.currentHome()?.id)
    }

    /** Deletes the location, or archives it if sessions refer to it. Returns whether it was archived. */
    suspend fun deleteLocation(location: WorkLocation): Boolean = db.withTransaction {
        val isUsed = sessionDao.isLocationUsed(location.id)
        if (isUsed) locationDao.archive(location.id) else locationDao.deleteLocation(location)
        isUsed
    }

    /**
     * Starts a session, or returns null if one is already running. Clocking in always works: an entry
     * that covers the current time ends now, otherwise the time would count twice.
     *
     * @param locationId null as long as it is unknown, see [assignLocation]
     */
    suspend fun startWork(
        locationId: Long?,
        tagUid: String? = null,
        transportation: Transport? = null
    ): StartedWork? = db.withTransaction {
        if (sessionDao.getActiveSession() != null) return@withTransaction null

        val now = System.currentTimeMillis()
        val covering = sessionDao.getSessionsAt(now)
        covering.forEach { sessionDao.updateSession(it.shortenedTo(now)) }

        val session = WorkSession(
            date = Dates.today(),
            startTimeMillis = now,
            endTimeMillis = null,
            pauseDurationSeconds = 0,
            currentPauseStartMillis = null,
            locationId = locationId,
            transportation = transportation,
            notes = "",
            triggeredByTagUid = tagUid
        ).withHome()
        val id = sessionDao.insertSession(session)
        StartedWork(session.copy(id = id), covering)
    }

    suspend fun isRegisteredTag(tagUid: String): Boolean =
        isRegistered(tagUid, getProfileDirect(), getActiveLocations())

    private fun isRegistered(tagUid: String, profile: UserProfile, locations: List<WorkLocation>): Boolean =
        registeredTags(profile, locations).any { normalizeTagUid(it) == normalizeTagUid(tagUid) }

    /**
     * Clocks in, ends the pause or clocks out, depending on the state stored in the database.
     * If clocking out was forgotten, the scan belongs to a new session and not to the old one.
     * The tag of a location also decides the location, but only when clocking in.
     * Must not rely on cached UI state: a scan can cold-start the app before any state is loaded.
     */
    suspend fun handleTagScan(tagUid: String): TagScanResult = db.withTransaction {
        val profile = getProfileDirect()
        val locations = getActiveLocations()
        if (!isRegistered(tagUid, profile, locations)) return@withTransaction TagScanResult.UnknownTag
        val tagLocation = locations.findByTag(tagUid)

        val forgotten = endForgottenWork()
        val active = sessionDao.getActiveSession()
        when {
            active == null -> {
                val transport = if (tagLocation?.isHome == true) null else profile.defaultTransportation
                TagScanResult.Started(
                    checkNotNull(startWork(tagLocation?.id, tagUid, transport)),
                    location = tagLocation,
                    forgotten = forgotten
                )
            }
            active.currentPauseStartMillis != null -> {
                resumeWork()
                TagScanResult.Resumed
            }
            else -> TagScanResult.Stopped(checkNotNull(stopWork()))
        }
    }

    /**
     * Adds the location that was found after clocking in, also if the session has ended meanwhile.
     * Returns null if there is nothing to add because the user chose a location or deleted the session or the location.
     */
    suspend fun assignLocation(sessionId: Long, location: WorkLocation, transportation: Transport?): WorkSession? =
        db.withTransaction {
            val session = sessionDao.getSession(sessionId)?.takeIf { it.locationId == null } ?: return@withTransaction null
            if (getActiveLocations().none { it.id == location.id }) return@withTransaction null
            session.copy(locationId = location.id, transportation = transportation.takeIf { !location.isHome })
                .withHome()
                .also { sessionDao.updateSession(it) }
        }

    /** Returns null if there is nothing to pause. */
    suspend fun pauseWork(): WorkSession? = changeActiveSession { session, now ->
        if (session.currentPauseStartMillis == null) session.copy(currentPauseStartMillis = now) else null
    }

    /** Returns null if there is no pause to end. */
    suspend fun resumeWork(): WorkSession? = changeActiveSession { session, now ->
        if (session.currentPauseStartMillis != null) session.withPauseEnded(now) else null
    }

    /**
     * Returns null if no session is running. As when clocking in, what was stamped counts: entries for later
     * that were already recorded only start now, otherwise the time would count twice. If clocking out was
     * forgotten, it is too late for that and the end is estimated.
     */
    suspend fun stopWork(): StoppedWork? = db.withTransaction {
        val before = sessionDao.getActiveSession() ?: return@withTransaction null
        val now = System.currentTimeMillis()
        if (before.isForgotten(now)) {
            val estimated = withEstimatedEnd(before, now)
            sessionDao.updateSession(estimated)
            return@withTransaction StoppedWork(before, estimated, moved = emptyList())
        }
        val after = before.withPauseEnded(now).copy(endTimeMillis = now)
        sessionDao.updateSession(after)
        val moved = sessionDao.getSessionsStartingIn(before.startTimeMillis, now)
            .filter { it.id != before.id && it.startsWithin(before.startTimeMillis, now) }
        moved.forEach { sessionDao.updateSession(it.startingAt(now)) }
        StoppedWork(before, after, moved)
    }

    /**
     * Lets the session run on as if it had never been stopped, also its pause. Returns false if another
     * one is running or an entry was changed meanwhile. Its place does not matter and is kept, because it
     * can be found only after clocking out, see [assignLocation].
     */
    suspend fun undoStop(work: StoppedWork): Boolean = db.withTransaction {
        val current = sessionDao.getSession(work.after.id) ?: return@withTransaction false
        val isUnchanged = current.withPlaceOf(work.after) == work.after &&
            work.moved.map { it.startingAt(work.end) }.all { sessionDao.getSession(it.id) == it }
        if (!isUnchanged || sessionDao.getActiveSession() != null) return@withTransaction false
        (work.moved + work.before.withPlaceOf(current)).forEach { sessionDao.updateSession(it) }
        true
    }

    private fun WorkSession.withPlaceOf(other: WorkSession): WorkSession =
        copy(locationId = other.locationId, homeId = other.homeId, transportation = other.transportation)

    suspend fun isRunning(sessionId: Long): Boolean = sessionDao.getActiveSession()?.id == sessionId

    /**
     * Ends a session that was forgotten, its real end is unknown. The estimate stays marked until the
     * user has checked it, and lies before the next entry. Returns null if the running session is not that old.
     */
    suspend fun endForgottenWork(): WorkSession? = changeActiveSession { session, now ->
        if (session.isForgotten(now)) withEstimatedEnd(session, now) else null
    }

    private suspend fun withEstimatedEnd(session: WorkSession, now: Long): WorkSession {
        val target = WorkSchedule(periodDao.getPeriods()).settingsAt(session.date).dailyTargetHours
        val ended = session.withEstimatedEnd(target, now)
        val end = checkNotNull(ended.endTimeMillis)
        return sessionDao.getSessionsStartingIn(session.startTimeMillis, end)
            .firstOrNull { it.id != session.id && it.startsWithin(session.startTimeMillis, end) }
            ?.let { ended.shortenedTo(it.startTimeMillis) } ?: ended
    }

    /** Reads and saves in one step, so that a tag scan at the same moment is not overwritten. */
    private suspend fun changeActiveSession(change: suspend (WorkSession, now: Long) -> WorkSession?): WorkSession? =
        db.withTransaction {
            sessionDao.getActiveSession()
                ?.let { change(it, System.currentTimeMillis()) }
                ?.also { sessionDao.updateSession(it) }
        }

    suspend fun insertManualSession(session: WorkSession): Long =
        sessionDao.insertSession(session.withHome())

    /** Saves what was edited from [before] to [after], see [WorkSession.withChanges]. */
    suspend fun updateSession(before: WorkSession, after: WorkSession) = db.withTransaction {
        sessionDao.getSession(before.id)?.let { sessionDao.updateSession(it.withChanges(before, after).withHome()) }
    }

    suspend fun deleteSession(id: Long) =
        sessionDao.deleteSessionById(id)

    /** Returns for how many days an entry was added. */
    suspend fun addAbsences(input: AbsenceInput): Int = db.withTransaction {
        val absences = input.toAbsences(
            schedule = WorkSchedule(periodDao.getPeriods()),
            existing = absenceDao.getAbsences(input.from, input.to)
        )
        absenceDao.insertAbsences(absences)
        absences.size
    }

    suspend fun updateAbsence(absence: Absence) =
        absenceDao.updateAbsence(absence)

    suspend fun deleteAbsence(id: Long) =
        absenceDao.deleteAbsenceById(id)

    /** All or none of them. */
    suspend fun deleteEntries(sessionIds: Set<Long>, absenceIds: Set<Long>): DeletedEntries = db.withTransaction {
        val deleted = DeletedEntries(
            sessionIds.mapNotNull { sessionDao.getSession(it) }, absenceIds.mapNotNull { absenceDao.getAbsence(it) }
        )
        sessionIds.forEach { deleteSession(it) }
        absenceIds.forEach { deleteAbsence(it) }
        deleted
    }

    /** All or none of them. Returns false if they do not fit to what was recorded or deleted meanwhile. */
    suspend fun restoreEntries(entries: DeletedEntries): Boolean = db.withTransaction {
        val locationIds = locationDao.getAllLocationsList().map { it.id }.toSet()
        val fits = entries.sessions.all {
            sessionDao.getSession(it.id) == null &&
                (it.endTimeMillis != null || sessionDao.getActiveSession() == null) &&
                locationIds.containsAll(listOfNotNull(it.locationId, it.homeId))
        } && entries.absences.all { deleted ->
            absenceDao.getAbsence(deleted.id) == null &&
                absenceDao.getAbsences(deleted.date, deleted.date).none { it.type == deleted.type }
        }
        if (fits) {
            entries.sessions.forEach { sessionDao.insertSession(it) }
            absenceDao.insertAbsences(entries.absences)
        }
        fits
    }
}
