package net.no_12.stempler.ui.screens

import net.no_12.stempler.domain.Totals
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import net.no_12.stempler.ui.components.HintText
import net.no_12.stempler.ui.components.AbsenceCard
import net.no_12.stempler.ui.components.AppCard
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.data.model.registeredTags
import net.no_12.stempler.ui.components.EntryEditDialogs
import net.no_12.stempler.ui.components.rememberEntryEditState
import net.no_12.stempler.ui.components.rememberWithLocationPermission
import net.no_12.stempler.ui.components.UnknownPlaceCard
import net.no_12.stempler.ui.components.BackupWarningCard
import net.no_12.stempler.ui.components.EstimatedEndCard
import net.no_12.stempler.ui.components.FirstSetupCard
import net.no_12.stempler.ui.components.ForgottenWorkCard
import net.no_12.stempler.ui.components.StopwatchCard
import net.no_12.stempler.ui.components.WorkSessionCard
import net.no_12.stempler.ui.theme.LocalShowPlaceWarnings
import net.no_12.stempler.util.TimeUtils
import net.no_12.stempler.domain.netMinutes
import net.no_12.stempler.domain.workedTime

@Composable
fun TimeTrackingTab(
    viewModel: TimeTrackingViewModel = viewModel(),
    editViewModel: EntryEditViewModel = viewModel(),
    settingsViewModel: ProfileViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val refreshLocation = rememberWithLocationPermission(
        onGranted = viewModel::refreshSuggestedLocation,
        onDenied = viewModel::onLocationPermissionDenied
    )
    val liveDurationSeconds by viewModel.liveDurationSeconds.collectAsStateWithLifecycle()
    TimeTrackingScreen(
        state = state ?: return,
        liveDurationSeconds = liveDurationSeconds,
        onStartWork = viewModel::startWork,
        onPauseWork = viewModel::pauseWork,
        onResumeWork = viewModel::resumeWork,
        onStopWork = viewModel::stopWork,
        onEndForgottenWork = viewModel::endForgottenWork,
        onUpdateSession = editViewModel::updateSession,
        onDeleteSession = editViewModel::deleteSession,
        onDeleteAbsence = editViewModel::deleteAbsence,
        onRefreshLocation = refreshLocation,
        onSavePeriod = settingsViewModel::savePeriod,
        onUpdateAbsence = editViewModel::updateAbsence
    )
}

