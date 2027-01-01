package net.no_12.stempler.ui.screens

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.BeachAccess
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.YearMonth
import net.no_12.stempler.R
import net.no_12.stempler.data.model.RoundingMode
import net.no_12.stempler.domain.PeriodReport
import net.no_12.stempler.domain.PeriodUnit
import net.no_12.stempler.domain.VacationAccount
import net.no_12.stempler.ui.CalculationText
import net.no_12.stempler.ui.asString
import net.no_12.stempler.ui.calculationTexts
import net.no_12.stempler.ui.components.AppCard
import net.no_12.stempler.ui.components.ChoiceRow
import net.no_12.stempler.ui.components.KpiCard
import net.no_12.stempler.ui.components.PeriodJump
import net.no_12.stempler.ui.components.PeriodSwitcher
import net.no_12.stempler.ui.components.PlaceDaysCard
import net.no_12.stempler.ui.components.WeekDaysCard
import net.no_12.stempler.ui.components.WorkplacesCard
import net.no_12.stempler.ui.components.swipePeriods
import net.no_12.stempler.ui.daysText
import net.no_12.stempler.ui.resolve
import net.no_12.stempler.ui.subtitle
import net.no_12.stempler.ui.text
import net.no_12.stempler.ui.title
import net.no_12.stempler.util.TimeUtils

