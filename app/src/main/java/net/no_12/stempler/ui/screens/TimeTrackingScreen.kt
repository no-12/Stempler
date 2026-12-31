package net.no_12.stempler.ui.screens

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.data.model.RoundingMode
import net.no_12.stempler.ui.components.HintText
import net.no_12.stempler.ui.components.AbsenceCard
import net.no_12.stempler.ui.components.AppCard
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.data.model.registeredTags
import net.no_12.stempler.ui.components.EntryEditDialogs
import net.no_12.stempler.ui.components.rememberEntryEditState
import net.no_12.stempler.ui.components.rememberWithLocationPermission
import net.no_12.stempler.location.DevicePlace
import net.no_12.stempler.data.model.UNKNOWN_PLACE
import net.no_12.stempler.ui.components.LOCATING_TEXT
import net.no_12.stempler.ui.components.UnknownPlace
import net.no_12.stempler.ui.components.UnknownPlaceCard
import net.no_12.stempler.ui.components.BackupWarningCard
import net.no_12.stempler.ui.components.EstimatedEndCard
import net.no_12.stempler.ui.components.ForgottenWorkCard
import net.no_12.stempler.ui.components.RfidTestDialog
import net.no_12.stempler.ui.components.TransportSelectionDialog
import net.no_12.stempler.ui.components.WorkSessionCard
import net.no_12.stempler.ui.theme.LocalShowPlaceWarnings
import net.no_12.stempler.util.TimeUtils
import net.no_12.stempler.domain.WorkedTime
import net.no_12.stempler.domain.workedTime
import java.util.Locale

