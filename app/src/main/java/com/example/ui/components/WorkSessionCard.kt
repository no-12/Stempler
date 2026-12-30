package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CommuteTrips
import com.example.data.model.RoadDistance
import com.example.data.model.RoundingMode
import com.example.data.model.WorkLocation
import com.example.data.model.WorkSession
import com.example.data.model.commuteDistance
import com.example.util.TimeUtils

/**
 * Shared card component for displaying and editing recorded work sessions.
 * Used identically in both the punch clock view (Stempeluhr) and the history view (Historie).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkSessionCard(
    session: WorkSession,
    locations: List<WorkLocation>,
    roadDistances: List<RoadDistance>,
    roundingMode: RoundingMode,
    onEdit: (WorkSession) -> Unit,
    onDelete: (WorkSession) -> Unit,
    modifier: Modifier = Modifier
) {
    val netMin = TimeUtils.calculateNetMinutes(session)
    val roundedMin = TimeUtils.roundMinutes(netMin, roundingMode)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("session_card_${session.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp).align(Alignment.CenterVertically)
                    )
                    Text(
                        text = locations.firstOrNull { it.id == session.locationId }?.name.orEmpty(),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    val distanceText = session.drivenKm?.let { "${TimeUtils.formatKm(it)} km gefahren" }
                        ?: locations.commuteDistance(session, roadDistances)
                            ?.takeIf { session.commuteTrips != CommuteTrips.NONE }?.let { TimeUtils.formatDistance(it) }
                    listOfNotNull(distanceText, session.commuteTrips?.label).forEach {
                        Badge(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        ) {
                            Text(text = it, fontSize = 10.sp)
                        }
                    }
                    if (!session.transportation.isNullOrBlank()) {
                        Badge(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        ) {
                            Text(
                                text = "${TimeUtils.getTransportEmoji(session.transportation)} ${session.transportation}",
                                fontSize = 10.sp
                            )
                        }
                    }
                    if (session.triggeredByTagUid != null) {
                        Badge(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        ) {
                            Text("RFID", fontSize = 10.sp)
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onEdit(session) },
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("edit_session_btn_${session.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Bearbeiten",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { onDelete(session) },
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("delete_session_btn_${session.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Löschen",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    val startFormatted = TimeUtils.formatTime(session.startTimeMillis)
                    val endFormatted = session.endTimeMillis?.let { TimeUtils.formatTime(it) } ?: "läuft..."
                    Text(
                        text = "Zeit: $startFormatted – $endFormatted",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Pause: ${session.pauseDurationMinutes} Min.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (session.notes.isNotBlank()) {
                        Text(
                            text = "Notiz: ${session.notes}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = TimeUtils.formatDuration(netMin),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Gerundet: ${TimeUtils.formatDecimalHours(roundedMin / 60.0)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
