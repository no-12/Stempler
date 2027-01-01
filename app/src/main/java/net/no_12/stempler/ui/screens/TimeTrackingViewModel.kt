package net.no_12.stempler.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import net.no_12.stempler.R
import net.no_12.stempler.data.backup.AutoBackupFailure
import net.no_12.stempler.data.backup.AutoBackupState
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.UserProfile
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.domain.Totals
import net.no_12.stempler.domain.WorkBalance
import net.no_12.stempler.domain.WorkSchedule
import net.no_12.stempler.domain.netMinutes
import net.no_12.stempler.domain.netSeconds
import net.no_12.stempler.location.DevicePlace
import net.no_12.stempler.location.PlaceSuggester
import net.no_12.stempler.ui.ClockIn
import net.no_12.stempler.ui.Notifier
import net.no_12.stempler.ui.UiText
import net.no_12.stempler.ui.asScreenState
import net.no_12.stempler.ui.currentMinute
import net.no_12.stempler.ui.messageAt
import net.no_12.stempler.ui.movedMessages
import net.no_12.stempler.ui.textOf
import net.no_12.stempler.ui.today
import net.no_12.stempler.ui.withLines

/**
 * @property uncheckedSessions end is only estimated
 * @property suggestion null while determined for the first time
 * @property locatingIds location is still being determined
 * @property totals null until something is recorded
 * @property creditedMinutes part of the target covered by absences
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
    val suggestion: DevicePlace? = null,
    val locatingIds: Set<Long> = emptySet(),
    val backupFailure: AutoBackupFailure? = null,
    val totals: Totals? = null
) {
    val period: WorkPeriod = schedule.settingsAt(today)

    val unknownPlaceSessions: List<WorkSession> =
        sessions.filter { it.locationId == null && it.id !in locatingIds }.sortedBy { it.startTimeMillis }

    val targetMinutes: Int = if (schedule.isWorkDay(today)) (period.dailyTargetHours * 60).roundToInt() else 0

    val creditedMinutes: Int = (WorkBalance.creditedHours(today, todayAbsences, schedule) * 60).roundToInt()

    val targetReachedAt: Long? = activeSession?.takeIf { it.date == today && it.currentPauseStartMillis == null }?.let { active ->
        val otherMinutes = todaySessions.filter { it.id != active.id }.sumOf { it.netMinutes(now = active.startTimeMillis) }
        active.startTimeMillis + active.pauseDurationSeconds * 1000L + (targetMinutes - creditedMinutes - otherMinutes) * 60_000L
    }
}

class TimeTrackingViewModel(
    private val repository: WorkRepository,
    private val placeSuggester: PlaceSuggester,
    private val clockIn: ClockIn,
    autoBackup: Flow<AutoBackupState>,
    private val notifier: Notifier
) : ViewModel() {

    private class Device(
        val suggestion: DevicePlace?, val locatingIds: Set<Long>, val autoBackup: AutoBackupState, val totals: Totals?
    )

    private val totals: Flow<Totals?> = combine(
        combine(repository.allSessions, repository.allAbsences, ::Pair),
        repository.schedule, repository.vacationAccounts(today), today, currentMinute
    ) { (sessions, absences), schedule, accounts, today, now ->
        Totals.calculate(sessions, absences, schedule, accounts, today, now)
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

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
        combine(placeSuggester.suggestion, clockIn.locating, autoBackup, totals, ::Device)
    ) { state, absences, locations, device ->
        state.copy(
            todayAbsences = absences.filter { it.date == state.today },
            locations = locations,
            suggestion = device.suggestion,
            locatingIds = device.locatingIds,
            backupFailure = device.autoBackup.failure.takeIf { device.autoBackup.isOverdue(System.currentTimeMillis()) },
            totals = device.totals
        )
    }.asScreenState(viewModelScope)

    /** Separate from [uiState] because it changes every second. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val liveDurationSeconds: StateFlow<Long> = repository.activeSession.transformLatest { session ->
        if (session == null) emit(0L)
        else while (true) {
            emit(session.netSeconds(System.currentTimeMillis()))
            delay(1000L)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    fun refreshSuggestedLocation() = placeSuggester.refresh()

    /** After two refusals only the Android settings help. */
    fun onLocationPermissionDenied() {
        viewModelScope.launch {
            notifier.show(textOf(R.string.position_refused))
        }
    }

    fun startWork(location: WorkLocation?) {
        val shown = (placeSuggester.suggestion.value as? DevicePlace.Known)?.location
        viewModelScope.launch {
            val transportation = repository.ensureDefaultLocationsAndProfile().defaultTransportation.takeIf { location?.isHome != true }
            val work = repository.startWork(location?.id, transportation = transportation) ?: return@launch
            notifier.vibrate()
            val message = if (location != null) work.messageAt(location) else clockIn.locate(work, transportation, shown)
            message?.let { notifier.show(it) }
        }
    }

    fun pauseWork() = changeActiveSession(textOf(R.string.pause_started)) { repository.pauseWork() }

    fun resumeWork() = changeActiveSession(textOf(R.string.pause_ended)) { repository.resumeWork() }

    fun stopWork() {
        viewModelScope.launch {
            val work = repository.stopWork() ?: return@launch
            notifier.vibrate()
            val message = if (work.after.isEndEstimated) textOf(R.string.estimated_end_saved)
            else textOf(R.string.session_saved).withLines(work.movedMessages())
            notifier.show(message, undo = { repository.undoStop(work) })
        }
    }

    fun endForgottenWork() = changeActiveSession(textOf(R.string.estimated_end_saved)) { repository.endForgottenWork() }

    private fun changeActiveSession(message: UiText, change: suspend () -> WorkSession?) {
        viewModelScope.launch {
            change() ?: return@launch // e.g. a tag scan was faster
            notifier.vibrate()
            notifier.show(message)
        }
    }
}
