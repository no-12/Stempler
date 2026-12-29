package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.FederalState
import com.example.data.model.RoundingMode
import com.example.data.model.WorkPeriod
import com.example.util.TimeUtils
import com.example.util.WorkSchedule
import com.example.util.parseDecimal

private fun formatHours(hours: Double) = TimeUtils.formatDays(hours)

private fun WorkPeriod.startLabel() = validFrom?.let { "Ab ${TimeUtils.formatShortDate(it)}" } ?: "Von Anfang an"

/** All working time agreements, newest first. Changes are stored immediately. */
@Composable
fun WorkPeriodsCard(
    schedule: WorkSchedule,
    today: String,
    onSave: (WorkPeriod) -> Unit,
    onDelete: (WorkPeriod) -> Unit
) {
    var editing by remember { mutableStateOf<WorkPeriod?>(null) }
    var deleting by remember { mutableStateOf<WorkPeriod?>(null) }
    val current = schedule.periodAt(today)

    Card(modifier = Modifier.fillMaxWidth().testTag("work_periods_card"), shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Arbeitszeit",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    // Id 0 = new; most settings usually stay the same
                    onClick = { editing = schedule.periods.last().copy(id = 0, validFrom = today) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("add_period_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Neu")
                }
            }
            Text(
                text = "Ändert sich etwas, lege einen neuen Zeitraum an. Frühere Tage rechnen dann weiter mit den alten Werten. Zum Korrigieren auf einen Zeitraum tippen.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            schedule.periods.asReversed().forEach { period ->
                PeriodRow(
                    period = period,
                    isCurrent = period == current,
                    onEdit = { editing = period },
                    onDelete = { deleting = period }.takeIf { schedule.periods.size > 1 }
                )
            }
        }
    }

    editing?.let { period ->
        WorkPeriodDialog(
            period = period,
            others = schedule.periods.filter { it.id != period.id },
            today = today,
            onDismiss = { editing = null },
            onSave = {
                onSave(it)
                editing = null
            }
        )
    }

    deleting?.let { period ->
        val replacement = if (period == schedule.periods.first()) "danach" else "davor"
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Zeitraum löschen?") },
            text = { Text("Für diese Tage gelten dann die Werte des Zeitraums $replacement. Überstunden und Urlaub werden neu berechnet.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete(period)
                        deleting = null
                    },
                    modifier = Modifier.testTag("confirm_delete_period")
                ) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Abbrechen") } }
        )
    }
}

