package net.no_12.stempler.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import net.no_12.stempler.data.model.FederalState
import net.no_12.stempler.data.model.LeftoverExpiry
import net.no_12.stempler.data.model.RoundingMode
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.domain.WorkPeriodInput
import net.no_12.stempler.domain.isFirstAmong
import net.no_12.stempler.util.Dates
import net.no_12.stempler.util.TimeUtils

/** @param extraDays null hides the correction of the vacation */
@Composable
fun WorkPeriodDialog(
    period: WorkPeriod,
    others: List<WorkPeriod>,
    locations: List<WorkLocation>,
    today: String,
    onDismiss: () -> Unit,
    onSave: (WorkPeriod, extraDays: Map<Int, Double>?) -> Unit,
    extraDays: Map<Int, Double>? = null,
    firstYear: Int? = null
) {
    val initial = rememberSaveable { WorkPeriodInput.from(period, extraDays) }
    var input by rememberSaveable { mutableStateOf(initial) }
    var showMore by rememberSaveable {
        mutableStateOf(
            period.name.isNotBlank() || period.validUntil != null || (period.isNewEmployer && period.id != 0L) ||
                period.paidOutHours > 0 || !extraDays.isNullOrEmpty()
        )
    }

    val isFirst = period.isFirstAmong(others)
    val endError = input.endError(others)
    val edited = input.applyTo(period, others)
    val onChange = { changed: WorkPeriodInput -> input = changed }

    FullSizeForm(
        title = if (period.id == 0L) "Neuer Zeitraum" else "Zeitraum bearbeiten",
        onDismiss = onDismiss,
        confirmText = "Speichern",
        onConfirm = { edited?.let { onSave(it, input.parsedExtraDays()) } },
        confirmEnabled = edited != null,
        confirmTestTag = "save_period",
        hasChanges = input != initial
    ) {
        StartFields(input, onChange, isFirst, input.startError(others, isFirst), today)
        WorkingTimeFields(input, onChange)
        VacationFields(input, onChange, today)
        HolidayField(input, onChange)
        PrimaryWorkplaceField(input, onChange, locations)

        // Errors must not stay hidden
        val isMoreShown = showMore || endError != null || input.paidOutHours == null || !input.areExtraDaysValid
        MoreToggle(isMoreShown, onShownChange = { showMore = it }, hasExtraDays = input.extraDays != null)
        if (isMoreShown) {
            MoreFields(input, onChange, isFirst, endError, today, years = input.years(others, firstYear, Dates.yearOf(today)))
        }
    }
}

