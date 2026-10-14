package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PedalBike
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.TransportOptions
import com.example.data.model.WorkSession
import com.example.util.TimeUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditSessionDialog(
    session: WorkSession,
    availableLocations: List<String>,
    onDismiss: () -> Unit,
    onSave: (WorkSession) -> Unit
) {
    val timeFormat = SimpleDateFormat("HH:mm", Locale.GERMAN)
    var startTimeStr by remember { mutableStateOf(timeFormat.format(Date(session.startTimeMillis))) }
    var endTimeStr by remember {
        mutableStateOf(session.endTimeMillis?.let { timeFormat.format(Date(it)) } ?: "")
    }
    var pauseMinutesStr by remember { mutableStateOf(session.pauseDurationMinutes.toString()) }
    var workplace by remember { mutableStateOf(session.workplace) }
    var transportation by remember { mutableStateOf(session.transportation ?: "Auto") }
    var notes by remember { mutableStateOf(session.notes) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val isHome = TimeUtils.isHomeWorkplace(workplace)

    val options = remember(availableLocations, workplace) {
        if (!availableLocations.contains(workplace)) {
            availableLocations + workplace
        } else {
            availableLocations
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Arbeitszeit bearbeiten") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Datum: ${TimeUtils.formatDateDisplay(session.date)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = startTimeStr,
                    onValueChange = { startTimeStr = it },
                    label = { Text("Startzeit (HH:mm)") },
                    leadingIcon = { Icon(Icons.Default.AccessTime, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_start_time_input")
                )

                OutlinedTextField(
                    value = endTimeStr,
                    onValueChange = { endTimeStr = it },
                    label = { Text("Endzeit (HH:mm)") },
                    leadingIcon = { Icon(Icons.Default.AccessTime, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_end_time_input")
                )

                OutlinedTextField(
                    value = pauseMinutesStr,
                    onValueChange = { pauseMinutesStr = it },
                    label = { Text("Pausendauer (Minuten)") },
                    leadingIcon = { Icon(Icons.Default.Pause, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_pause_input")
                )

                Text("Arbeitsstätte / Location:", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    options.forEach { option ->
                        FilterChip(
                            selected = workplace == option,
                            onClick = { workplace = option },
                            label = { Text(option) },
                            modifier = Modifier.testTag("edit_chip_$option")
                        )
                    }
                }

                // Transportmittel (nur wenn nicht von Zuhause / Home)
                if (!isHome) {
                    Text(
                        text = "Transportmittel (Anreise):",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TransportOptions.OPTIONS.forEach { transport ->
                            FilterChip(
                                selected = transportation == transport,
                                onClick = { transportation = transport },
                                label = {
                                    Text(
                                        text = "${TimeUtils.getTransportEmoji(transport)} $transport",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                },
                                modifier = Modifier.testTag("edit_transport_$transport")
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notizen / Aufgaben") },
                    modifier = Modifier.fillMaxWidth().testTag("edit_notes_input")
                )

                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    try {
                        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.GERMAN)
                        val startParsed = sdf.parse("${session.date} $startTimeStr")
                        val endParsed = if (endTimeStr.isNotBlank()) {
                            sdf.parse("${session.date} $endTimeStr")
                        } else null

                        if (startParsed == null) {
                            errorMessage = "Ungültige Startzeit (Format: HH:mm)"
                            return@Button
                        }
                        if (endParsed != null && endParsed.before(startParsed)) {
                            errorMessage = "Endzeit muss nach der Startzeit liegen"
                            return@Button
                        }

                        val pauses = pauseMinutesStr.toIntOrNull() ?: 0
                        val updated = session.copy(
                            startTimeMillis = startParsed.time,
                            endTimeMillis = endParsed?.time,
                            pauseDurationMinutes = pauses,
                            workplace = workplace,
                            transportation = if (!isHome) transportation else null,
                            notes = notes
                        )
                        onSave(updated)
                    } catch (e: Exception) {
                        errorMessage = "Fehler beim Parsen der Zeiten"
                    }
                },
                modifier = Modifier.testTag("save_edit_session_button")
            ) {
                Text("Speichern")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_edit_session_button")
            ) {
                Text("Abbrechen")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualSessionDialog(
    initialWorkplace: String,
    availableLocations: List<String>,
    onDismiss: () -> Unit,
    onSave: (date: String, startMillis: Long, endMillis: Long, pauseMinutes: Int, workplace: String, transportation: String?, notes: String) -> Unit
) {
    val todayDateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    var dateStr by remember { mutableStateOf(todayDateStr) }
    var startTimeStr by remember { mutableStateOf("08:00") }
    var endTimeStr by remember { mutableStateOf("16:30") }
    var pauseMinutesStr by remember { mutableStateOf("30") }
    var workplace by remember { mutableStateOf(initialWorkplace) }
    var transportation by remember { mutableStateOf("Auto") }
    var notes by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val isHome = TimeUtils.isHomeWorkplace(workplace)

    val options = remember(availableLocations, workplace) {
        if (!availableLocations.contains(workplace)) {
            availableLocations + workplace
        } else {
            availableLocations
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Arbeitszeit nachtragen") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = dateStr,
                    onValueChange = { dateStr = it },
                    label = { Text("Datum (JJJJ-MM-TT)") },
                    leadingIcon = { Icon(Icons.Default.CalendarToday, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("manual_date_input")
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startTimeStr,
                        onValueChange = { startTimeStr = it },
                        label = { Text("Start (HH:mm)") },
                        leadingIcon = { Icon(Icons.Default.AccessTime, contentDescription = null) },
                        modifier = Modifier.weight(1f).testTag("manual_start_time_input")
                    )
                    OutlinedTextField(
                        value = endTimeStr,
                        onValueChange = { endTimeStr = it },
                        label = { Text("Ende (HH:mm)") },
                        leadingIcon = { Icon(Icons.Default.AccessTime, contentDescription = null) },
                        modifier = Modifier.weight(1f).testTag("manual_end_time_input")
                    )
                }

                OutlinedTextField(
                    value = pauseMinutesStr,
                    onValueChange = { pauseMinutesStr = it },
                    label = { Text("Pausendauer (Minuten)") },
                    leadingIcon = { Icon(Icons.Default.Pause, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("manual_pause_input")
                )

                Text("Arbeitsstätte / Location:", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    options.forEach { option ->
                        FilterChip(
                            selected = workplace == option,
                            onClick = { workplace = option },
                            label = { Text(option) },
                            modifier = Modifier.testTag("manual_chip_$option")
                        )
                    }
                }

                // Transportmittel (nur wenn nicht von Zuhause)
                if (!isHome) {
                    Text(
                        text = "Transportmittel (Anreise):",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TransportOptions.OPTIONS.forEach { transport ->
                            FilterChip(
                                selected = transportation == transport,
                                onClick = { transportation = transport },
                                label = {
                                    Text(
                                        text = "${TimeUtils.getTransportEmoji(transport)} $transport",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                },
                                modifier = Modifier.testTag("manual_transport_$transport")
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notizen (optional)") },
                    modifier = Modifier.fillMaxWidth().testTag("manual_notes_input")
                )

                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    try {
                        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.GERMAN)
                        val startParsed = sdf.parse("$dateStr $startTimeStr")
                        val endParsed = sdf.parse("$dateStr $endTimeStr")

                        if (startParsed == null || endParsed == null) {
                            errorMessage = "Bitte gültiges Datum und Zeiten eingeben"
                            return@Button
                        }
                        if (endParsed.before(startParsed)) {
                            errorMessage = "Endzeit muss nach Startzeit liegen"
                            return@Button
                        }

                        val pauses = pauseMinutesStr.toIntOrNull() ?: 0
                        onSave(
                            dateStr,
                            startParsed.time,
                            endParsed.time,
                            pauses,
                            workplace,
                            if (!isHome) transportation else null,
                            notes
                        )
                    } catch (e: Exception) {
                        errorMessage = "Ungültiges Format"
                    }
                },
                modifier = Modifier.testTag("save_manual_session_button")
            ) {
                Text("Eintragen")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_manual_session_button")
            ) {
                Text("Abbrechen")
            }
        }
    )
}

@Composable
fun DeleteSessionDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Arbeitszeit löschen") },
        text = { Text("Möchtest du diesen Zeiteintrag wirklich unwiderruflich löschen?") },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("confirm_delete_button")
            ) {
                Text("Löschen")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_delete_button")
            ) {
                Text("Abbrechen")
            }
        }
    )
}
