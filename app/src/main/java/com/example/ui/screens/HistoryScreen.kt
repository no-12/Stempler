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
import com.example.data.model.WorkLocation
import com.example.data.model.WorkSession
import com.example.ui.components.DeleteSessionDialog
import com.example.ui.components.EditSessionDialog
import com.example.ui.components.ManualSessionDialog
import com.example.ui.components.WorkSessionCard
import com.example.util.TimeUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    sessions: List<WorkSession>,
    locations: List<WorkLocation>,
    profile: UserProfile,
    onUpdateSession: (WorkSession) -> Unit,
    onDeleteSession: (Long) -> Unit,
    onManualAdd: (date: String, startMillis: Long, endMillis: Long, pauseMinutes: Int, workplace: String, transportation: String?, notes: String) -> Unit
) {
    var sessionToEdit by remember { mutableStateOf<WorkSession?>(null) }
    var sessionToDelete by remember { mutableStateOf<WorkSession?>(null) }
    var showManualAddDialog by remember { mutableStateOf(false) }

    val availableLocationNames = remember(locations) {
        if (locations.isEmpty()) listOf("Office", "Home") else locations.map { it.name }
    }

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
                            WorkSessionCard(
                                session = session,
                                locations = locations,
                                roundingMode = profile.roundingMode,
                                onEdit = { sessionToEdit = it },
                                onDelete = { sessionToDelete = it }
                            )
                        }
                    }
                }
            }
        }
    }

    if (sessionToEdit != null) {
        EditSessionDialog(
            session = sessionToEdit!!,
            availableLocations = availableLocationNames,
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

    if (showManualAddDialog) {
        ManualSessionDialog(
            initialWorkplace = availableLocationNames.firstOrNull() ?: "Office",
            availableLocations = availableLocationNames,
            onDismiss = { showManualAddDialog = false },
            onSave = { date, start, end, pause, place, transport, notes ->
                onManualAdd(date, start, end, pause, place, transport, notes)
                showManualAddDialog = false
            }
        )
    }
}
