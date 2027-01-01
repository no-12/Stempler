package net.no_12.stempler.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import net.no_12.stempler.R
import net.no_12.stempler.data.model.LeftoverExpiry
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.domain.VacationAccounts
import net.no_12.stempler.domain.WorkSchedule
import net.no_12.stempler.ui.asString
import net.no_12.stempler.ui.label
import net.no_12.stempler.ui.rangeText
import net.no_12.stempler.ui.textOf
import net.no_12.stempler.ui.workDaysText
import net.no_12.stempler.util.TimeUtils

@Composable
private fun WorkSchedule.titleOf(period: WorkPeriod): String {
    val (from, until) = startAndEndOf(period)
    val range = rangeText(from, until).asString()
    return if (period.name.isBlank()) range else "${period.name}, ${range.replaceFirstChar { it.lowercase() }}"
}

@Composable
private fun WorkPeriod.leftoverText() = when (leftoverExpiry) {
    null -> stringResource(R.string.leftover_never)
    LeftoverExpiry.YEAR_END -> stringResource(R.string.leftover_year_end)
    else -> stringResource(R.string.leftover_until, LeftoverExpiry.format(leftoverExpiry))
}

@Composable
private fun WorkPeriod.summary() =
    stringResource(R.string.period_summary, TimeUtils.formatNumber(dailyTargetHours), workDaysText(TimeUtils.parseWorkDaysCsv(regularWorkDaysCsv)).asString())

@Composable
private fun WorkPeriod.details() = stringResource(
    R.string.period_details, yearlyVacationAllowance, leftoverText(), roundingMode.label.asString(),
    (federalState?.label ?: textOf(R.string.holidays_nationwide)).asString()
)

@Composable
fun WorkPeriod.shortSummary() = stringResource(R.string.period_short_summary, summary(), yearlyVacationAllowance)

@Composable
fun FirstSetupCard(schedule: WorkSchedule, locations: List<WorkLocation>, today: String, onSave: (WorkPeriod) -> Unit) {
    var isEditing by rememberSaveable { mutableStateOf(false) }
    val period = schedule.settingsAt(today)
    AppCard(modifier = Modifier.testTag("first_setup_card"), title = stringResource(R.string.setup_title), spacing = 8.dp) {
        Text(period.summary(), style = MaterialTheme.typography.bodyMedium)
        HintText(period.details())
        HintText(stringResource(R.string.setup_hint))
        OutlinedButton(onClick = { isEditing = true }, modifier = Modifier.testTag("first_setup_edit")) { Text(stringResource(R.string.adjust)) }
    }
    if (isEditing) {
        WorkPeriodDialog(
            period = period,
            others = schedule.periods.filter { it.id != period.id },
            locations = locations,
            today = today,
            onDismiss = { isEditing = false },
            onSave = { changed, _ ->
                onSave(changed)
                isEditing = false
            }
        )
    }
}

@Composable
fun WorkPeriodsCard(
    schedule: WorkSchedule,
    vacationAccounts: VacationAccounts,
    locations: List<WorkLocation>,
    today: String,
    onSave: (WorkPeriod, extraDays: Map<Int, Double>?) -> Unit,
    onDelete: (WorkPeriod) -> Unit
) {
    var editing by rememberSaveable { mutableStateOf<WorkPeriod?>(null) }
    var deleting by rememberSaveable { mutableStateOf<WorkPeriod?>(null) }
    val current = schedule.periodAt(today)

    SettingsListCard(
        title = stringResource(R.string.working_time),
        hint = stringResource(R.string.periods_hint),
        onAdd = { editing = schedule.periods.last().copy(id = 0, validFrom = today, name = "", isNewEmployer = false, validUntil = null, paidOutHours = 0.0) },
        testTag = "work_periods_card",
        addTestTag = "add_period_button"
    ) {
        schedule.periods.asReversed().forEach { period ->
            SettingsRow(
                title = schedule.titleOf(period),
                badge = stringResource(R.string.current).takeIf { period == current },
                summary = period.summary(),
                details = listOfNotNull(
                    period.details(),
                    if (period.isNewEmployer && period != schedule.periods.first()) stringResource(R.string.new_employer) else null,
                    locations.firstOrNull { it.id == period.primaryWorkplaceId }?.let {
                        stringResource(R.string.labelled, stringResource(R.string.primary_workplace), it.label.asString())
                    },
                    if (period.paidOutHours > 0) stringResource(R.string.stats_paid_out, TimeUtils.formatDuration(period.paidOutHours)) else null
                ).joinToString(" • "),
                onEdit = { editing = period },
                testTag = "period_${period.id}",
                action = {
                    if (schedule.periods.size > 1) {
                        DeleteButton(stringResource(R.string.period_delete), { deleting = period }, "delete_period_${period.id}")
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
            extraDays = vacationAccounts.extraDaysOf(period),
            firstYear = vacationAccounts.firstYear,
            onDismiss = { editing = null },
            onSave = { changed, extraDays ->
                onSave(changed, extraDays)
                editing = null
            }
        )
    }

    deleting?.let { period ->
        val before = schedule.periods.getOrNull(schedule.periods.indexOf(period) - 1)
        val consequence = when {
            before == null -> stringResource(R.string.period_delete_next)
            before.validUntil == null -> stringResource(R.string.period_delete_previous)
            else -> stringResource(R.string.period_delete_gap, TimeUtils.formatShortDate(before.validUntil))
        }
        val losesHours = period.paidOutHours > 0
        val losesCorrections = vacationAccounts.extraDaysOf(period).isNotEmpty()
        val lost = when {
            losesHours && losesCorrections -> stringResource(R.string.period_delete_loses_both)
            losesHours -> stringResource(R.string.period_delete_loses_hours)
            losesCorrections -> stringResource(R.string.period_delete_loses_corrections)
            else -> null
        }
        DeleteSettingDialog(
            title = stringResource(R.string.period_delete_title),
            text = listOfNotNull(consequence, lost, stringResource(R.string.period_delete_recalculated)).joinToString(" "),
            onConfirm = {
                onDelete(period)
                deleting = null
            },
            onDismiss = { deleting = null },
            confirmTestTag = "confirm_delete_period"
        )
    }
}