@Composable
fun StatisticsTab(viewModel: StatisticsViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    StatisticsScreen(
        state = state ?: return,
        onUnitChange = viewModel::setUnit,
        onMove = viewModel::move,
        onJump = viewModel::show,
        onToday = viewModel::showToday
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StatisticsScreen(
    state: StatisticsUiState,
    onUnitChange: (PeriodUnit) -> Unit,
    onMove: (step: Int) -> Unit,
    onJump: (YearMonth) -> Unit,
    onToday: () -> Unit
) {
    val unit = state.unit
    val report = state.report
    val context = LocalContext.current
    val shareTitle = stringResource(R.string.share_chooser)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .swipePeriods(onMove)
            .testTag("statistics_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            val units = listOf(
                PeriodUnit.WEEK to stringResource(R.string.week),
                PeriodUnit.MONTH to stringResource(R.string.month),
                PeriodUnit.YEAR to stringResource(R.string.year),
                PeriodUnit.EMPLOYMENT to stringResource(R.string.employment_total)
            )
            ChoiceRow(units, unit, onUnitChange, { "stats_${it.name}" }, Modifier.testTag("stats_view_mode_toggle"))
        }

        stickyHeader {
            Box(Modifier.background(MaterialTheme.colorScheme.background).padding(vertical = 8.dp)) {
                AppCard(isCompact = true) {
                    PeriodSwitcher(
                        label = report.title.asString(),
                        unit = unit,
                        onMove = onMove,
                        testTag = "period",
                        subtitle = report.subtitle?.asString(),
                        onToday = onToday,
                        isTodayEnabled = !state.isCurrent,
                        jump = PeriodJump(state.month, state.years, onJump).takeIf { unit != PeriodUnit.EMPLOYMENT },
                        canMove = { if (it < 0) state.hasPrevious else state.hasNext }
                    )
                }
            }
        }

        item { KeyFigures(report) }

        if (report.weekDays.isNotEmpty()) item { WeekDaysCard(report.weekDays) }

        item {
            if (report.placeDays != null) PlaceDaysCard(report.placeDays, report.unknownPlaceDays)
            else WorkplacesCard(report.commutes, report.homeOffice, report.hasPrimaryWorkplace, report.unknownPlaceDays)
        }

        item {
            FilledTonalButton(
                onClick = {
                    val sendIntent = Intent().apply {
                        action = Intent.ACTION_SEND
                        putExtra(Intent.EXTRA_TEXT, report.text.resolve(context.resources))
                        type = "text/plain"
                    }
                    val shareIntent = Intent.createChooser(sendIntent, shareTitle)
                    context.startActivity(shareIntent)
                },
                modifier = Modifier.fillMaxWidth().testTag("share_summary_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Share, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.share_report))
            }
        }
    }
}

@Composable
private fun overtimeColor(hours: Double) =
    if (hours >= 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error

@Composable
private fun KeyFigures(report: PeriodReport) {
    val overview = report.overview
    val balance = overview.balance
    val overtime = overview.overtimeHours
    val account = report.vacation
    var showCalculation by rememberSaveable { mutableStateOf(false) }
    var showVacation by rememberSaveable { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        KpiRow { modifier ->
            KpiCard(
                label = stringResource(R.string.working_time),
                icon = Icons.Default.Schedule,
                value = TimeUtils.formatDuration(overview.workedTime.roundedHours),
                hints = listOfNotNull(
                    stringResource(R.string.stats_target, TimeUtils.formatDuration(balance.targetHours)).takeIf { balance.targetHours > 0 },
                    stringResource(R.string.stats_absence, TimeUtils.formatDuration(balance.creditedHours)).takeIf { balance.creditedHours > 0 },
                    roundingText(report.roundingModes).let { rounding ->
                        val time = overview.workedTime
                        if (time.netMinutes == time.roundedMinutes) stringResource(R.string.stats_rounding, rounding)
                        else stringResource(R.string.stats_rounding_exact, rounding, TimeUtils.formatDuration(time.netMinutes))
                    }
                ),
                valueColor = MaterialTheme.colorScheme.primary,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                modifier = modifier.testTag("kpi_worked_hours")
            )
            KpiCard(
                label = stringResource(R.string.overtime),
                icon = if (overtime >= 0) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                value = TimeUtils.formatSignedDuration(overtime),
                hints = listOfNotNull(
                    balance.countedUntil?.let { stringResource(R.string.stats_until, TimeUtils.formatShortDate(it)) } ?: stringResource(R.string.stats_nothing_due),
                    stringResource(R.string.stats_paid_out, TimeUtils.formatDuration(overview.paidOutHours)).takeIf { overview.paidOutHours > 0 }
                ),
                iconTint = overtimeColor(overtime),
                valueColor = overtimeColor(overtime),
                color = (if (overtime >= 0) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.errorContainer)
                    .copy(alpha = 0.5f),
                modifier = modifier.testTag("kpi_overtime"),
                onClick = { showCalculation = !showCalculation },
                trailing = { ExpandIcon(showCalculation) }
            )
        }
        if (showCalculation) CalculationCard(overview.calculationTexts, "overtime_calculation")
        KpiRow { modifier ->
            KpiCard(
                label = stringResource(R.string.sickness),
                icon = Icons.Default.EventBusy,
                value = daysText(overview.sickDays).asString(),
                hints = emptyList(),
                iconTint = MaterialTheme.colorScheme.error,
                modifier = modifier.testTag("kpi_sick_days")
            )
            KpiCard(
                label = stringResource(R.string.vacation),
                icon = Icons.Default.BeachAccess,
                value = daysText(overview.vacationDays).asString(),
                hints = report.vacationAtEnd?.let {
                    listOf(if (it < 0) stringResource(R.string.stats_over_at_end, daysText(-it).asString()) else stringResource(R.string.stats_left_at_end, daysText(it).asString()))
                } ?: listOfNotNull(
                    if (account.remaining < 0) stringResource(R.string.stats_over, daysText(-account.remaining).asString())
                    else stringResource(R.string.stats_left, TimeUtils.formatNumber(account.remaining), TimeUtils.formatNumber(account.total)),
                    account.leftoverUntil?.takeIf { account.openLeftover > 0 }?.let {
                        stringResource(R.string.stats_left_until, TimeUtils.formatNumber(account.openLeftover), TimeUtils.formatDayAndMonth(it))
                    },
                    account.changeNote()
                ),
                modifier = modifier.testTag("kpi_vacation_days"),
                onClick = { showVacation = !showVacation },
                trailing = { ExpandIcon(showVacation) }
            )
        }
        if (showVacation) CalculationCard(account.calculationTexts, "vacation_calculation", title = stringResource(R.string.vacation_calculation_title, account.year))
    }
}

@Composable
private fun roundingText(modes: Set<RoundingMode>): String {
    val mode = modes.singleOrNull() ?: return stringResource(R.string.rounding_varies)
    return if (mode == RoundingMode.EXACT) stringResource(R.string.rounding_none) else stringResource(R.string.minutes_short, mode.minutes)
}

@Composable
private fun ExpandIcon(isExpanded: Boolean) = Icon(
    if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
    contentDescription = if (isExpanded) stringResource(R.string.calculation_hide) else stringResource(R.string.calculation_show),
    modifier = Modifier.size(20.dp)
)

@Composable
private fun CalculationCard(lines: List<CalculationText>, testTag: String, title: String? = null) {
    AppCard(modifier = Modifier.testTag(testTag), isCompact = true, spacing = 4.dp) {
        title?.let { Text(it, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) }
        lines.forEachIndexed { index, line ->
            val isResult = index == lines.lastIndex
            if (isResult) HorizontalDivider()
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.semantics(mergeDescendants = true) {}
            ) {
                val weight = if (isResult) FontWeight.Bold else null
                Text(line.label.asString(), style = MaterialTheme.typography.bodyMedium, fontWeight = weight, modifier = Modifier.weight(1f))
                Text(line.value, style = MaterialTheme.typography.bodyMedium, fontWeight = weight)
            }
        }
    }
}

/** Null unless days are lost at a future change of employer. */
@Composable
private fun VacationAccount.changeNote(): String? = employerChange?.takeIf { openUntilChange > 0 }?.let {
    stringResource(R.string.stats_change_note, TimeUtils.formatNumber(openUntilChange), TimeUtils.formatDayAndMonth(it))
}

@Composable
private fun KpiRow(cards: @Composable (Modifier) -> Unit) {
    BoxWithConstraints {
        if (maxWidth / LocalDensity.current.fontScale >= MIN_KPI_ROW_WIDTH) {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                cards(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { cards(Modifier) }
        }
    }
}

private val MIN_KPI_ROW_WIDTH = 320.dp
