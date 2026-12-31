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
import net.no_12.stempler.location.SuggestionBasis
import net.no_12.stempler.ui.components.EstimatedEndCard
import net.no_12.stempler.ui.components.ForgottenWorkCard
import net.no_12.stempler.ui.components.RfidTestDialog
import net.no_12.stempler.ui.components.TransportSelectionDialog
import net.no_12.stempler.ui.components.WorkSessionCard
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
    onStartWork: (location: WorkLocation, transportation: Transport?) -> Unit,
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
    // A manual choice wins over suggestions that arrive later
    var chosenLocationId by rememberSaveable { mutableStateOf<Long?>(null) }
    val activeLocations = locations.filter { !it.isArchived }
    val suggestedLocation = activeLocations.firstOrNull { it.id == suggestion?.locationId }
        ?: activeLocations.firstOrNull { !it.isHome }
        ?: activeLocations.firstOrNull()
    val selectedLocation = activeLocations.firstOrNull { it.id == chosenLocationId } ?: suggestedLocation
    val tagUids = registeredTags(profile, locations)
    // Calculated here because liveDurationSeconds recomposes this every second, so that a running
    // session keeps counting. The card itself would be skipped as long as the list is the same.
    val workedToday = todaySessions.workedTime(period.roundingMode)
    var showRfidDialog by rememberSaveable { mutableStateOf(false) }
    // The place is fixed when clocking in was tapped, a suggestion that arrives later must not change it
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
                onEdit = { entryEdit.toEdit = session },
                onConfirm = { onUpdateSession(session, session.copy(isEndEstimated = false)) }
            )
        }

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
                                    isRunning -> Icons.Default.PlayArrow
                                    isPaused -> Icons.Default.Pause
                                    else -> Icons.Outlined.Timer
                                },
                                contentDescription = null,
                                tint = badgeContent,
                                modifier = Modifier.size(16.dp)
                            )
                            val statusPlace = locations.firstOrNull { it.id == activeSession?.locationId }
                                ?.nameWith(activeSession?.transportation).orEmpty()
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
                                Icon(
                                    imageVector = Icons.Default.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = (if (suggestion?.basis == SuggestionBasis.POSITION) "Vorschlag per Standort: " else "Vorschlag: ") +
                                        suggestedLocation?.name.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium
                                )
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

                            if (suggestion?.basis == SuggestionBasis.NO_PERMISSION) {
                                TextButton(
                                    onClick = onRefreshLocation,
                                    modifier = Modifier.testTag("allow_location_button")
                                ) { Text("Standort für Vorschläge freigeben") }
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
                                        selected = selectedLocation?.id == place.id,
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
                                    if (selectedLocation == null) return@Button
                                    // If NOT working from home, prompt for transportation!
                                    if (!selectedLocation.isHome) {
                                        transportPromptLocationId = selectedLocation.id
                                    } else {
                                        onStartWork(selectedLocation, null)
                                    }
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
                    onEdit = { entryEdit.toEdit = it },
                    onDelete = { entryEdit.toDelete = it }
                )
            }
        }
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
