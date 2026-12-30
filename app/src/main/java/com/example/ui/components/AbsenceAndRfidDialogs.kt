package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddAbsenceDialog(
    initialDate: String,
    onDismiss: () -> Unit,
    onSave: (Absence) -> Unit
) {
    var startDate by remember { mutableStateOf(initialDate) }
    // null: the absence only lasts one day
    var endDate by remember { mutableStateOf<String?>(null) }
    var type by remember { mutableStateOf(AbsenceType.URLAUB) }
    var isHalfDay by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AppDialog(
        title = "Abwesenheit eintragen",
        onDismiss = onDismiss,
        confirmText = "Speichern",
        onConfirm = {
            // ISO dates can be compared as text
            val lastDate = endDate ?: startDate
            if (lastDate < startDate) {
                errorMessage = "Enddatum darf nicht vor Startdatum liegen"
                return@AppDialog
            }
            onSave(
                Absence(
                    startDate = startDate,
                    endDate = lastDate,
                    type = type,
                    isHalfDay = isHalfDay,
                    notes = notes
                )
            )
        },
        confirmTestTag = "save_absence_button",
        dismissTestTag = "cancel_absence_button"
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

        DateField(
            label = "Von",
            date = startDate,
            onDateChange = {
                startDate = it
                if (endDate.orEmpty() <= it) endDate = null
            },
            modifier = Modifier.fillMaxWidth().testTag("absence_start_date_input")
        )
        EndDateField(
            label = "Bis (optional)",
            startDate = startDate,
            endDate = endDate,
            onEndDateChange = { endDate = it },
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
}

@Composable
fun RfidTestDialog(
    registeredUid: String,
    onDismiss: () -> Unit,
    onSimulateScan: (String) -> Unit
) {
    val hasTag = registeredUid.isNotBlank()
    var customUid by remember { mutableStateOf(registeredUid) }

    AppDialog(
        title = "RFID / NFC Scan",
        onDismiss = onDismiss,
        confirmText = "Tag-Scan auslösen",
        onConfirm = { onSimulateScan(customUid) },
        confirmEnabled = hasTag,
        confirmTestTag = "confirm_rfid_simulation_button",
        dismissText = "Schließen",
        dismissTestTag = "close_rfid_modal_button"
    ) {
        Text(
            text = if (hasTag) {
                "Die App reagiert im Hintergrund und Vordergrund auf deine hinterlegten NFC/RFID-Tags."
            } else "Es ist kein Tag hinterlegt, deshalb reagiert die App nicht auf NFC. Im Profil kannst du Tags einlesen.",
            style = MaterialTheme.typography.bodyMedium
        )
        if (!hasTag) return@AppDialog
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
}