@Composable
fun TimeTrackingScreen(
    state: TimeTrackingUiState,
    liveDurationSeconds: Long,
    onStartWork: (chosen: WorkLocation?) -> Unit,
    onPauseWork: () -> Unit,
    onResumeWork: () -> Unit,
    onStopWork: () -> Unit,
    onEndForgottenWork: () -> Unit,
    onUpdateSession: (before: WorkSession, after: WorkSession) -> Unit,
    onDeleteSession: (Long) -> Unit,
    onDeleteAbsence: (Long) -> Unit,
    onRefreshLocation: () -> Unit,
    onSavePeriod: (WorkPeriod) -> Unit,
    onUpdateAbsence: (Absence) -> Unit
) {
    val today = state.today
    val activeSession = state.activeSession
    val todaySessions = state.todaySessions
    val locations = state.locations
    val showPlaceWarnings = LocalShowPlaceWarnings.current
    var chosenLocationId by rememberSaveable { mutableStateOf<Long?>(null) }
    // Recomposed every second by liveDurationSeconds. The cards would be skipped, so they get the results.
    val now = System.currentTimeMillis()
    val workedToday = todaySessions.sumOf { it.netMinutes(now) }
    val entryEdit = rememberEntryEditState()

    LaunchedEffect(activeSession?.id) {
        if (activeSession != null) chosenLocationId = null
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("time_tracking_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // First and without anything above it, so that the buttons never move
        item {
            StopwatchCard(
                state = state,
                liveDurationSeconds = liveDurationSeconds,
                chosenLocationId = chosenLocationId,
                onChooseLocation = { chosenLocationId = it },
                onRefreshLocation = onRefreshLocation,
                onStartWork = onStartWork,
                onPauseWork = onPauseWork,
                onResumeWork = onResumeWork,
                onStopWork = onStopWork
            )
        }

        items(state.uncheckedSessions, key = { "unchecked_${it.id}" }) { session ->
            EstimatedEndCard(
                session = session,
                onEdit = { entryEdit.edit(session, isCheckingEnd = true) },
                onConfirm = { onUpdateSession(session, session.copy(isEndEstimated = false)) }
            )
        }

        if (showPlaceWarnings && state.unknownPlaceSessions.isNotEmpty()) {
            item { UnknownPlaceCard(state.unknownPlaceSessions, onChoose = { entryEdit.edit(it) }) }
        }

        state.backupFailure?.let { item { BackupWarningCard(it) } }

        if (activeSession != null && activeSession.isForgotten(now)) {
            item { ForgottenWorkCard(activeSession, onEnd = onEndForgottenWork) }
        }

        item {
            TodaySummaryCard(state, workedToday)
        }

        if (state.sessions.isEmpty() && todaySessions.isEmpty() && state.todayAbsences.isEmpty()) {
            item { FirstSetupCard(state.schedule, locations, today, onSavePeriod) }
            return@LazyColumn
        }

        item {
            Text(
                text = "Heute erfasste Zeiten",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (todaySessions.isEmpty() && state.todayAbsences.isEmpty()) {
            item {
                NothingRecordedCard(hasTag = registeredTags(state.profile, state.locations).isNotEmpty())
            }
        } else {
            items(state.todayAbsences, key = { "absence_${it.id}" }) { absence ->
                AbsenceCard(absence, state.todayAbsences, state.schedule, onEdit = { entryEdit.edit(absence) })
            }
            items(todaySessions, key = { it.id }) { session ->
                WorkSessionCard(
                    session = session,
                    locations = locations,
                    workedTime = session.workedTime(state.period.roundingMode, now),
                    onEdit = { entryEdit.edit(it) },
                    isLocating = session.id in state.locatingIds
                )
            }
        }
    }

    EntryEditDialogs(
        entryEdit, state.sessions, state.todayAbsences, locations, state.profile.defaultTransportation,
        onUpdateSession, onDeleteSession, onUpdateAbsence, onDeleteAbsence
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TodaySummaryCard(state: TimeTrackingUiState, workedMinutes: Int) {
    val recorded = workedMinutes + state.creditedMinutes
    val left = state.targetMinutes - recorded

    AppCard(modifier = Modifier.testTag("today_summary_card"), spacing = 8.dp) {
        Text(
            text = TimeUtils.formatDateWithWeekday(state.today),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SummaryValue("Erfasst", TimeUtils.formatDuration(recorded))
            if (state.targetMinutes > 0) {
                SummaryValue("Soll", TimeUtils.formatDuration(state.targetMinutes))
                if (left >= 0) SummaryValue("Noch", TimeUtils.formatDuration(left), color = MaterialTheme.colorScheme.primary)
                else SummaryValue("Mehr", "+${TimeUtils.formatDuration(-left)}", color = MaterialTheme.colorScheme.tertiary)
            }
        }
        if (state.targetMinutes == 0) HintText("Heute ist kein Arbeitstag.", Modifier.testTag("day_off"))
        state.targetReachedAt?.takeIf { left > 0 }?.let {
            HintText("Soll erreicht um ${TimeUtils.formatTime(it)} Uhr", Modifier.testTag("target_reached_at"))
        }
        if (state.creditedMinutes > 0) {
            HintText("davon Abwesenheit: ${TimeUtils.formatDuration(state.creditedMinutes)}", Modifier.testTag("credited_today"))
        }
        state.totals?.let { TotalsRow(it) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TotalsRow(totals: Totals) {
    HorizontalDivider(Modifier.padding(vertical = 4.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.testTag("totals")
    ) {
        totals.overtimeHours?.let {
            SummaryValue(
                "Überstunden gesamt", TimeUtils.formatSignedDuration(it),
                color = if (it < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary
            )
        }
        SummaryValue("Resturlaub", TimeUtils.formatDaysWithUnit(totals.vacationDays))
    }
}

@Composable
private fun SummaryValue(label: String, value: String, color: Color = Color.Unspecified) {
    Column(modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

@Composable
private fun NothingRecordedCard(hasTag: Boolean) {
    AppCard {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Nfc,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = "Noch keine Arbeitszeiten heute",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            HintText(
                if (hasTag) {
                    "Tippe auf 'Einstempeln' oder halte deinen NFC-Chip ans Handy."
                } else "Tippe auf 'Einstempeln'."
            )
        }
    }
}
