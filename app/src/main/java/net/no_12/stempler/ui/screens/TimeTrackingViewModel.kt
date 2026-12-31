package net.no_12.stempler.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import net.no_12.stempler.data.backup.AutoBackupState
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.RoadDistance
import net.no_12.stempler.data.model.UserProfile
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.data.repository.messageAt
import net.no_12.stempler.domain.WorkBalance
import net.no_12.stempler.domain.WorkSchedule
import net.no_12.stempler.domain.netMinutes
import net.no_12.stempler.location.ClockIn
import net.no_12.stempler.location.DevicePlace
import net.no_12.stempler.location.PlaceSuggester
import net.no_12.stempler.ui.Notifier
import net.no_12.stempler.ui.asScreenState
import net.no_12.stempler.ui.today
import kotlin.math.roundToInt

/**
 * @property sessions all recorded ones
 * @property uncheckedSessions sessions of any day whose end is only estimated
 * @property suggestion where the user is, null while this is determined for the first time
 * @property locatingIds sessions whose location is still being determined
 * @property backupFailure why there has been no automatic backup for days
 * @property creditedMinutes how much of the target the absences of today cover
 */
data class TimeTrackingUiState(
    val today: String,
    val activeSession: WorkSession? = null,
    val sessions: List<WorkSession> = emptyList(),
    val todaySessions: List<WorkSession> = emptyList(),
    val uncheckedSessions: List<WorkSession> = emptyList(),
    val profile: UserProfile = UserProfile(),
    val schedule: WorkSchedule = WorkSchedule(),
    val todayAbsences: List<Absence> = emptyList(),
    val locations: List<WorkLocation> = emptyList(),
    val roadDistances: List<RoadDistance> = emptyList(),
    val suggestion: DevicePlace? = null,
    val locatingIds: Set<Long> = emptySet(),
    val backupFailure: String? = null
) {
    /** Settings of today. */
    val period: WorkPeriod = schedule.settingsAt(today)

    /** Sessions of any day whose location is unknown and not about to be found, oldest first. */
    val unknownPlaceSessions: List<WorkSession> =
        sessions.filter { it.locationId == null && it.id !in locatingIds }.sortedBy { it.startTimeMillis }

    /** 0 on days off and public holidays. */
    val targetMinutes: Int = if (schedule.isWorkDay(today)) (period.dailyTargetHours * 60).roundToInt() else 0

    val creditedMinutes: Int = (WorkBalance.creditedHours(today, todayAbsences, schedule) * 60).roundToInt()

    /** When the target of today is reached without another pause, null if nobody is at work. */
    val targetReachedAt: Long? = activeSession?.takeIf { it.date == today && it.currentPauseStartMillis == null }?.let { active ->
        val otherMinutes = todaySessions.filter { it.id != active.id }.sumOf { it.netMinutes() }
        active.startTimeMillis + (active.pauseDurationMinutes + targetMinutes - creditedMinutes - otherMinutes) * 60_000L
    }
}

class TimeTrackingViewModel(
    private val repository: WorkRepository,
    private val placeSuggester: PlaceSuggester,
    private val clockIn: ClockIn,
    autoBackup: Flow<AutoBackupState>,
    private val notifier: Notifier
) : ViewModel() {

    /** What does not come from the database. */
    private class Device(
        val suggestion: DevicePlace?, val locatingIds: Set<Long>, val autoBackup: AutoBackupState
    )

    val uiState: StateFlow<TimeTrackingUiState?> = combine(
        combine(
            today, repository.activeSession, repository.allSessions, repository.profile, repository.schedule
        ) { today, active, sessions, profile, schedule ->
            TimeTrackingUiState(
                today = today,
                activeSession = active,
                sessions = sessions,
                todaySessions = sessions.filter { it.date == today },
                uncheckedSessions = sessions.filter { it.isEndEstimated },
                profile = profile,
                schedule = schedule
            )
        },
        repository.allAbsences,
        repository.allLocations,
        repository.roadDistances,
        combine(placeSuggester.suggestion, clockIn.locating, autoBackup, ::Device)
    ) { state, absences, locations, roadDistances, device ->
        state.copy(
            todayAbsences = absences.filter { it.date == state.today },
            locations = locations,
            roadDistances = roadDistances,
            suggestion = device.suggestion,
            locatingIds = device.locatingIds,
            backupFailure = device.autoBackup.failure.takeIf { device.autoBackup.isOverdue(System.currentTimeMillis()) }
        )
    }.asScreenState(viewModelScope)

    /** Net time of the running session. Separate from [uiState] because it changes every second. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val liveDurationSeconds: StateFlow<Long> = repository.activeSession.transformLatest { session ->
        if (session == null) emit(0L)
        else while (true) {
            emit(session.netSeconds(System.currentTimeMillis()))
            delay(1000L)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    private fun WorkSession.netSeconds(now: Long): Long {
        val total = ((now - startTimeMillis) / 1000L).coerceAtLeast(0)
        val pause = pauseDurationMinutes * 60L + openPauseMillis(now) / 1000L
        return (total - pause).coerceAtLeast(0)
    }

    fun refreshSuggestedLocation() = placeSuggester.refresh()

    /** After refusing twice, Android does not ask anymore and only its settings help. */
    fun onLocationPermissionDenied() {
        viewModelScope.launch {
            notifier.show("Standort nicht freigegeben. Du kannst das in den Android-Einstellungen der App ändern.")
        }
    }

    /**
     * Uses the default transport, which can be changed in the entry, so that nothing holds up clocking in.
     *
     * @param location chosen by the user, null to find it by the position
     */
    fun startWork(location: WorkLocation?) {
        val shown = (placeSuggester.suggestion.value as? DevicePlace.Known)?.location
        viewModelScope.launch {
            val transportation = repository.getProfileDirect().defaultTransportation.takeIf { location?.isHome != true }
            val work = repository.startWork(location?.id, transportation = transportation) ?: return@launch
            notifier.vibrate()
            notifier.show(if (location != null) work.messageAt(location) else clockIn.locate(work, transportation, shown))
        }
    }

    fun pauseWork() = changeActiveSession("Pause gestartet") { repository.pauseWork() }

    fun resumeWork() = changeActiveSession("Pause beendet – Weiter geht's!") { repository.resumeWork() }

    fun stopWork() {
        viewModelScope.launch {
            val work = repository.stopWork() ?: return@launch
            notifier.vibrate()
            notifier.show("Feierabend gespeichert", undo = { repository.undoStop(work) })
        }
    }

    fun endForgottenWork() = changeActiveSession("Ende geschätzt, bitte prüfen") { repository.endForgottenWork() }

    private fun changeActiveSession(message: String, change: suspend () -> WorkSession?) {
        viewModelScope.launch {
            change() ?: return@launch // e.g. a tag scan was faster
            notifier.vibrate()
            notifier.show(message)
        }
    }
}
