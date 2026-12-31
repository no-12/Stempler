package net.no_12.stempler.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import net.no_12.stempler.data.backup.AutoBackupState
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.RoadDistance
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.data.model.UserProfile
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.data.repository.messageAt
import net.no_12.stempler.domain.WorkBalance
import net.no_12.stempler.domain.WorkSchedule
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
 * @property transportQuestion session whose location was just found, so that only its transport is missing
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
    val transportQuestion: WorkSession? = null,
    val backupFailure: String? = null
) {
    /** Settings of today. */
    val period: WorkPeriod = schedule.settingsAt(today)

    /** Sessions of any day whose location is unknown and not about to be found, oldest first. */
    val unknownPlaceSessions: List<WorkSession> =
        sessions.filter { it.locationId == null && it.id !in locatingIds }.sortedBy { it.startTimeMillis }

    val creditedMinutes: Int = (WorkBalance.creditedHours(today, todayAbsences, schedule) * 60).roundToInt()
}

class TimeTrackingViewModel(
    private val repository: WorkRepository,
    private val placeSuggester: PlaceSuggester,
    private val clockIn: ClockIn,
    autoBackup: Flow<AutoBackupState>,
    private val notifier: Notifier
) : ViewModel() {

    private val transportQuestionId = MutableStateFlow<Long?>(null)

    /** What does not come from the database. */
    private class Device(
        val suggestion: DevicePlace?, val locatingIds: Set<Long>, val transportQuestionId: Long?, val autoBackup: AutoBackupState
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
        combine(placeSuggester.suggestion, clockIn.locating, transportQuestionId, autoBackup, ::Device)
    ) { state, absences, locations, roadDistances, device ->
        state.copy(
            todayAbsences = absences.filter { it.date == state.today },
            locations = locations,
            roadDistances = roadDistances,
            suggestion = device.suggestion,
            locatingIds = device.locatingIds,
            backupFailure = device.autoBackup.failure.takeIf { device.autoBackup.isOverdue(System.currentTimeMillis()) },
            transportQuestion = state.sessions.firstOrNull { it.id == device.transportQuestionId && it.transportation == null }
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

    /** @param location chosen by the user, null to find it by the position */
    fun startWork(location: WorkLocation?, transportation: Transport?) {
        val shown = (placeSuggester.suggestion.value as? DevicePlace.Known)?.location
        viewModelScope.launch {
            val work = repository.startWork(location?.id, transportation = transportation) ?: return@launch
            notifier.vibrate()
            if (location != null) {
                notifier.show(work.messageAt(location))
                return@launch
            }
            val result = clockIn.locate(work, shown = shown)
            if (result.needsTransport) transportQuestionId.value = work.session.id
            notifier.show(result.message)
        }
    }

    /** @param transportation null if the user does not want to answer */
    fun answerTransportQuestion(session: WorkSession, transportation: Transport?) {
        transportQuestionId.value = null
        if (transportation == null) return
        viewModelScope.launch { repository.updateSession(session, session.copy(transportation = transportation)) }
    }

    fun pauseWork() = changeActiveSession("Pause gestartet") { repository.pauseWork() }

    fun resumeWork() = changeActiveSession("Pause beendet – Weiter geht's!") { repository.resumeWork() }

    fun stopWork() = changeActiveSession("Arbeitstag beendet und gespeichert") { repository.stopWork() }

    fun endForgottenWork() = changeActiveSession("Ende geschätzt, bitte prüfen") { repository.endForgottenWork() }

    private fun changeActiveSession(message: String, change: suspend () -> WorkSession?) {
        viewModelScope.launch {
            change() ?: return@launch // e.g. a tag scan was faster
            notifier.vibrate()
            notifier.show(message)
        }
    }
}
