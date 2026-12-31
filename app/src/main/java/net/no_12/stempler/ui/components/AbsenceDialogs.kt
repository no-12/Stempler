package net.no_12.stempler.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.domain.AbsenceInput

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddAbsenceDialog(
    initialDate: String,
    onDismiss: () -> Unit,
    onSave: (AbsenceInput) -> Unit
) {
    var startDate by rememberSaveable { mutableStateOf(initialDate) }
    // null: the absence only lasts one day
    var endDate by rememberSaveable { mutableStateOf<String?>(null) }
    var type by rememberSaveable { mutableStateOf(AbsenceType.URLAUB) }
    var isHalfDay by rememberSaveable { mutableStateOf(false) }
    var notes by rememberSaveable { mutableStateOf("") }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }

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
                AbsenceInput(
                    from = startDate,
                    to = lastDate,
                    type = type,
                    isHalfDay = isHalfDay,
                    notes = notes
                )
            )
        },
        confirmTestTag = "save_absence_button",
        dismissTestTag = "cancel_absence_button"
    ) {
        Text("Art der Abwesenheit", style = MaterialTheme.typography.labelMedium)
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
            ErrorText(errorMessage!!)
        }
    }
}
