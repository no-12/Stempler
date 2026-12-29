package com.example.ui.components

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
import androidx.compose.ui.semantics.Role
import com.example.util.TimeUtils
import java.util.Locale

/** Date input via picker, so that only valid dates can be stored. [date] is "yyyy-MM-dd". */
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
        val state = rememberDatePickerState(initialSelectedDateMillis = TimeUtils.isoDateToUtcMillis(date))
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { onDateChange(TimeUtils.utcMillisToIsoDate(it)) }
                        showPicker = false
                    },
                    modifier = Modifier.testTag("confirm_date_picker")
                ) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Abbrechen") } }
        ) {
            DatePicker(state = state)
        }
    }
}

/** Optional end date: null means the same day as [startDate], also when the start date is picked. */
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
    displayText = if (endDate == null) "Wie Startdatum" else TimeUtils.formatShortDate(endDate)
)

/** Time input via picker. [time] is "HH:mm" or null if not set yet. */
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
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text(label) },
            text = { TimeInput(state = state) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onTimeChange(String.format(Locale.ROOT, "%02d:%02d", state.hour, state.minute))
                        showPicker = false
                    },
                    modifier = Modifier.testTag("confirm_time_picker")
                ) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Abbrechen") } }
        )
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
        // The text field would swallow the tap, so the click target lies on top of it
        Box(
            Modifier
                .matchParentSize()
                .clickable(onClickLabel = "$label ändern", role = Role.Button, onClick = onClick)
        )
    }
}
