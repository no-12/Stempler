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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import net.no_12.stempler.R
import net.no_12.stempler.data.model.FederalState
import net.no_12.stempler.data.model.LeftoverExpiry
import net.no_12.stempler.data.model.RoundingMode
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.domain.PeriodError
import net.no_12.stempler.domain.WorkPeriodInput
import net.no_12.stempler.domain.isFirstAmong
import net.no_12.stempler.ui.asString
import net.no_12.stempler.ui.dayOfWeekName
import net.no_12.stempler.ui.label
import net.no_12.stempler.ui.text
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
        title = if (period.id == 0L) stringResource(R.string.period_new) else stringResource(R.string.period_edit),
        onDismiss = onDismiss,
        confirmText = stringResource(R.string.save),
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
    error: PeriodError?,
    today: String
) {
    DateField(
        label = if (isFirst) stringResource(R.string.period_start_optional) else stringResource(R.string.period_valid_from),
        date = input.validFrom ?: today,
        onDateChange = { onChange(input.copy(validFrom = it)) },
        modifier = Modifier.fillMaxWidth().testTag("period_valid_from"),
        displayText = input.validFrom?.let { TimeUtils.formatShortDate(it) } ?: stringResource(R.string.range_open)
    )
    if (error != null) {
        ErrorText(error.text.asString(), modifier = Modifier.testTag("period_date_error"))
    }
    if (isFirst) {
        if (input.validFrom != null) {
            TextButton(
                onClick = { onChange(input.copy(validFrom = null)) },
                modifier = Modifier.testTag("period_clear_start")
            ) { Text(stringResource(R.string.period_clear_start)) }
        }
        HintText(
            stringResource(R.string.period_start_hint)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkingTimeFields(input: WorkPeriodInput, onChange: (WorkPeriodInput) -> Unit) {
    FormSection(stringResource(R.string.working_time))
    OutlinedTextField(
        value = input.hours,
        onValueChange = { onChange(input.copy(hours = it)) },
        label = { Text(stringResource(R.string.period_hours)) },
        singleLine = true,
        isError = input.dailyTargetHours == null,
        supportingText = if (input.dailyTargetHours == null) {
            { Text(stringResource(R.string.period_hours_error)) }
        } else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth().testTag("period_hours")
    )

    Text(stringResource(R.string.work_days), style = MaterialTheme.typography.labelMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (1..7).forEach { day ->
            FilterChip(
                selected = day in input.workDays,
                onClick = {
                    onChange(input.copy(workDays = if (day in input.workDays) input.workDays - day else input.workDays + day))
                },
                label = { Text(dayOfWeekName(day).asString()) },
                modifier = Modifier.testTag("period_day_$day")
            )
        }
    }

    DropdownField(
        label = stringResource(R.string.rounding),
        options = RoundingMode.entries,
        selected = input.roundingMode,
        optionLabel = { it.label.asString() },
        onSelect = { onChange(input.copy(roundingMode = it)) },
        testTag = "period_rounding",
        optionTestTag = { "rounding_${it.name}" }
    )
}

@Composable
private fun VacationFields(input: WorkPeriodInput, onChange: (WorkPeriodInput) -> Unit, today: String) {
    val yearlyDays = input.yearlyVacation
    FormSection(stringResource(R.string.vacation))
    OutlinedTextField(
        value = input.vacation,
        onValueChange = { onChange(input.copy(vacation = it)) },
        label = { Text(stringResource(R.string.period_vacation)) },
        singleLine = true,
        isError = yearlyDays == null,
        supportingText = {
            Text(
                if (yearlyDays == null) stringResource(R.string.period_vacation_error)
                else stringResource(R.string.period_vacation_monthly, TimeUtils.formatNumber(yearlyDays / 12.0))
            )
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth().testTag("period_vacation")
    )
    DropdownField(
        label = stringResource(R.string.period_leftover),
        options = listOf(
            LeftoverExpiry.YEAR_END,
            input.leftoverExpiry?.takeIf { it != LeftoverExpiry.YEAR_END } ?: LeftoverExpiry.DEFAULT,
            null
        ),
        selected = input.leftoverExpiry,
        optionLabel = {
            when (it) {
                null -> stringResource(R.string.never)
                LeftoverExpiry.YEAR_END -> stringResource(R.string.at_year_end)
                else -> stringResource(R.string.after_cutoff)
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
            label = stringResource(R.string.cutoff_date),
            date = checkNotNull(LeftoverExpiry.dateIn(Dates.yearOf(today) + 1, expiry)),
            onDateChange = { onChange(input.copy(leftoverExpiry = it.takeLast(5))) },
            modifier = Modifier.fillMaxWidth().testTag("period_leftover_date"),
            displayText = LeftoverExpiry.format(expiry)
        )
    }
}

@Composable
private fun HolidayField(input: WorkPeriodInput, onChange: (WorkPeriodInput) -> Unit) {
    FormSection(stringResource(R.string.holidays))
    DropdownField(
        label = stringResource(R.string.federal_state),
        options = listOf(null) + FederalState.entries,
        selected = input.federalState,
        optionLabel = { it?.label?.asString() ?: stringResource(R.string.holidays_nationwide_only) },
        onSelect = { onChange(input.copy(federalState = it)) },
        testTag = "period_federal_state",
        optionTestTag = { "federal_state_${it?.name ?: "none"}" },
        supportingText = stringResource(R.string.federal_state_hint)
    )
}

@Composable
private fun PrimaryWorkplaceField(
    input: WorkPeriodInput,
    onChange: (WorkPeriodInput) -> Unit,
    locations: List<WorkLocation>
) {
    FormSection(stringResource(R.string.tax))
    // May be archived meanwhile
    val workplaces = locations.filter { !it.isHome }.sortedBy { it.isArchived }
    DropdownField(
        label = stringResource(R.string.primary_workplace),
        options = listOf(null) + workplaces.map { it.id },
        selected = input.primaryWorkplaceId,
        optionLabel = { id -> workplaces.firstOrNull { it.id == id }?.label?.asString() ?: stringResource(R.string.none) },
        onSelect = { onChange(input.copy(primaryWorkplaceId = it)) },
        testTag = "period_primary_workplace",
        optionTestTag = { "primary_workplace_${it ?: "none"}" },
        supportingText = stringResource(R.string.primary_workplace_hint)
    )
}

@Composable
private fun MoreToggle(isShown: Boolean, onShownChange: (Boolean) -> Unit, hasExtraDays: Boolean) {
    HorizontalDivider()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = if (isShown) stringResource(R.string.hide) else stringResource(R.string.show)) { onShownChange(!isShown) }
            .padding(vertical = 8.dp)
            .testTag("period_more")
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.more_fields), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            HintText(if (!hasExtraDays) stringResource(R.string.more_fields_short) else stringResource(R.string.more_fields_all))
        }
        Icon(if (isShown) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
    }
}

@Composable
private fun MoreFields(
    input: WorkPeriodInput,
    onChange: (WorkPeriodInput) -> Unit,
    isFirst: Boolean,
    error: PeriodError?,
    today: String,
    years: IntRange
) {
    OutlinedTextField(
        value = input.name,
        onValueChange = { onChange(input.copy(name = it)) },
        label = { Text(stringResource(R.string.period_name)) },
        singleLine = true,
        supportingText = { Text(stringResource(R.string.period_name_hint)) },
        modifier = Modifier.fillMaxWidth().testTag("period_name")
    )
    DateField(
        label = stringResource(R.string.period_end),
        date = input.validUntil ?: maxOf(today, input.validFrom.orEmpty()),
        onDateChange = { onChange(input.copy(validUntil = it)) },
        modifier = Modifier.fillMaxWidth().testTag("period_valid_until"),
        displayText = input.validUntil?.let { TimeUtils.formatShortDate(it) } ?: stringResource(R.string.period_end_open)
    )
    if (error != null) ErrorText(error.text.asString(), modifier = Modifier.testTag("period_end_error"))
    if (input.validUntil != null) {
        TextButton(
            onClick = { onChange(input.copy(validUntil = null)) },
            modifier = Modifier.testTag("period_clear_end")
        ) { Text(stringResource(R.string.period_clear_end)) }
        HintText(stringResource(R.string.period_end_hint))
    }
    if (!isFirst) {
        SwitchRow(
            title = stringResource(R.string.new_employer),
            isChecked = input.isNewEmployer,
            onChange = { onChange(input.copy(isNewEmployer = it)) },
            testTag = "period_new_employer",
            hint = stringResource(R.string.new_employer_hint)
        )
    }
    OutlinedTextField(
        value = input.paidOut,
        onValueChange = { onChange(input.copy(paidOut = it)) },
        label = { Text(stringResource(R.string.period_paid_out)) },
        singleLine = true,
        isError = input.paidOutHours == null,
        supportingText = {
            Text(
                if (input.paidOutHours == null) stringResource(R.string.period_paid_out_error)
                else stringResource(R.string.period_paid_out_hint)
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
        Text(stringResource(R.string.vacation_correction), style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
        Box {
            TextButton(
                onClick = { showYears = true },
                enabled = newYears.isNotEmpty(),
                modifier = Modifier.testTag("period_add_extra")
            ) { Text(stringResource(R.string.add_year)) }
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
            label = { Text(stringResource(R.string.extra_days, year)) },
            singleLine = true,
            isError = isInvalid,
            supportingText = when {
                isInvalid -> ({ Text(stringResource(R.string.extra_days_error)) })
                year !in years -> ({ Text(stringResource(R.string.extra_days_ignored)) })
                else -> null
            },
            trailingIcon = { DeleteButton(stringResource(R.string.extra_days_remove, year), { onChange(texts - year) }, "remove_extra_$year") },
            modifier = Modifier.fillMaxWidth().testTag("period_extra_$year")
        )
    }
    if (texts.isNotEmpty()) {
        HintText(stringResource(R.string.extra_days_hint))
    }
}
