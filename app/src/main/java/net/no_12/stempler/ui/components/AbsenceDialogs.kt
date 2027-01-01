package net.no_12.stempler.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import net.no_12.stempler.R
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.domain.AbsenceInput
import net.no_12.stempler.domain.VacationAccounts
import net.no_12.stempler.domain.VacationPreview
import net.no_12.stempler.ui.UiText
import net.no_12.stempler.ui.asString
import net.no_12.stempler.ui.label
import net.no_12.stempler.ui.textOf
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
    var errorMessage by rememberSaveable { mutableStateOf<UiText?>(null) }

    val input = AbsenceInput(from = startDate, to = endDate ?: startDate, type = type, isHalfDay = isHalfDay, notes = notes)

    AppDialog(
        title = stringResource(R.string.absence_add_title),
        onDismiss = onDismiss,
        confirmText = stringResource(R.string.save),
        onConfirm = {
            val lastDate = endDate ?: startDate
            if (lastDate < startDate) {
                errorMessage = textOf(R.string.absence_end_before_start)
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
            label = stringResource(R.string.absence_from),
            date = startDate,
            onDateChange = {
                startDate = it
                if (endDate.orEmpty() <= it) endDate = null
            },
            modifier = Modifier.fillMaxWidth().testTag("absence_start_date_input")
        )
        EndDateField(
            label = stringResource(R.string.absence_until),
            startDate = startDate,
            endDate = endDate,
            onEndDateChange = { endDate = it },
            modifier = Modifier.fillMaxWidth().testTag("absence_end_date_input")
        )

        if (vacationAccounts != null && type == AbsenceType.URLAUB) {
            VacationPreview(remember(vacationAccounts, input.copy(notes = "")) { vacationAccounts.preview(input) })
        }

        HalfDayAndNotes(type, isHalfDay, onHalfDayChange = { isHalfDay = it }, notes, onNotesChange = { notes = it })

        errorMessage?.let { ErrorText(it.asString()) }
    }
}

@Composable
private fun VacationPreview(years: List<VacationPreview>) {
    Column(Modifier.testTag("vacation_preview")) {
        if (years.isEmpty()) HintText(stringResource(R.string.absence_preview_none))
        years.forEach {
            val days = pluralStringResource(
                R.plurals.vacation_days, if (it.days == 1.0) 1 else 2, TimeUtils.formatNumber(it.days)
            )
            if (it.remaining >= 0) HintText(stringResource(R.string.vacation_preview_left, days, TimeUtils.formatNumber(it.remaining), it.year))
            else ErrorText(stringResource(R.string.vacation_preview_overdrawn, days, TimeUtils.formatNumber(-it.remaining), it.year))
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
        title = stringResource(R.string.absence_edit_title),
        onDismiss = onDismiss,
        confirmText = stringResource(R.string.save),
        onConfirm = { onSave(draft.copy(isHalfDay = draft.isHalfDay && draft.type.canBeHalfDay)) },
        confirmEnabled = !isTypeTaken,
        confirmTestTag = "save_absence_button",
        dismissTestTag = "cancel_absence_button",
        onDelete = onDelete,
        hasChanges = hasChanged(draft)
    ) {
        Text(
            text = stringResource(R.string.date_value, TimeUtils.formatDateDisplay(absence.date)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary
        )
        AbsenceTypeChips(draft.type, onSelect = { draft = draft.copy(type = it) })
        if (isTypeTaken) ErrorText(stringResource(R.string.absence_type_taken, draft.type.label.asString()))
        HalfDayAndNotes(
            draft.type, draft.isHalfDay, onHalfDayChange = { draft = draft.copy(isHalfDay = it) },
            draft.notes, onNotesChange = { draft = draft.copy(notes = it) }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AbsenceTypeChips(selected: AbsenceType, onSelect: (AbsenceType) -> Unit) {
    Text(stringResource(R.string.absence_type), style = MaterialTheme.typography.labelMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AbsenceType.entries.forEach { option ->
            FilterChip(
                selected = selected == option,
                onClick = { onSelect(option) },
                label = { Text(option.label.asString()) },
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
            Text(stringResource(R.string.absence_half_day))
        }
    }
    OutlinedTextField(
        value = notes,
        onValueChange = onNotesChange,
        label = { Text(stringResource(R.string.absence_notes)) },
        modifier = Modifier.fillMaxWidth().testTag("absence_notes_input")
    )
}
