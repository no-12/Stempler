package net.no_12.stempler.ui.components

import net.no_12.stempler.domain.VacationPreview
import net.no_12.stempler.domain.VacationAccounts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.domain.AbsenceInput
import net.no_12.stempler.util.TimeUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddAbsenceDialog(
    initialDate: String,
    onDismiss: () -> Unit,
    onSave: (AbsenceInput) -> Unit,
    vacationAccounts: VacationAccounts? = null
) {
    var startDate by rememberSaveable { mutableStateOf(initialDate) }
    var endDate by rememberSaveable { mutableStateOf<String?>(null) }
    var type by rememberSaveable { mutableStateOf(AbsenceType.URLAUB) }
    var isHalfDay by rememberSaveable { mutableStateOf(false) }
    var notes by rememberSaveable { mutableStateOf("") }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }

    val input = AbsenceInput(from = startDate, to = endDate ?: startDate, type = type, isHalfDay = isHalfDay, notes = notes)

    AppDialog(
        title = "Abwesenheit eintragen",
        onDismiss = onDismiss,
        confirmText = "Speichern",
        onConfirm = {
            val lastDate = endDate ?: startDate
            if (lastDate < startDate) {
                errorMessage = "Enddatum darf nicht vor Startdatum liegen"
                return@AppDialog
            }
            onSave(input)
        },
        confirmTestTag = "save_absence_button",
        dismissTestTag = "cancel_absence_button",
        hasChanges = hasChanged(startDate, endDate, type, isHalfDay, notes)
    ) {
        AbsenceTypeChips(type, onSelect = { type = it })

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

        if (vacationAccounts != null && type == AbsenceType.URLAUB) {
            VacationPreview(remember(vacationAccounts, input.copy(notes = "")) { vacationAccounts.preview(input) })
        }

        HalfDayAndNotes(type, isHalfDay, onHalfDayChange = { isHalfDay = it }, notes, onNotesChange = { notes = it })

        if (errorMessage != null) {
            ErrorText(errorMessage!!)
        }
    }
}

@Composable
private fun VacationPreview(years: List<VacationPreview>) {
    Column(Modifier.testTag("vacation_preview")) {
        if (years.isEmpty()) HintText("Kein Urlaubstag: Dort ist frei oder schon etwas eingetragen")
        years.forEach {
            val days = "${TimeUtils.formatDays(it.days)} ${if (it.days == 1.0) "Urlaubstag" else "Urlaubstage"}"
            if (it.remaining >= 0) HintText("$days, danach noch ${TimeUtils.formatDays(it.remaining)} für ${it.year}")
            else ErrorText("$days, damit ${TimeUtils.formatDays(-it.remaining)} zu viel für ${it.year}")
        }
    }
}

@Composable
fun EditAbsenceDialog(
    absence: Absence,
    others: List<Absence>,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onSave: (Absence) -> Unit
) {
    var draft by rememberSaveable { mutableStateOf(absence) }
    val isTypeTaken = others.any { it.type == draft.type }

    AppDialog(
        title = "Abwesenheit bearbeiten",
        onDismiss = onDismiss,
        confirmText = "Speichern",
        onConfirm = { onSave(draft.copy(isHalfDay = draft.isHalfDay && draft.type.canBeHalfDay)) },
        confirmEnabled = !isTypeTaken,
        confirmTestTag = "save_absence_button",
        dismissTestTag = "cancel_absence_button",
        onDelete = onDelete,
        hasChanges = hasChanged(draft)
    ) {
        Text(
            text = "Datum: ${TimeUtils.formatDateDisplay(absence.date)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary
        )
        AbsenceTypeChips(draft.type, onSelect = { draft = draft.copy(type = it) })
        if (isTypeTaken) ErrorText("${draft.type.displayName} ist an diesem Tag schon eingetragen")
        HalfDayAndNotes(
            draft.type, draft.isHalfDay, onHalfDayChange = { draft = draft.copy(isHalfDay = it) },
            draft.notes, onNotesChange = { draft = draft.copy(notes = it) }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AbsenceTypeChips(selected: AbsenceType, onSelect: (AbsenceType) -> Unit) {
    Text("Art der Abwesenheit", style = MaterialTheme.typography.labelMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AbsenceType.entries.forEach { option ->
            FilterChip(
                selected = selected == option,
                onClick = { onSelect(option) },
                label = { Text(option.displayName) },
                modifier = Modifier.testTag("absence_type_${option.name}")
            )
        }
    }
}

@Composable
private fun HalfDayAndNotes(
    type: AbsenceType,
    isHalfDay: Boolean,
    onHalfDayChange: (Boolean) -> Unit,
    notes: String,
    onNotesChange: (String) -> Unit
) {
    if (type.canBeHalfDay) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Checkbox(
                checked = isHalfDay,
                onCheckedChange = onHalfDayChange,
                modifier = Modifier.testTag("absence_half_day_checkbox")
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Halber Tag (0,5 Tage)")
        }
    }
    OutlinedTextField(
        value = notes,
        onValueChange = onNotesChange,
        label = { Text("Notiz / Attest-Vermerk") },
        modifier = Modifier.fillMaxWidth().testTag("absence_notes_input")
    )
}