@Composable
private fun PeriodRow(period: WorkPeriod, isCurrent: Boolean, onEdit: () -> Unit, onDelete: (() -> Unit)?) {
    Surface(
        onClick = onEdit,
        shape = RoundedCornerShape(12.dp),
        color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        else MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth().testTag("period_${period.id}")
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(period.startLabel(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (isCurrent) {
                        Badge(containerColor = MaterialTheme.colorScheme.primary) {
                            Text("Aktuell", color = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                }
                val days = TimeUtils.formatWorkDaysSummary(TimeUtils.parseWorkDaysCsv(period.regularWorkDaysCsv))
                Text(
                    "${formatHours(period.dailyTargetHours)} Std. / Tag, $days",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "${period.yearlyVacationAllowance} Urlaubstage / Jahr • ${period.roundingMode.displayName} • " +
                        (period.federalState?.displayName ?: "bundesweite Feiertage"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_period_${period.id}")) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Zeitraum löschen",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/** Creates (id 0) or corrects a period. [others] are all remaining periods, oldest first. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkPeriodDialog(
    period: WorkPeriod,
    others: List<WorkPeriod>,
    today: String,
    onDismiss: () -> Unit,
    onSave: (WorkPeriod) -> Unit
) {
    var validFrom by remember { mutableStateOf(period.validFrom) }
    var hours by remember { mutableStateOf(formatHours(period.dailyTargetHours)) }
    var workDays by remember { mutableStateOf(TimeUtils.parseWorkDaysCsv(period.regularWorkDaysCsv)) }
    var rounding by remember { mutableStateOf(period.roundingMode) }
    var federalState by remember { mutableStateOf(period.federalState) }
    var vacation by remember { mutableStateOf(period.yearlyVacationAllowance.toString()) }

    val parsedHours = parseDecimal(hours)?.takeIf { it > 0 && it <= 24 }
    val parsedVacation = vacation.trim().toIntOrNull()?.takeIf { it in 0..366 }
    // Only the first period can have no start or mark the start of the job
    val isFirst = period.id != 0L && others.none { it.validFrom.orEmpty() < period.validFrom.orEmpty() }
    val next = others.firstOrNull().takeIf { isFirst }?.validFrom
    val dateError = when {
        others.any { it.validFrom == validFrom } -> "An diesem Tag beginnt schon ein anderer Zeitraum"
        next != null && validFrom.orEmpty() > next ->
            "Muss vor dem nächsten Zeitraum (${TimeUtils.formatShortDate(next)}) liegen"
        else -> null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (period.id == 0L) "Neuer Zeitraum" else "Zeitraum bearbeiten") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DateField(
                    label = if (isFirst) "Beginn (optional)" else "Gültig ab",
                    date = validFrom ?: today,
                    onDateChange = { validFrom = it },
                    modifier = Modifier.fillMaxWidth().testTag("period_valid_from"),
                    displayText = validFrom?.let { TimeUtils.formatShortDate(it) } ?: "Von Anfang an"
                )
                if (dateError != null) {
                    Text(
                        dateError,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("period_date_error")
                    )
                }
                if (isFirst) {
                    if (validFrom != null) {
                        TextButton(
                            onClick = { validFrom = null },
                            modifier = Modifier.testTag("period_clear_start")
                        ) { Text("Beginn entfernen") }
                    }
                    Text(
                        "Trage hier deinen Jobbeginn ein, wenn du mitten im Jahr angefangen hast. Davor gibt es kein Soll und keinen Urlaub.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedTextField(
                    value = hours,
                    onValueChange = { hours = it },
                    label = { Text("Soll-Stunden / Tag") },
                    singleLine = true,
                    isError = parsedHours == null,
                    supportingText = if (parsedHours == null) {
                        { Text("Bitte eine Zahl bis 24 eingeben, z. B. 7,5") }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("period_hours")
                )
                DropdownField(
                    label = "Rundung",
                    options = RoundingMode.values().toList(),
                    selected = rounding,
                    optionLabel = { it.displayName },
                    onSelect = { rounding = it },
                    testTag = "period_rounding",
                    optionTestTag = { "rounding_${it.name}" }
                )

                Text("Arbeitstage", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So").forEachIndexed { index, label ->
                        val day = index + 1
                        FilterChip(
                            selected = day in workDays,
                            onClick = { workDays = if (day in workDays) workDays - day else workDays + day },
                            label = { Text(label) },
                            modifier = Modifier.testTag("period_day_$day")
                        )
                    }
                }

                OutlinedTextField(
                    value = vacation,
                    onValueChange = { vacation = it },
                    label = { Text("Urlaubstage / Jahr") },
                    singleLine = true,
                    isError = parsedVacation == null,
                    supportingText = {
                        Text(
                            if (parsedVacation == null) "Bitte ganze Tage eingeben, z. B. 30"
                            else "= ${TimeUtils.formatDays(parsedVacation / 12.0)} Tage pro Monat"
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("period_vacation")
                )
                DropdownField(
                    label = "Bundesland (für Feiertage)",
                    options = listOf(null) + FederalState.values(),
                    selected = federalState,
                    optionLabel = { it?.displayName ?: "Nur bundesweite Feiertage" },
                    onSelect = { federalState = it },
                    testTag = "period_federal_state",
                    optionTestTag = { "federal_state_${it?.name ?: "none"}" },
                    supportingText = "Feiertage, die nur in manchen Gemeinden gelten (z. B. Mariä Himmelfahrt in Bayern), bitte als Sonderurlaub eintragen."
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (parsedHours == null || parsedVacation == null) return@Button
                    onSave(
                        period.copy(
                            validFrom = validFrom,
                            dailyTargetHours = parsedHours,
                            regularWorkDaysCsv = workDays.sorted().joinToString(","),
                            roundingMode = rounding,
                            federalState = federalState,
                            yearlyVacationAllowance = parsedVacation
                        )
                    )
                },
                enabled = dateError == null && parsedHours != null && parsedVacation != null && workDays.isNotEmpty(),
                modifier = Modifier.testTag("save_period")
            ) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } }
    )
}

/** Vacation entitlement per year with an optional correction. */
@Composable
fun VacationCard(
    schedule: WorkSchedule,
    adjustments: Map<Int, Double>,
    initialYear: Int,
    onSaveAdjustment: (year: Int, days: Double) -> Unit
) {
    var year by remember { mutableIntStateOf(initialYear) }
    var showDialog by remember { mutableStateOf(false) }
    val adjustment = adjustments[year] ?: 0.0
    val calculated = schedule.vacationEntitlement(year)

    Card(modifier = Modifier.fillMaxWidth().testTag("vacation_card"), shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Urlaubsanspruch",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { year-- }, modifier = Modifier.testTag("vacation_previous_year")) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Vorheriges Jahr")
                }
                Text("$year", style = MaterialTheme.typography.titleSmall)
                IconButton(onClick = { year++ }, modifier = Modifier.testTag("vacation_next_year")) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Nächstes Jahr")
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${TimeUtils.formatDays(calculated + adjustment)} Tage",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("vacation_total")
                    )
                    Text(
                        if (adjustment == 0.0) "Monatsweise aus den Zeiträumen berechnet"
                        else "${TimeUtils.formatDays(calculated)} berechnet, ${formatSigned(adjustment)} Korrektur",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = { showDialog = true }, modifier = Modifier.testTag("vacation_adjust")) {
                    Text("Korrigieren")
                }
            }
        }
    }

    if (showDialog) {
        var text by remember { mutableStateOf(if (adjustment == 0.0) "" else formatSigned(adjustment)) }
        val days = if (text.isBlank()) 0.0 else parseDecimal(text)?.takeIf { it in -366.0..366.0 }
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("Korrektur für $year") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Tage mehr oder weniger") },
                    singleLine = true,
                    isError = days == null,
                    supportingText = {
                        Text(
                            if (days == null) "Bitte eine Zahl eingeben, z. B. 2 oder -1,5"
                            else "Z. B. 2 für Resturlaub aus dem Vorjahr oder -1,5. Leer bedeutet keine Korrektur."
                        )
                    },
                    modifier = Modifier.fillMaxWidth().testTag("vacation_adjustment_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        days?.let { onSaveAdjustment(year, it) }
                        showDialog = false
                    },
                    enabled = days != null,
                    modifier = Modifier.testTag("save_vacation_adjustment")
                ) { Text("Speichern") }
            },
            dismissButton = { TextButton(onClick = { showDialog = false }) { Text("Abbrechen") } }
        )
    }
}

private fun formatSigned(days: Double) = (if (days > 0) "+" else "") + TimeUtils.formatDays(days)

/** Read-only field that opens a menu with all options. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> DropdownField(
    label: String,
    options: List<T>,
    selected: T,
    optionLabel: (T) -> String,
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
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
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