@Composable
fun TimeTrackingTab(
    onSimulateTagScan: (String) -> Unit,
    viewModel: TimeTrackingViewModel = viewModel(),
    editViewModel: EntryEditViewModel = viewModel()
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
        onAnswerTransport = viewModel::answerTransportQuestion,
        onPauseWork = viewModel::pauseWork,
        onResumeWork = viewModel::resumeWork,
        onStopWork = viewModel::stopWork,
        onEndForgottenWork = viewModel::endForgottenWork,
        onSimulateRfid = onSimulateTagScan,
        onUpdateSession = editViewModel::updateSession,
        onDeleteSession = editViewModel::deleteSession,
        onDeleteAbsence = editViewModel::deleteAbsence,
        onRefreshLocation = refreshLocation
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeTrackingScreen(
    state: TimeTrackingUiState,
    liveDurationSeconds: Long,
    onStartWork: (chosen: WorkLocation?, transportation: Transport?) -> Unit,
    onAnswerTransport: (session: WorkSession, transportation: Transport?) -> Unit,
    onPauseWork: () -> Unit,
    onResumeWork: () -> Unit,
    onStopWork: () -> Unit,
    onEndForgottenWork: () -> Unit,
    onSimulateRfid: (String) -> Unit,
    onUpdateSession: (before: WorkSession, after: WorkSession) -> Unit,
    onDeleteSession: (Long) -> Unit,
    onDeleteAbsence: (Long) -> Unit,
    onRefreshLocation: () -> Unit
) {
    val today = state.today
    val activeSession = state.activeSession
    val todaySessions = state.todaySessions
    val profile = state.profile
    val period = state.period
    val locations = state.locations
    val roadDistances = state.roadDistances
    val suggestion = state.suggestion
    // A manual choice wins over the position
    var chosenLocationId by rememberSaveable { mutableStateOf<Long?>(null) }
    val activeLocations = locations.filter { !it.isArchived }
    val chosenLocation = activeLocations.firstOrNull { it.id == chosenLocationId }
    val foundLocation = activeLocations.firstOrNull { it.id == (suggestion as? DevicePlace.Known)?.location?.id }
    val isLocating = activeSession != null && activeSession.id in state.locatingIds
    val showPlaceWarnings = LocalShowPlaceWarnings.current
    val isPlaceWarning = showPlaceWarnings && activeSession != null && activeSession.locationId == null && !isLocating
    val tagUids = registeredTags(profile, locations)
    // Calculated here because liveDurationSeconds recomposes this every second, so that a running
    // session keeps counting. The card itself would be skipped as long as the list is the same.
    val workedToday = todaySessions.workedTime(period.roundingMode)
    var showRfidDialog by rememberSaveable { mutableStateOf(false) }
    // A chosen place is fixed when clocking in was tapped
    var transportPromptLocationId by rememberSaveable { mutableStateOf<Long?>(null) }
    val entryEdit = rememberEntryEditState()

    LaunchedEffect(activeSession?.id) {
        if (activeSession != null) chosenLocationId = null
    }

    val isRunning = activeSession != null && activeSession.currentPauseStartMillis == null
    val isPaused = activeSession != null && activeSession.currentPauseStartMillis != null

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (isRunning) 1.04f else 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("time_tracking_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            TodaySummaryCard(
                today = today,
                workedTime = workedToday,
                creditedMinutes = state.creditedMinutes,
                period = period,
                onOpenRfidDialog = { showRfidDialog = true }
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

        // Up to date because liveDurationSeconds recomposes this every second
        if (activeSession != null && activeSession.isForgotten(System.currentTimeMillis())) {
            item { ForgottenWorkCard(activeSession, onEnd = onEndForgottenWork) }
        }

        // Live Stopwatch Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .scale(pulseScale),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isRunning) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                    } else if (isPaused) {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                ),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Status Badge
                    val badgeContent = if (activeSession != null) MaterialTheme.colorScheme.surface
                    else MaterialTheme.colorScheme.onSurfaceVariant
                    Surface(
                        shape = CircleShape,
                        color = when {
                            isRunning && isPlaceWarning -> MaterialTheme.colorScheme.error
                            isRunning -> MaterialTheme.colorScheme.primary
                            isPaused -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = when {
                                    isRunning && isPlaceWarning -> Icons.Default.Warning
                                    isRunning -> Icons.Default.PlayArrow
                                    isPaused -> Icons.Default.Pause
                                    else -> Icons.Outlined.Timer
                                },
                                contentDescription = null,
                                tint = badgeContent,
                                modifier = Modifier.size(16.dp)
                            )
                            val statusPlace = locations.firstOrNull { it.id == activeSession?.locationId }
                                ?.nameWith(activeSession?.transportation)
                                ?: if (isLocating) LOCATING_TEXT else UNKNOWN_PLACE
                            Text(
                                text = when {
                                    isRunning -> "Arbeit läuft: $statusPlace"
                                    isPaused -> "Pause läuft"
                                    else -> "Nicht eingestempelt"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = badgeContent
                            )
                        }
                    }

                    // Large Digital Time Display
                    val hours = liveDurationSeconds / 3600
                    val minutes = (liveDurationSeconds % 3600) / 60
                    val seconds = liveDurationSeconds % 60
                    val timerDisplay = String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, seconds)

                    Text(
                        text = timerDisplay,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 44.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("live_timer_text")
                    )

                    // Workplace Selector if not started (Dynamic Locations)
                    if (activeSession == null) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (chosenLocation == null && suggestion is DevicePlace.Unknown) {
                                    UnknownPlace(style = MaterialTheme.typography.bodySmall)
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.LocationOn,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = chosenLocation?.let { "Gewählt: ${it.name}" }
                                            ?: foundLocation?.let { "Per Standort erkannt: ${it.name}" }
                                            ?: LOCATING_TEXT,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                IconButton(
                                    onClick = {
                                            chosenLocationId = null
                                            onRefreshLocation()
                                        },
                                    modifier = Modifier.size(24.dp).testTag("refresh_location_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "Standort aktualisieren",
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }

                            if (chosenLocation == null && suggestion is DevicePlace.Unknown) {
                                HintText("${suggestion.reason}. Du kannst den Ort selbst wählen.", textAlign = TextAlign.Center)
                                val undetectable = activeLocations.filter { it.latitude == null || it.longitude == null }
                                if (undetectable.isNotEmpty()) HintText(
                                    "Ohne Koordinaten in den Einstellungen nicht erkennbar: ${undetectable.joinToString { it.name }}",
                                    Modifier.testTag("undetectable_locations"),
                                    TextAlign.Center
                                )
                            }
                            if (suggestion == DevicePlace.Unknown.NO_PERMISSION) {
                                TextButton(
                                    onClick = onRefreshLocation,
                                    modifier = Modifier.testTag("allow_location_button")
                                ) { Text("Standort freigeben") }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                activeLocations.forEach { place ->
                                    FilterChip(
                                        selected = (chosenLocation ?: foundLocation)?.id == place.id,
                                        onClick = { chosenLocationId = place.id },
                                        label = { Text(place.name, fontSize = 12.sp) },
                                        modifier = Modifier.testTag("select_workplace_${place.name}")
                                    )
                                }
                            }
                        }
                    } else {
                        // Ongoing Session Meta Details
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Start: ${TimeUtils.formatTime(activeSession.startTimeMillis)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Pause: ${activeSession.pauseDurationMinutes} min",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Main Action Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (activeSession == null) {
                            Button(
                                onClick = {
                                    // Away from home the transport is needed as well. Without a choice
                                    // the position decides, so it is only asked for afterwards.
                                    if (chosenLocation?.isHome == false) transportPromptLocationId = chosenLocation.id
                                    else onStartWork(chosenLocation, null)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp)
                                    .testTag("start_work_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("EINSTEMPELN", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            if (isPaused) {
                                FilledTonalButton(
                                    onClick = onResumeWork,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                        .testTag("resume_work_button"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Weiter")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onPauseWork,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                        .testTag("pause_work_button"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Default.Pause, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Pause")
                                }
                            }

                            Button(
                                onClick = onStopWork,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("stop_work_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Feierabend")
                            }
                        }
                    }
                }
            }
        }

        // Today's Work Summary
        item {
            Text(
                text = "Heute erfasste Zeiten",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (todaySessions.isEmpty() && state.todayAbsences.isEmpty()) {
            item {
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
                            if (tagUids.isNotEmpty()) {
                                "Tippe auf 'Einstempeln' oder halte deinen RFID-Tag an das Smartphone."
                            } else "Tippe auf 'Einstempeln'."
                        )
                    }
                }
            }
        } else {
            items(state.todayAbsences, key = { "absence_${it.id}" }) { absence ->
                AbsenceCard(absence, state.todayAbsences, state.schedule, onDelete = { entryEdit.absenceToDelete = absence })
            }
            items(todaySessions, key = { it.id }) { session ->
                WorkSessionCard(
                    session = session,
                    locations = locations,
                    roadDistances = roadDistances,
                    roundingMode = period.roundingMode,
                    onEdit = { entryEdit.edit(it) },
                    onDelete = { entryEdit.toDelete = it },
                    isLocating = session.id in state.locatingIds
                )
            }
        }
    }

    // The position was found and work has already started
    state.transportQuestion?.let { session ->
        TransportSelectionDialog(
            workplaceName = locations.firstOrNull { it.id == session.locationId }?.name.orEmpty(),
            onDismiss = { onAnswerTransport(session, null) },
            onSelectTransport = { onAnswerTransport(session, it) }
        )
    }

    // Modal when user starts work from a location other than home
    activeLocations.firstOrNull { it.id == transportPromptLocationId }?.let { location ->
        TransportSelectionDialog(
            workplaceName = location.name,
            onDismiss = { transportPromptLocationId = null },
            onSelectTransport = { transport ->
                transportPromptLocationId = null
                onStartWork(location, transport)
            }
        )
    }

    if (showRfidDialog) {
        RfidTestDialog(
            registeredUid = tagUids.firstOrNull().orEmpty(),
            onDismiss = { showRfidDialog = false },
            onSimulateScan = { uid ->
                onSimulateRfid(uid)
                showRfidDialog = false
            }
        )
    }

    EntryEditDialogs(entryEdit, state.sessions, locations, onUpdateSession, onDeleteSession, onDeleteAbsence)
}

