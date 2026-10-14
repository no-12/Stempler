package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.WorkSession
import com.example.util.TimeUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditSessionDialog(
    session: WorkSession,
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
    var notes by remember { mutableStateOf(session.notes) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val workplaceOptions = listOf("Büro", "Home Office", "Kunde", "Unterwegs")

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

                Text("Arbeitsstätte:", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    workplaceOptions.forEach { option ->
                        FilterChip(
                            selected = workplace == option,
                            onClick = { workplace = option },
                            label = { Text(option) },
                            modifier = Modifier.testTag("edit_chip_$option")
                        )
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
    onDismiss: () -> Unit,
    onSave: (date: String, startMillis: Long, endMillis: Long, pauseMinutes: Int, workplace: String, notes: String) -> Unit
) {
    val todayDateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    var dateStr by remember { mutableStateOf(todayDateStr) }
    var startTimeStr by remember { mutableStateOf("08:00") }
    var endTimeStr by remember { mutableStateOf("16:30") }
    var pauseMinutesStr by remember { mutableStateOf("30") }
    var workplace by remember { mutableStateOf(initialWorkplace) }
    var notes by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val workplaceOptions = listOf("Büro", "Home Office", "Kunde", "Unterwegs")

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

                Text("Arbeitsstätte:", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    workplaceOptions.forEach { option ->
                        FilterChip(
                            selected = workplace == option,
                            onClick = { workplace = option },
                            label = { Text(option) },
                            modifier = Modifier.testTag("manual_chip_$option")
                        )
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
                        onSave(dateStr, startParsed.time, endParsed.time, pauses, workplace, notes)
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
