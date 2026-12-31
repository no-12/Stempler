package net.no_12.stempler.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.no_12.stempler.data.model.UNKNOWN_PLACE
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.location.DevicePlace
import net.no_12.stempler.ui.screens.TimeTrackingUiState
import net.no_12.stempler.ui.theme.LocalShowPlaceWarnings
import net.no_12.stempler.util.TimeUtils
import java.util.Locale

/**
 * Shows whether work is running and for how long. From here the user clocks in and out and takes breaks.
 *
 * @param liveDurationSeconds working time of the running session
 * @param chosenLocationId chosen by the user before clocking in, wins over the position. Null to use the position.
 */
@Composable
fun StopwatchCard(
    state: TimeTrackingUiState,
    liveDurationSeconds: Long,
    chosenLocationId: Long?,
    onChooseLocation: (Long?) -> Unit,
    onRefreshLocation: () -> Unit,
    onStartWork: (chosen: WorkLocation?) -> Unit,
    onPauseWork: () -> Unit,
    onResumeWork: () -> Unit,
    onStopWork: () -> Unit
) {
    val session = state.activeSession
    val isRunning = session != null && session.currentPauseStartMillis == null
    val activeLocations = state.locations.filter { !it.isArchived }
    val chosenLocation = activeLocations.firstOrNull { it.id == chosenLocationId }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .scale(pulseScale(isRunning)),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isRunning -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                session != null -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
                else -> MaterialTheme.colorScheme.surface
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
            StatusBadge(session, state.locations, isLocating = session != null && session.id in state.locatingIds)
            LiveTimer(liveDurationSeconds)
            if (session == null) {
                PlaceChoice(activeLocations, chosenLocation, state.suggestion, onChooseLocation, onRefreshLocation)
                StartButton(onClick = { onStartWork(chosenLocation) })
            } else {
                SessionDetails(session)
                RunningButtons(isPaused = !isRunning, onPauseWork, onResumeWork, onStopWork)
            }
        }
    }
}

/** Grows and shrinks a little while work is running. */
@Composable
private fun pulseScale(isRunning: Boolean): Float {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val scale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (isRunning) 1.04f else 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )
    return scale
}

/** @param session the running one, null if the user is not clocked in */
@Composable
private fun StatusBadge(session: WorkSession?, locations: List<WorkLocation>, isLocating: Boolean) {
    val isRunning = session != null && session.currentPauseStartMillis == null
    val isPaused = session != null && !isRunning
    val isPlaceWarning = LocalShowPlaceWarnings.current && session != null && session.locationId == null && !isLocating
    val badgeContent = if (session != null) MaterialTheme.colorScheme.surface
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
            val statusPlace = locations.firstOrNull { it.id == session?.locationId }
                ?.nameWith(session?.transportation)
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
}

@Composable
private fun LiveTimer(durationSeconds: Long) {
    val hours = durationSeconds / 3600
    val minutes = (durationSeconds % 3600) / 60
    val seconds = durationSeconds % 60
    Text(
        text = String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, seconds),
        fontFamily = FontFamily.Monospace,
        fontSize = 44.sp,
        fontWeight = FontWeight.ExtraBold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag("live_timer_text")
    )
}

/**
 * The place where work is about to start: found with the position or chosen by the user.
 *
 * @param locations those that can be chosen
 * @param onChoose null to use the position again
 */
@Composable
private fun PlaceChoice(
    locations: List<WorkLocation>,
    chosenLocation: WorkLocation?,
    suggestion: DevicePlace?,
    onChoose: (Long?) -> Unit,
    onRefreshLocation: () -> Unit
) {
    val foundLocation = locations.firstOrNull { it.id == (suggestion as? DevicePlace.Known)?.location?.id }
    val isPlaceMissing = chosenLocation == null && suggestion is DevicePlace.Unknown
    // Before any position is set up it is no problem that the place is unknown
    val undetectable = locations.filter { it.latitude == null || it.longitude == null }
    val isDetectionSetUp = undetectable.size < locations.size

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (isPlaceMissing && isDetectionSetUp) {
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
                        ?: if (isPlaceMissing) "Arbeitsort wählen" else LOCATING_TEXT,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }
            if (isDetectionSetUp) IconButton(
                onClick = {
                    onChoose(null)
                    onRefreshLocation()
                },
                modifier = Modifier.size(40.dp).testTag("refresh_location_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Standort aktualisieren",
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (isPlaceMissing && !isDetectionSetUp) {
            HintText(
                "Soll die App ihn selbst erkennen, lege in den Einstellungen unter „Arbeitsorte“ die Standorte fest.",
                Modifier.testTag("detection_hint"),
                TextAlign.Center
            )
        } else if (chosenLocation == null && suggestion is DevicePlace.Unknown) {
            HintText("${suggestion.reason}. Du kannst den Ort selbst wählen.", textAlign = TextAlign.Center)
            if (undetectable.isNotEmpty()) HintText(
                "Ohne Koordinaten in den Einstellungen nicht erkennbar: ${undetectable.joinToString { it.name }}",
                Modifier.testTag("undetectable_locations"),
                TextAlign.Center
            )
        }
        if (suggestion == DevicePlace.Unknown.NO_PERMISSION && isDetectionSetUp) {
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
            locations.forEach { place ->
                FilterChip(
                    selected = (chosenLocation ?: foundLocation)?.id == place.id,
                    onClick = { onChoose(place.id) },
                    label = { Text(place.name, fontSize = 12.sp) },
                    modifier = Modifier.testTag("select_workplace_${place.name}")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionDetails(session: WorkSession) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)) {
        Text(
            text = "Start: ${TimeUtils.formatTime(session.startTimeMillis)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "Pause: ${TimeUtils.formatPause(session.pauseDurationSeconds)} min",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun StartButton(onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .testTag("start_work_button"),
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
        shape = RoundedCornerShape(16.dp)
    ) {
        Icon(Icons.Default.PlayArrow, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text("EINSTEMPELN", fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

/** Below each other if a large font needs the width. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RunningButtons(isPaused: Boolean, onPause: () -> Unit, onResume: () -> Unit, onStop: () -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isPaused) {
            FilledTonalButton(
                onClick = onResume,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .testTag("resume_work_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Weiter")
            }
        } else {
            OutlinedButton(
                onClick = onPause,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .testTag("pause_work_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.Pause, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Pause")
            }
        }

        Button(
            onClick = onStop,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 52.dp)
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