/** Date, target and recorded time of today in one card. Absences count as recorded, too. */
@Composable
private fun TodaySummaryCard(
    today: String,
    workedTime: WorkedTime,
    creditedMinutes: Int,
    period: WorkPeriod,
    onOpenRfidDialog: () -> Unit
) {
    val recorded = workedTime + WorkedTime(creditedMinutes, creditedMinutes)
    val isRounded = period.roundingMode != RoundingMode.EXACT

    AppCard(modifier = Modifier.testTag("today_summary_card"), spacing = 8.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = TimeUtils.formatDateWithWeekday(today),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                HintText(period.roundingMode.displayName)
            }
            IconButton(
                onClick = onOpenRfidDialog,
                modifier = Modifier.testTag("open_rfid_dialog_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Sensors,
                    contentDescription = "RFID Test / Scan",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            SummaryValue("Erfasst", TimeUtils.formatDuration(recorded.netMinutes), Modifier.weight(1f))
            if (isRounded) {
                SummaryValue(
                    "Gerundet",
                    TimeUtils.formatDecimalHours(recorded.roundedHours),
                    Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            SummaryValue(
                "Soll / Tag",
                TimeUtils.formatDecimalHours(period.dailyTargetHours),
                Modifier.weight(1f)
            )
        }
        if (creditedMinutes > 0) {
            HintText("davon Abwesenheit: ${TimeUtils.formatDuration(creditedMinutes)}", Modifier.testTag("credited_today"))
        }
    }
}

@Composable
private fun SummaryValue(label: String, value: String, modifier: Modifier, color: Color = Color.Unspecified) {
    Column(modifier = modifier.semantics(mergeDescendants = true) {}) {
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
