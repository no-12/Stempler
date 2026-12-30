package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.RoundingMode
import com.example.data.model.UserProfile
import com.example.data.model.RoadDistance
import com.example.data.model.WorkLocation
import com.example.data.model.WorkPeriod
import com.example.data.model.WorkSession
import com.example.data.model.registeredTags
import com.example.ui.components.DeleteSessionDialog
import com.example.ui.components.EditSessionDialog
import com.example.ui.components.ManualSessionDialog
import com.example.ui.components.RfidTestDialog
import com.example.ui.components.TransportSelectionDialog
import com.example.ui.components.WorkSessionCard
import com.example.util.TimeUtils
import com.example.util.WorkSchedule
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeTrackingScreen(
    activeSession: WorkSession?,
    liveDurationSeconds: Long,
    profile: UserProfile,
    schedule: WorkSchedule,
    locations: List<WorkLocation>,
    roadDistances: List<RoadDistance>,
    today: String,
    todaySessions: List<WorkSession>,
    suggestedLocationId: Long?,
    onStartWork: (location: WorkLocation, transportation: String?) -> Unit,
    onPauseWork: () -> Unit,
    onResumeWork: () -> Unit,
    onStopWork: () -> Unit,
    onSimulateRfid: (String) -> Unit,
    onManualAdd: (WorkSession) -> Unit,
    onUpdateSession: (WorkSession) -> Unit,
    onDeleteSession: (Long) -> Unit,
    onRefreshLocation: () -> Unit
) {
    val period = schedule.settingsAt(today)
    // A manual choice wins over suggestions that arrive later
    var chosenLocationId by remember { mutableStateOf<Long?>(null) }
    val activeLocations = locations.filter { !it.isArchived }
    // Null only until the locations are loaded
    val suggestedLocation = activeLocations.firstOrNull { it.id == suggestedLocationId }
        ?: activeLocations.firstOrNull { !it.isHome }
        ?: activeLocations.firstOrNull()
    val selectedLocation = activeLocations.firstOrNull { it.id == chosenLocationId } ?: suggestedLocation
    val tagUids = registeredTags(profile, locations)
    // Calculated here because liveDurationSeconds recomposes this every second, so that a running
    // session keeps counting. The card itself would be skipped as long as the list is the same.
    val netMinutesToday = todaySessions.map { TimeUtils.calculateNetMinutes(it) }
    var showManualDialog by remember { mutableStateOf(false) }
    var showRfidDialog by remember { mutableStateOf(false) }
    var showTransportPrompt by remember { mutableStateOf(false) }
    var sessionToEdit by remember { mutableStateOf<WorkSession?>(null) }
    var sessionToDelete by remember { mutableStateOf<WorkSession?>(null) }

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
                netMinutes = netMinutesToday,
                period = period,
                onOpenRfidDialog = { showRfidDialog = true }
            )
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
                    Surface(
                        shape = CircleShape,
                        color = when {
                            isRunning -> MaterialTheme.colorScheme.primary
                            isPaused -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.outlineVariant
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
                                tint = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.size(16.dp)
                            )
                            val statusPlace = locations.firstOrNull { it.id == activeSession?.locationId }?.name.orEmpty()
                            val transportTag = if (!activeSession?.transportation.isNullOrBlank()) {
                                " (${TimeUtils.getTransportEmoji(activeSession?.transportation)} ${activeSession?.transportation})"
                            } else ""
                            Text(
                                text = when {
                                    isRunning -> "Arbeit läuft: $statusPlace$transportTag"
                                    isPaused -> "Pause läuft"
                                    else -> "Nicht eingestempelt"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.surface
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
                                    text = "Vorschlag per Standort: ${suggestedLocation?.name.orEmpty()}",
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
                                        showTransportPrompt = true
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Heute erfasste Zeiten",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                TextButton(
                    onClick = { showManualDialog = true },
                    modifier = Modifier.testTag("manual_add_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Eintragen")
                }
            }
        }

        if (todaySessions.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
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
                        Text(
                            text = if (tagUids.isNotEmpty()) {
                                "Tippe auf 'Einstempeln' oder halte deinen RFID-Tag an das Smartphone."
                            } else "Tippe auf 'Einstempeln'.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(todaySessions, key = { it.id }) { session ->
                WorkSessionCard(
                    session = session,
                    locations = locations,
                    roadDistances = roadDistances,
                    roundingMode = period.roundingMode,
                    onEdit = { sessionToEdit = it },
                    onDelete = { sessionToDelete = it }
                )
            }
        }
    }

    // Modal when user starts work from a location other than home
    if (showTransportPrompt && selectedLocation != null) {
        TransportSelectionDialog(
            workplaceName = selectedLocation.name,
            onDismiss = { showTransportPrompt = false },
            onSelectTransport = { transport ->
                showTransportPrompt = false
                onStartWork(selectedLocation, transport)
            }
        )
    }

    if (showManualDialog && suggestedLocation != null) {
        ManualSessionDialog(
            initialLocationId = suggestedLocation.id,
            defaultTransportation = profile.defaultTransportation,
            locations = locations,
            schedule = schedule,
            onDismiss = { showManualDialog = false },
            onSave = {
                onManualAdd(it)
                showManualDialog = false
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

    if (sessionToEdit != null) {
        EditSessionDialog(
            session = sessionToEdit!!,
            locations = locations,
            schedule = schedule,
            onDismiss = { sessionToEdit = null },
            onSave = { updated ->
                onUpdateSession(updated)
                sessionToEdit = null
            }
        )
    }

    if (sessionToDelete != null) {
        DeleteSessionDialog(
            onConfirm = {
                sessionToDelete?.let { onDeleteSession(it.id) }
                sessionToDelete = null
            },
            onDismiss = { sessionToDelete = null }
        )
    }
}

/** Date, target and recorded time of today in one card. */
@Composable
private fun TodaySummaryCard(
    today: String,
    netMinutes: List<Int>, // per session
    period: WorkPeriod,
    onOpenRfidDialog: () -> Unit
) {
    val isRounded = period.roundingMode != RoundingMode.EXACT

    Card(
        modifier = Modifier.fillMaxWidth().testTag("today_summary_card"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${TimeUtils.getDayOfWeekDisplay(today)}, ${TimeUtils.formatDateDisplay(today)}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = period.roundingMode.displayName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                SummaryValue("Erfasst", TimeUtils.formatDuration(netMinutes.sum()), Modifier.weight(1f))
                if (isRounded) {
                    val rounded = netMinutes.sumOf { TimeUtils.roundMinutes(it, period.roundingMode) }
                    SummaryValue(
                        "Gerundet",
                        TimeUtils.formatDecimalHours(rounded / 60.0),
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
