package net.no_12.stempler.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import java.util.Locale
import net.no_12.stempler.R
import net.no_12.stempler.util.Dates
import net.no_12.stempler.util.TimeUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(
    label: String,
    date: String,
    onDateChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    displayText: String = TimeUtils.formatShortDate(date)
) {
    var showPicker by remember { mutableStateOf(false) }
    PickerField(label, displayText, Icons.Default.CalendarMonth, { showPicker = true }, modifier)

    if (showPicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = Dates.toUtcMillis(date))
        AppDatePickerDialog(
            state = state,
            onDismiss = { showPicker = false },
            onConfirm = {
                state.selectedDateMillis?.let { onDateChange(Dates.fromUtcMillis(it)) }
                showPicker = false
            }
        )
    }
}

/** Null means the same day as [startDate]. */
@Composable
fun EndDateField(
    label: String,
    startDate: String,
    endDate: String?,
    onEndDateChange: (String?) -> Unit,
    modifier: Modifier = Modifier
) = DateField(
    label = label,
    date = endDate ?: startDate,
    onDateChange = { date -> onEndDateChange(date.takeIf { it != startDate }) },
    modifier = modifier,
    displayText = if (endDate == null) stringResource(R.string.same_as_start) else TimeUtils.formatShortDate(endDate)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeField(
    label: String,
    time: String?,
    onTimeChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    emptyText: String = ""
) {
    var showPicker by remember { mutableStateOf(false) }
    PickerField(label, time ?: emptyText, Icons.Default.AccessTime, { showPicker = true }, modifier)

    if (showPicker) {
        val (hour, minute) = (time ?: TimeUtils.formatTime(System.currentTimeMillis())).split(":").map { it.toInt() }
        val state = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = true)
        AppDialog(
            title = label,
            onDismiss = { showPicker = false },
            confirmText = stringResource(R.string.ok),
            onConfirm = {
                onTimeChange(String.format(Locale.ROOT, "%02d:%02d", state.hour, state.minute))
                showPicker = false
            },
            confirmTestTag = "confirm_time_picker"
        ) {
            TimeInput(state = state)
        }
    }
}

@Composable
private fun PickerField(
    label: String,
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier
) {
    Box(modifier) {
        OutlinedTextField(
            value = text,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            leadingIcon = { Icon(icon, contentDescription = null) },
            modifier = Modifier.fillMaxWidth()
        )
        // The text field would swallow the tap
        Box(
            Modifier
                .matchParentSize()
                .clickable(onClickLabel = stringResource(R.string.change_named, label), role = Role.Button, onClick = onClick)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> DropdownField(
    label: String,
    options: List<T>,
    selected: T,
    optionLabel: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    testTag: String,
    optionTestTag: (T) -> String,
    supportingText: String? = null
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = optionLabel(selected),
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            supportingText = supportingText?.let { { Text(it) } },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .testTag(testTag)
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                    modifier = Modifier.testTag(optionTestTag(option))
                )
            }
        }
    }
}
