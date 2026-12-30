package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.CommuteTrips
import com.example.data.model.TransportOptions
import com.example.data.model.WorkLocation
import com.example.data.model.WorkSession
import com.example.data.model.currentHome
import com.example.util.SessionInput
import com.example.util.TimeUtils
import com.example.util.WorkBalance
import com.example.util.WorkSchedule
import com.example.util.parseDecimal

@Composable
fun EditSessionDialog(
    session: WorkSession,
    locations: List<WorkLocation>,
    schedule: WorkSchedule,
    onDismiss: () -> Unit,
    onSave: (WorkSession) -> Unit
) {
    SessionFormDialog(
        title = "Arbeitszeit bearbeiten",
        tagPrefix = "edit",
        saveTag = "save_edit_session_button",
        saveLabel = "Speichern",
        initialInput = remember(session) { SessionInput.from(session) },
        initial = session,
        dateEditable = false,
        locations = locations,
        schedule = schedule,
        onDismiss = onDismiss,
        onSave = { input, edited -> onSave(input.applyTo(edited)) }
    )
}

@Composable
fun ManualSessionDialog(
    initialLocationId: Long,
    defaultTransportation: String,
    locations: List<WorkLocation>,
    schedule: WorkSchedule,
    initialDate: String = WorkBalance.today(),
    onDismiss: () -> Unit,
    onSave: (WorkSession) -> Unit
) {
    SessionFormDialog(
        title = "Arbeitszeit eintragen",
        tagPrefix = "manual",
        saveTag = "save_manual_session_button",
        saveLabel = "Eintragen",
        initialInput = remember {
            SessionInput(initialDate, "08:00", null, "16:30", "30")
        },
        initial = WorkSession(
            date = initialDate, startTimeMillis = 0, locationId = initialLocationId, transportation = defaultTransportation
        ),
        dateEditable = true,
        locations = locations,
        schedule = schedule,
        onDismiss = onDismiss,
        onSave = { input, edited ->
            onSave(
                input.toSession(edited.locationId).copy(
                    homeId = edited.homeId,
                    transportation = edited.transportation,
                    commuteTrips = edited.commuteTrips,
                    drivenKm = edited.drivenKm,
                    notes = edited.notes
                )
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
    initial: WorkSession, // everything but the times
    dateEditable: Boolean,
    locations: List<WorkLocation>,
    schedule: WorkSchedule,
    onDismiss: () -> Unit,
    onSave: (input: SessionInput, edited: WorkSession) -> Unit
) {
    var input by remember { mutableStateOf(initialInput) }
    var locationId by remember { mutableStateOf(initial.locationId) }
    var homeId by remember { mutableStateOf(initial.homeId ?: locations.currentHome()?.id) }
    var transportation by remember { mutableStateOf(initial.transportation) }
    var tripsDiffer by remember { mutableStateOf(initial.commuteTrips != null || initial.drivenKm != null) }
    var commuteTrips by remember { mutableStateOf(initial.commuteTrips) }
    var drivenKm by remember { mutableStateOf(initial.drivenKm?.let { TimeUtils.formatKm(it) }.orEmpty()) }
    var notes by remember { mutableStateOf(initial.notes) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val isHome = locations.firstOrNull { it.id == locationId }?.isHome == true
    // The way to the primary workplace is always the shortest one, whatever was driven
    val canEnterKm = schedule.settingsAt(input.date).primaryWorkplaceId != locationId
    // Previous homes stay selectable for entries from the time before moving
    val homes = locations.filter { it.isHome }
    val locationOptions = locations.filter { !it.isArchived || it.isHome || it.id == initial.locationId }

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
                            // ISO dates can be compared as text
                            input = input.copy(date = date, endDate = input.endDate?.takeIf { it > date })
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
                    EndDateField(
                        label = "Enddatum (optional)",
                        startDate = input.date,
                        endDate = input.endDate,
                        onEndDateChange = { input = input.copy(endDate = it) },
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
                    locationOptions.forEach { option ->
                        FilterChip(
                            selected = locationId == option.id,
                            onClick = { locationId = option.id },
                            label = { Text(option.label) },
                            modifier = Modifier.testTag("${tagPrefix}_chip_${option.label}")
                        )
                    }
                }

                if (!isHome && homes.size > 1) {
                    Text("Zuhause (für die Entfernung):", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        homes.forEach { home ->
                            FilterChip(
                                selected = homeId == home.id,
                                onClick = { homeId = home.id },
                                label = { Text(home.label) },
                                modifier = Modifier.testTag("${tagPrefix}_home_${home.label}")
                            )
                        }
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

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(value = tripsDiffer, role = Role.Checkbox, onValueChange = { tripsDiffer = it })
                            .testTag("${tagPrefix}_trips_differ")
                    ) {
                        Checkbox(checked = tripsDiffer, onCheckedChange = null)
                        Text(
                            "Weg weicht ab",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 8.dp)
                        )
                    }
                    if (tripsDiffer) {
                        Text("Weg zwischen Zuhause und Arbeitsort:", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            (listOf(null) + CommuteTrips.entries).forEach { trips ->
                                FilterChip(
                                    selected = commuteTrips == trips,
                                    onClick = { commuteTrips = trips },
                                    label = { Text(trips?.label ?: "Hin und zurück") },
                                    modifier = Modifier.testTag("${tagPrefix}_trips_${trips?.name ?: "BOTH"}")
                                )
                            }
                        }
                        if (canEnterKm) {
                            OutlinedTextField(
                                value = drivenKm,
                                onValueChange = { drivenKm = it },
                                label = { Text("Gefahrene Kilometer (optional)") },
                                supportingText = { Text("Alle Fahrten zu diesem Ort und zurück zusammen. Sie ersetzen die Strecke ab Zuhause.") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_driven_km_input")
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
                    val differs = tripsDiffer && !isHome
                    val kmText = drivenKm.takeIf { differs && canEnterKm && it.isNotBlank() }
                    val km = kmText?.let(::parseDecimal)?.takeIf { it > 0 }
                    errorMessage = input.validate()
                        ?: if (kmText != null && km == null) "Kilometer bitte als Zahl angeben (z. B. 41,6)" else null
                    if (errorMessage == null) {
                        onSave(
                            input,
                            initial.copy(
                                locationId = locationId,
                                homeId = homeId.takeIf { !isHome },
                                transportation = transportation.takeIf { !isHome },
                                commuteTrips = commuteTrips.takeIf { differs },
                                drivenKm = km,
                                notes = notes
                            )
                        )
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
