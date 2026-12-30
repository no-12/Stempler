package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.FederalState
import com.example.data.model.LeftoverExpiry
import com.example.data.model.RoundingMode
import com.example.data.model.WorkLocation
import com.example.data.model.WorkPeriod
import com.example.util.TimeUtils
import com.example.util.VacationAccount
import com.example.util.VacationAccounts
import com.example.util.WorkSchedule
import com.example.util.parseDecimal

private fun formatHours(hours: Double) = TimeUtils.formatDays(hours)

private fun WorkPeriod.startLabel() = validFrom?.let { "Ab ${TimeUtils.formatShortDate(it)}" } ?: "Von Anfang an"

private fun WorkPeriod.leftoverText() = when (leftoverExpiry) {
    null -> "Rest verfällt nie"
    LeftoverExpiry.YEAR_END -> "Rest verfällt am Jahresende"
    else -> "Rest bis ${TimeUtils.formatDayAndMonth(leftoverExpiry)}"
}

/** All working time agreements, newest first. Changes are stored immediately. */
@Composable
fun WorkPeriodsCard(
    schedule: WorkSchedule,
    locations: List<WorkLocation>,
    today: String,
    onSave: (WorkPeriod) -> Unit,
    onDelete: (WorkPeriod) -> Unit
) {
    var editing by remember { mutableStateOf<WorkPeriod?>(null) }
    var deleting by remember { mutableStateOf<WorkPeriod?>(null) }
    val current = schedule.periodAt(today)

    SettingsListCard(
        title = "Arbeitszeit",
        hint = "Ändert sich etwas, lege einen neuen Zeitraum an. Frühere Tage rechnen dann weiter mit den alten Werten. Zum Korrigieren auf einen Zeitraum tippen.",
        // Id 0 = new; most settings usually stay the same
        onAdd = { editing = schedule.periods.last().copy(id = 0, validFrom = today) },
        testTag = "work_periods_card",
        addTestTag = "add_period_button"
    ) {
        schedule.periods.asReversed().forEach { period ->
            val days = TimeUtils.formatWorkDaysSummary(TimeUtils.parseWorkDaysCsv(period.regularWorkDaysCsv))
            SettingsRow(
                title = period.startLabel(),
                badge = "Aktuell".takeIf { period == current },
                summary = "${formatHours(period.dailyTargetHours)} Std. / Tag, $days",
                details = "${period.yearlyVacationAllowance} Urlaubstage / Jahr, ${period.leftoverText()} • ${period.roundingMode.displayName} • " +
                    (period.federalState?.displayName ?: "bundesweite Feiertage") +
                    locations.firstOrNull { it.id == period.primaryWorkplaceId }?.let { " • Erste Tätigkeitsstätte: ${it.label}" }.orEmpty(),
                onEdit = { editing = period },
                testTag = "period_${period.id}",
                action = {
                    if (schedule.periods.size > 1) {
                        DeleteButton("Zeitraum löschen", { deleting = period }, "delete_period_${period.id}")
                    }
                }
            )
        }
    }

    editing?.let { period ->
        WorkPeriodDialog(
            period = period,
            others = schedule.periods.filter { it.id != period.id },
            locations = locations,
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
        DeleteSettingDialog(
            title = "Zeitraum löschen?",
            text = "Für diese Tage gelten dann die Werte des Zeitraums $replacement. Überstunden und Urlaub werden neu berechnet.",
            onConfirm = {
                onDelete(period)
                deleting = null
            },
            onDismiss = { deleting = null },
            confirmTestTag = "confirm_delete_period"
        )
    }
}

/** Creates (id 0) or corrects a period. [others] are all remaining periods, oldest first. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkPeriodDialog(
    period: WorkPeriod,
    others: List<WorkPeriod>,
    locations: List<WorkLocation>,
    today: String,
    onDismiss: () -> Unit,
    onSave: (WorkPeriod) -> Unit
) {
    var validFrom by remember { mutableStateOf(period.validFrom) }
    var hours by remember { mutableStateOf(formatHours(period.dailyTargetHours)) }
    var workDays by remember { mutableStateOf(TimeUtils.parseWorkDaysCsv(period.regularWorkDaysCsv)) }
    var rounding by remember { mutableStateOf(period.roundingMode) }
    var federalState by remember { mutableStateOf(period.federalState) }
    var leftoverExpiry by remember { mutableStateOf(period.leftoverExpiry) }
    var primaryWorkplaceId by remember { mutableStateOf(period.primaryWorkplaceId) }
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

                // Archived ones may have been it in former periods
                val workplaces = locations.filter { !it.isHome }.sortedBy { it.isArchived }
                DropdownField(
                    label = "Erste Tätigkeitsstätte",
                    options = listOf(null) + workplaces.map { it.id },
                    selected = primaryWorkplaceId,
                    optionLabel = { id -> workplaces.firstOrNull { it.id == id }?.label ?: "Keine" },
                    onSelect = { primaryWorkplaceId = it },
                    testTag = "period_primary_workplace",
                    optionTestTag = { "primary_workplace_${it ?: "none"}" },
                    supportingText = "Der Ort, dem dein Arbeitgeber dich dauerhaft zugeordnet hat. Wichtig für die Entfernungspauschale."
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
                    label = "Resturlaub verfällt",
                    // Keeps a chosen day in the list
                    options = listOf(
                        LeftoverExpiry.YEAR_END,
                        leftoverExpiry?.takeIf { it != LeftoverExpiry.YEAR_END } ?: LeftoverExpiry.DEFAULT,
                        null
                    ),
                    selected = leftoverExpiry,
                    optionLabel = {
                        when (it) {
                            null -> "Nie"
                            LeftoverExpiry.YEAR_END -> "Am Jahresende"
                            else -> "Im Folgejahr nach einem Stichtag"
                        }
                    },
                    onSelect = { leftoverExpiry = it },
                    testTag = "period_leftover",
                    optionTestTag = {
                        when (it) {
                            null -> "leftover_never"
                            LeftoverExpiry.YEAR_END -> "leftover_year_end"
                            else -> "leftover_date"
                        }
                    }
                )
                leftoverExpiry?.takeIf { it != LeftoverExpiry.YEAR_END }?.let { expiry ->
                    // Only day and month count
                    DateField(
                        label = "Stichtag im Folgejahr",
                        date = checkNotNull(LeftoverExpiry.dateIn(today.take(4).toInt() + 1, expiry)),
                        onDateChange = { leftoverExpiry = it.takeLast(5) },
                        modifier = Modifier.fillMaxWidth().testTag("period_leftover_date"),
                        displayText = TimeUtils.formatDayAndMonth(expiry)
                    )
                }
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
                            yearlyVacationAllowance = parsedVacation,
                            leftoverExpiry = leftoverExpiry,
                            primaryWorkplaceId = primaryWorkplaceId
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

/** Vacation entitlement per year, to which extra days can be added. */
@Composable
fun VacationCard(
    accounts: VacationAccounts,
    initialYear: Int,
    onSaveAdjustment: (year: Int, days: Double) -> Unit
) {
    var year by remember { mutableIntStateOf(initialYear) }
    var showDialog by remember { mutableStateOf(false) }
    val account = accounts.of(year)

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
            Text(
                "${TimeUtils.formatDays(account.total)} Tage",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("vacation_total")
            )
            Text(
                account.breakdown(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("vacation_breakdown")
            )
            TextButton(
                onClick = { showDialog = true },
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.testTag("vacation_adjust")
            ) { Text("Zusatztage eintragen") }
        }
    }

    if (showDialog) {
        var text by remember { mutableStateOf(if (account.extra == 0.0) "" else formatSigned(account.extra)) }
        val days = if (text.isBlank()) 0.0 else parseDecimal(text)?.takeIf { it in -366.0..366.0 }
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("Zusatztage $year") },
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
                            else "Z. B. 2 oder -1,5. Nicht genommener Urlaub wird automatisch übertragen, nur Resturlaub aus der Zeit vor deinem ersten Eintrag gehört hierher."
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

private fun VacationAccount.breakdown(): String = buildString {
    append("${TimeUtils.formatDays(fromPeriods)} aus Arbeitszeit")
    if (leftover > 0) {
        append(" + ${TimeUtils.formatDays(leftover - expired)} Resturlaub")
        val notes = listOfNotNull(
            "voraussichtlich".takeIf { isPreliminary },
            leftoverUntil?.let {
                val day = TimeUtils.formatDayAndMonth(it)
                if (expired > 0) "${TimeUtils.formatDays(expired)} am $day verfallen" else "bis $day"
            }
        )
        if (notes.isNotEmpty()) append(notes.joinToString(", ", " (", ")"))
    }
    if (extra != 0.0) append(" ${if (extra > 0) "+" else "−"} ${TimeUtils.formatDays(Math.abs(extra))} Zusatztage")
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
