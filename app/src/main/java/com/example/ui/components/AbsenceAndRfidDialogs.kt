package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.Absence
import com.example.data.model.AbsenceType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddAbsenceDialog(
    onDismiss: () -> Unit,
    onSave: (Absence) -> Unit
) {
    val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    var startDate by remember { mutableStateOf(today) }
    var endDate by remember { mutableStateOf(today) }
    var type by remember { mutableStateOf(AbsenceType.URLAUB) }
    var isHalfDay by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Abwesenheit eintragen") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Art der Abwesenheit:", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AbsenceType.values().forEach { option ->
                        FilterChip(
                            selected = type == option,
                            onClick = { type = option },
                            label = { Text(option.displayName) },
                            modifier = Modifier.testTag("absence_type_${option.name}")
                        )
                    }
                }

                OutlinedTextField(
                    value = startDate,
                    onValueChange = { startDate = it },
                    label = { Text("Von Datum (JJJJ-MM-TT)") },
                    leadingIcon = { Icon(Icons.Default.CalendarMonth, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("absence_start_date_input")
                )

                OutlinedTextField(
                    value = endDate,
                    onValueChange = { endDate = it },
                    label = { Text("Bis Datum (JJJJ-MM-TT)") },
                    leadingIcon = { Icon(Icons.Default.CalendarMonth, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("absence_end_date_input")
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = isHalfDay,
                        onCheckedChange = { isHalfDay = it },
                        modifier = Modifier.testTag("absence_half_day_checkbox")
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Halber Tag (0,5 Tage)")
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notiz / Attest-Vermerk") },
                    modifier = Modifier.fillMaxWidth().testTag("absence_notes_input")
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
                        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                        val s = sdf.parse(startDate)
                        val e = sdf.parse(endDate)
                        if (s == null || e == null) {
                            errorMessage = "Ungültiges Datumsformat"
                            return@Button
                        }
                        if (e.before(s)) {
                            errorMessage = "Enddatum darf nicht vor Startdatum liegen"
                            return@Button
                        }
                        onSave(
                            Absence(
                                startDate = startDate,
                                endDate = endDate,
                                type = type,
                                isHalfDay = isHalfDay,
                                notes = notes
                            )
                        )
                    } catch (ex: Exception) {
                        errorMessage = "Fehler bei der Datumseingabe"
                    }
                },
                modifier = Modifier.testTag("save_absence_button")
            ) {
                Text("Speichern")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_absence_button")
            ) {
                Text("Abbrechen")
            }
        }
    )
}

@Composable
fun RfidTestDialog(
    registeredUid: String,
    onDismiss: () -> Unit,
    onSimulateScan: (String) -> Unit
) {
    var customUid by remember { mutableStateOf(registeredUid.ifBlank { "04:5B:3A:9F" }) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Sensors, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("RFID / NFC Scan") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Die App lauscht automatisch im Hintergrund und Vordergrund auf echte NFC/RFID-Karten (Mifare, NTAG, Firmenausweise).",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Halte deinen RFID-Chip an die Geräterückseite – die App erfasst Start, Pause oder Ende sofort ohne manuelle Klicks.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Divider()
                Text(
                    text = "Emulator- / Schnelltest:",
                    style = MaterialTheme.typography.titleSmall
                )
                OutlinedTextField(
                    value = customUid,
                    onValueChange = { customUid = it },
                    label = { Text("Simulierte Chip-UID") },
                    leadingIcon = { Icon(Icons.Default.Nfc, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("simulate_rfid_uid_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSimulateScan(customUid) },
                modifier = Modifier.testTag("confirm_rfid_simulation_button")
            ) {
                Text("Tag-Scan auslösen")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_rfid_modal_button")
            ) {
                Text("Schließen")
            }
        }
    )
}
