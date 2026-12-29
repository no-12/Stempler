package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.TransportOptions
import com.example.data.model.WorkLocation
import com.example.data.model.WorkSession
import com.example.util.SessionInput
import com.example.util.TimeUtils
import com.example.util.WorkBalance

@Composable
fun EditSessionDialog(
    session: WorkSession,
    locations: List<WorkLocation>,
    onDismiss: () -> Unit,
    onSave: (WorkSession) -> Unit
) {
    SessionFormDialog(
        title = "Arbeitszeit bearbeiten",
        tagPrefix = "edit",
        saveTag = "save_edit_session_button",
        saveLabel = "Speichern",
        initialInput = remember(session) { SessionInput.from(session) },
        initialWorkplace = session.workplace,
        initialTransportation = session.transportation,
        initialNotes = session.notes,
        dateEditable = false,
        locations = locations,
        onDismiss = onDismiss,
        onSave = { input, workplace, transportation, notes ->
            onSave(
                input.applyTo(session).copy(
                    workplace = workplace,
                    transportation = transportation,
                    notes = notes
                )
            )
        }
    )
}

@Composable
fun ManualSessionDialog(
    initialWorkplace: String,
    defaultTransportation: String,
    locations: List<WorkLocation>,
    initialDate: String = WorkBalance.today(),
    onDismiss: () -> Unit,
    onSave: (date: String, startMillis: Long, endMillis: Long, pauseMinutes: Int, workplace: String, transportation: String?, notes: String) -> Unit
) {
    SessionFormDialog(
        title = "Arbeitszeit nachtragen",
        tagPrefix = "manual",
        saveTag = "save_manual_session_button",
        saveLabel = "Eintragen",
        initialInput = remember {
            SessionInput(initialDate, "08:00", initialDate, "16:30", "30")
        },
        initialWorkplace = initialWorkplace,
        initialTransportation = defaultTransportation,
        initialNotes = "",
        dateEditable = true,
        locations = locations,
        onDismiss = onDismiss,
        onSave = { input, workplace, transportation, notes ->
            val session = input.toSession()
            onSave(
                session.date,
                session.startTimeMillis,
                checkNotNull(session.endTimeMillis),
                session.pauseDurationMinutes,
                workplace,
                transportation,
                notes
            )
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionFormDialog(
    title: String,
    tagPrefix: String,
    saveTag: String,
    saveLabel: String,
    initialInput: SessionInput,
    initialWorkplace: String,
    initialTransportation: String?,
    initialNotes: String,
    dateEditable: Boolean,
    locations: List<WorkLocation>,
    onDismiss: () -> Unit,
    onSave: (input: SessionInput, workplace: String, transportation: String?, notes: String) -> Unit
) {
    var input by remember { mutableStateOf(initialInput) }
    var workplace by remember { mutableStateOf(initialWorkplace) }
    var transportation by remember { mutableStateOf(initialTransportation) }
    var notes by remember { mutableStateOf(initialNotes) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val isHome = TimeUtils.isHomeWorkplace(workplace, locations)
    val workplaceOptions = remember(locations) { (locations.map { it.name } + initialWorkplace).distinct() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (dateEditable) {
                    DateField(
                        label = "Datum",
                        date = input.date,
                        onDateChange = { date ->
                            // Keep the end on the same day unless the user chose another one
                            val endDate = if (input.endDate == input.date) date else input.endDate
                            input = input.copy(date = date, endDate = endDate)
                        },
                        modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_date_input")
                    )
                } else {
                    Text(
                        text = "Datum: ${TimeUtils.formatDateDisplay(input.date)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                TimeField(
                    label = "Startzeit",
                    time = input.startTime,
                    onTimeChange = { input = input.copy(startTime = it) },
                    modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_start_time_input")
                )
                TimeField(
                    label = "Endzeit",
                    time = input.endTime,
                    onTimeChange = { input = input.copy(endTime = it) },
                    emptyText = "läuft…",
                    modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_end_time_input")
                )
                if (input.endTime != null) {
                    DateField(
                        label = "Enddatum",
                        date = input.endDate,
                        onDateChange = { input = input.copy(endDate = it) },
                        modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_end_date_input")
                    )
                }

                OutlinedTextField(
                    value = input.pauseMinutes,
                    onValueChange = { input = input.copy(pauseMinutes = it) },
                    label = { Text("Pausendauer (Minuten)") },
                    leadingIcon = { Icon(Icons.Default.Pause, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_pause_input")
                )

                Text("Arbeitsstätte / Location:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    workplaceOptions.forEach { option ->
                        FilterChip(
                            selected = workplace == option,
                            onClick = { workplace = option },
                            label = { Text(option) },
                            modifier = Modifier.testTag("${tagPrefix}_chip_$option")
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
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                                modifier = Modifier.testTag("${tagPrefix}_transport_$transport")
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notizen (optional)") },
                    modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_notes_input")
                )

                errorMessage?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("${tagPrefix}_error")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    errorMessage = input.validate()
                    if (errorMessage == null) {
                        onSave(input, workplace, if (isHome) null else transportation, notes)
                    }
                },
                modifier = Modifier.testTag(saveTag)
            ) {
                Text(saveLabel)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_${tagPrefix}_session_button")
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