@Composable
private fun StartFields(
    input: WorkPeriodInput,
    onChange: (WorkPeriodInput) -> Unit,
    isFirst: Boolean,
    error: String?,
    today: String
) {
    DateField(
        label = if (isFirst) "Beginn (optional)" else "Gültig ab",
        date = input.validFrom ?: today,
        onDateChange = { onChange(input.copy(validFrom = it)) },
        modifier = Modifier.fillMaxWidth().testTag("period_valid_from"),
        displayText = input.validFrom?.let { TimeUtils.formatShortDate(it) } ?: "Von Anfang an"
    )
    if (error != null) {
        ErrorText(error, modifier = Modifier.testTag("period_date_error"))
    }
    if (isFirst) {
        if (input.validFrom != null) {
            TextButton(
                onClick = { onChange(input.copy(validFrom = null)) },
                modifier = Modifier.testTag("period_clear_start")
            ) { Text("Beginn entfernen") }
        }
        HintText(
            "Trage hier deinen Jobbeginn ein, wenn du mitten im Jahr angefangen hast. Davor gibt es kein Soll und keinen Urlaub."
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkingTimeFields(input: WorkPeriodInput, onChange: (WorkPeriodInput) -> Unit) {
    FormSection("Arbeitszeit")
    OutlinedTextField(
        value = input.hours,
        onValueChange = { onChange(input.copy(hours = it)) },
        label = { Text("Soll-Stunden / Tag") },
        singleLine = true,
        isError = input.dailyTargetHours == null,
        supportingText = if (input.dailyTargetHours == null) {
            { Text("Bitte eine Zahl bis 24 eingeben, z. B. 7,5") }
        } else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth().testTag("period_hours")
    )

    Text("Arbeitstage", style = MaterialTheme.typography.labelMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So").forEachIndexed { index, label ->
            val day = index + 1
            FilterChip(
                selected = day in input.workDays,
                onClick = {
                    onChange(input.copy(workDays = if (day in input.workDays) input.workDays - day else input.workDays + day))
                },
                label = { Text(label) },
                modifier = Modifier.testTag("period_day_$day")
            )
        }
    }

    DropdownField(
        label = "Rundung",
        options = RoundingMode.entries,
        selected = input.roundingMode,
        optionLabel = { it.displayName },
        onSelect = { onChange(input.copy(roundingMode = it)) },
        testTag = "period_rounding",
        optionTestTag = { "rounding_${it.name}" }
    )
}

@Composable
private fun VacationFields(input: WorkPeriodInput, onChange: (WorkPeriodInput) -> Unit, today: String) {
    val yearlyDays = input.yearlyVacation
    FormSection("Urlaub")
    OutlinedTextField(
        value = input.vacation,
        onValueChange = { onChange(input.copy(vacation = it)) },
        label = { Text("Urlaubstage / Jahr") },
        singleLine = true,
        isError = yearlyDays == null,
        supportingText = {
            Text(
                if (yearlyDays == null) "Bitte ganze Tage eingeben, z. B. 30"
                else "= ${TimeUtils.formatNumber(yearlyDays / 12.0)} Tage pro Monat"
            )
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth().testTag("period_vacation")
    )
    DropdownField(
        label = "Resturlaub verfällt",
        options = listOf(
            LeftoverExpiry.YEAR_END,
            input.leftoverExpiry?.takeIf { it != LeftoverExpiry.YEAR_END } ?: LeftoverExpiry.DEFAULT,
            null
        ),
        selected = input.leftoverExpiry,
        optionLabel = {
            when (it) {
                null -> "Nie"
                LeftoverExpiry.YEAR_END -> "Am Jahresende"
                else -> "Im Folgejahr nach einem Stichtag"
            }
        },
        onSelect = { onChange(input.copy(leftoverExpiry = it)) },
        testTag = "period_leftover",
        optionTestTag = {
            when (it) {
                null -> "leftover_never"
                LeftoverExpiry.YEAR_END -> "leftover_year_end"
                else -> "leftover_date"
            }
        }
    )
    input.leftoverExpiry?.takeIf { it != LeftoverExpiry.YEAR_END }?.let { expiry ->
        // Only day and month count
        DateField(
            label = "Stichtag im Folgejahr",
            date = checkNotNull(LeftoverExpiry.dateIn(Dates.yearOf(today) + 1, expiry)),
            onDateChange = { onChange(input.copy(leftoverExpiry = it.takeLast(5))) },
            modifier = Modifier.fillMaxWidth().testTag("period_leftover_date"),
            displayText = LeftoverExpiry.format(expiry)
        )
    }
}

@Composable
private fun HolidayField(input: WorkPeriodInput, onChange: (WorkPeriodInput) -> Unit) {
    FormSection("Feiertage")
    DropdownField(
        label = "Bundesland",
        options = listOf(null) + FederalState.entries,
        selected = input.federalState,
        optionLabel = { it?.displayName ?: "Nur bundesweite Feiertage" },
        onSelect = { onChange(input.copy(federalState = it)) },
        testTag = "period_federal_state",
        optionTestTag = { "federal_state_${it?.name ?: "none"}" },
        supportingText = "Feiertage, die nur in manchen Gemeinden gelten (z. B. Mariä Himmelfahrt in Bayern), bitte als Sonderurlaub eintragen."
    )
}

@Composable
private fun PrimaryWorkplaceField(
    input: WorkPeriodInput,
    onChange: (WorkPeriodInput) -> Unit,
    locations: List<WorkLocation>
) {
    FormSection("Steuer")
    // May be archived meanwhile
    val workplaces = locations.filter { !it.isHome }.sortedBy { it.isArchived }
    DropdownField(
        label = "Erste Tätigkeitsstätte",
        options = listOf(null) + workplaces.map { it.id },
        selected = input.primaryWorkplaceId,
        optionLabel = { id -> workplaces.firstOrNull { it.id == id }?.label ?: "Keine" },
        onSelect = { onChange(input.copy(primaryWorkplaceId = it)) },
        testTag = "period_primary_workplace",
        optionTestTag = { "primary_workplace_${it ?: "none"}" },
        supportingText = "Der Ort, dem dein Arbeitgeber dich dauerhaft zugeordnet hat. Wichtig für die Entfernungspauschale."
    )
}

@Composable
private fun MoreToggle(isShown: Boolean, onShownChange: (Boolean) -> Unit, hasExtraDays: Boolean) {
    HorizontalDivider()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = if (isShown) "Ausblenden" else "Einblenden") { onShownChange(!isShown) }
            .padding(vertical = 8.dp)
            .testTag("period_more")
    ) {
        Column(Modifier.weight(1f)) {
            Text("Weitere Angaben", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            HintText(if (!hasExtraDays) "Name, Ende und ausgezahlte Überstunden" else "Name, Ende, Arbeitgeberwechsel, Auszahlung und Urlaubskorrektur")
        }
        Icon(if (isShown) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
    }
}

@Composable
private fun MoreFields(
    input: WorkPeriodInput,
    onChange: (WorkPeriodInput) -> Unit,
    isFirst: Boolean,
    error: String?,
    today: String,
    years: IntRange
) {
    OutlinedTextField(
        value = input.name,
        onValueChange = { onChange(input.copy(name = it)) },
        label = { Text("Name (optional)") },
        singleLine = true,
        supportingText = { Text("Z. B. der Arbeitgeber oder „Teilzeit“") },
        modifier = Modifier.fillMaxWidth().testTag("period_name")
    )
    DateField(
        label = "Ende (optional)",
        date = input.validUntil ?: maxOf(today, input.validFrom.orEmpty()),
        onDateChange = { onChange(input.copy(validUntil = it)) },
        modifier = Modifier.fillMaxWidth().testTag("period_valid_until"),
        displayText = input.validUntil?.let { TimeUtils.formatShortDate(it) } ?: "Offen"
    )
    if (error != null) ErrorText(error, modifier = Modifier.testTag("period_end_error"))
    if (input.validUntil != null) {
        TextButton(
            onClick = { onChange(input.copy(validUntil = null)) },
            modifier = Modifier.testTag("period_clear_end")
        ) { Text("Ende entfernen") }
        HintText("Der letzte Tag, der noch zählt. Danach gibt es kein Soll und keinen Urlaub, bis ein neuer Zeitraum beginnt.")
    }
    if (!isFirst) {
        SwitchRow(
            title = "Neuer Arbeitgeber",
            isChecked = input.isNewEmployer,
            onChange = { onChange(input.copy(isNewEmployer = it)) },
            testTag = "period_new_employer",
            hint = "Der Resturlaub beginnt an diesem Tag bei null, auch wenn vorher zu viel genommen wurde. Was offen war, muss der alte Arbeitgeber in der Regel auszahlen."
        )
    }
    OutlinedTextField(
        value = input.paidOut,
        onValueChange = { onChange(input.copy(paidOut = it)) },
        label = { Text("Ausgezahlte Überstunden (optional)") },
        singleLine = true,
        isError = input.paidOutHours == null,
        supportingText = {
            Text(
                if (input.paidOutHours == null) "Bitte eine Zahl eingeben, z. B. 40 oder 12,5"
                else "Alle Stunden zusammen. Sie werden in der Übersicht unter „Gesamt“ abgezogen."
            )
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth().testTag("period_paid_out")
    )
    if (input.extraDays != null) {
        ExtraDaysFields(input.extraDays, years, onChange = { onChange(input.copy(extraDays = it)) })
    }
}

@Composable
private fun FormSection(title: String) {
    HorizontalDivider()
    Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun ExtraDaysFields(texts: Map<Int, String>, years: IntRange, onChange: (Map<Int, String>) -> Unit) {
    var showYears by remember { mutableStateOf(false) }
    val newYears = years.reversed() - texts.keys

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Urlaubskorrektur", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
        Box {
            TextButton(
                onClick = { showYears = true },
                enabled = newYears.isNotEmpty(),
                modifier = Modifier.testTag("period_add_extra")
            ) { Text("Jahr hinzufügen") }
            DropdownMenu(expanded = showYears, onDismissRequest = { showYears = false }) {
                newYears.forEach { year ->
                    DropdownMenuItem(
                        text = { Text("$year") },
                        onClick = {
                            onChange(texts + (year to ""))
                            showYears = false
                        },
                        modifier = Modifier.testTag("extra_year_$year")
                    )
                }
            }
        }
    }
    texts.toSortedMap().forEach { (year, text) ->
        val isInvalid = WorkPeriodInput.parseExtraDays(text) == null
        OutlinedTextField(
            value = text,
            onValueChange = { onChange(texts + (year to it)) },
            label = { Text("Zusatztage $year") },
            singleLine = true,
            isError = isInvalid,
            supportingText = when {
                isInvalid -> ({ Text("Bitte eine Zahl eingeben, z. B. 2 oder -1,5") })
                year !in years -> ({ Text("Liegt nicht in diesem Zeitraum und zählt deshalb nicht") })
                else -> null
            },
            trailingIcon = { DeleteButton("Korrektur für $year entfernen", { onChange(texts - year) }, "remove_extra_$year") },
            modifier = Modifier.fillMaxWidth().testTag("period_extra_$year")
        )
    }
    if (texts.isNotEmpty()) {
        HintText("Z. B. 2 oder -1,5. Nicht genommener Urlaub wird automatisch übertragen, nur Resturlaub aus der Zeit vor deinem ersten Eintrag gehört hierher.")
    }
}
