package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.UserProfile
import com.example.data.model.WorkSession
import com.example.ui.components.EditSessionDialog
import com.example.ui.components.ManualSessionDialog
import com.example.util.TimeUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    sessions: List<WorkSession>,
    profile: UserProfile,
    onUpdateSession: (WorkSession) -> Unit,
    onDeleteSession: (Long) -> Unit,
    onManualAdd: (date: String, startMillis: Long, endMillis: Long, pauseMinutes: Int, workplace: String, notes: String) -> Unit
) {
    var sessionToEdit by remember { mutableStateOf<WorkSession?>(null) }
    var sessionToDelete by remember { mutableStateOf<WorkSession?>(null) }
    var showManualAddDialog by remember { mutableStateOf(false) }

    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showManualAddDialog = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Zeit nachtragen") },
                modifier = Modifier.testTag("history_fab_add")
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("history_screen")
        ) {
            // Group sessions by Date
            val groupedSessions = remember(sessions) {
                sessions.groupBy { it.date }
            }

            if (sessions.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Nfc,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = "Noch keine Arbeitszeiten vorhanden",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Tippe auf '+ Zeit nachtragen' oder starte die Stempeluhr.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    groupedSessions.forEach { (dateStr, dateSessions) ->
                        item(key = "header_$dateStr") {
                            var dayNetExact = 0
                            var dayNetRounded = 0
                            dateSessions.forEach {
                                val net = TimeUtils.calculateNetMinutes(it)
                                dayNetExact += net
                                dayNetRounded += TimeUtils.roundMinutes(net, profile.roundingMode)
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = TimeUtils.formatDateDisplay(dateStr),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val dow = TimeUtils.getDayOfWeekDisplay(dateStr)
                                    if (dow.isNotBlank()) {
                                        Text(
                                            text = dow,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Text(
                                    text = "Tag: ${TimeUtils.formatDuration(dayNetExact)} | ${TimeUtils.formatDecimalHours(dayNetRounded / 60.0)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        items(dateSessions, key = { it.id }) { session ->
                            val netMin = TimeUtils.calculateNetMinutes(session)
                            val roundedMin = TimeUtils.roundMinutes(netMin, profile.roundingMode)

                            Card(
                                modifier = Modifier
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
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.LocationOn,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = session.workplace,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (session.triggeredByTagUid != null) {
                                                Badge(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                                                    Text("RFID", fontSize = 10.sp)
                                                }
                                            }
                                        }

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = { sessionToEdit = session },
                                                modifier = Modifier.size(32.dp).testTag("edit_session_btn_${session.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Edit,
                                                    contentDescription = "Bearbeiten",
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { sessionToDelete = session },
                                                modifier = Modifier.size(32.dp).testTag("delete_session_btn_${session.id}")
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
                                        Column {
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
                    }
                }
            }
        }
    }

    if (sessionToEdit != null) {
        EditSessionDialog(
            session = sessionToEdit!!,
            onDismiss = { sessionToEdit = null },
            onSave = { updated ->
                onUpdateSession(updated)
                sessionToEdit = null
            }
        )
    }

    if (sessionToDelete != null) {
        AlertDialog(
            onDismissRequest = { sessionToDelete = null },
            title = { Text("Arbeitszeit löschen") },
            text = { Text("Möchtest du diesen Zeiteintrag wirklich unwiderruflich löschen?") },
            confirmButton = {
                Button(
                    onClick = {
                        sessionToDelete?.let { onDeleteSession(it.id) }
                        sessionToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_button")
                ) {
                    Text("Löschen")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { sessionToDelete = null },
                    modifier = Modifier.testTag("cancel_delete_button")
                ) {
                    Text("Abbrechen")
                }
            }
        )
    }

    if (showManualAddDialog) {
        ManualSessionDialog(
            initialWorkplace = profile.primaryWorkplace,
            onDismiss = { showManualAddDialog = false },
            onSave = { date, start, end, pause, place, notes ->
                onManualAdd(date, start, end, pause, place, notes)
                showManualAddDialog = false
            }
        )
    }
}
