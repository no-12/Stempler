package net.no_12.stempler.ui.screens

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BeachAccess
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import net.no_12.stempler.ui.components.KpiCard
import net.no_12.stempler.data.model.RoundingMode
import net.no_12.stempler.domain.Overview
import net.no_12.stempler.domain.PeriodReport
import net.no_12.stempler.domain.PeriodUnit
import net.no_12.stempler.domain.WorkBalance
import net.no_12.stempler.ui.components.HintText
import net.no_12.stempler.ui.components.PeriodSwitcher
import net.no_12.stempler.ui.components.AppCard
import net.no_12.stempler.ui.components.WeekDaysCard
import net.no_12.stempler.ui.components.WorkplacesCard
import net.no_12.stempler.ui.components.swipePeriods
import net.no_12.stempler.util.TimeUtils

@Composable
fun StatisticsTab(viewModel: StatisticsViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    StatisticsScreen(
        state = state ?: return,
        onUnitChange = viewModel::setUnit,
        onMove = viewModel::move,
        onToday = viewModel::showToday
    )
}

@OptIn(ExperimentalFoundationApi::class) // stickyHeader
@Composable
fun StatisticsScreen(
    state: StatisticsUiState,
    onUnitChange: (PeriodUnit) -> Unit,
    onMove: (step: Int) -> Unit,
    onToday: () -> Unit
) {
    val unit = state.unit
    val report = state.report
    val overview = report.overview
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .swipePeriods(onMove)
            .testTag("statistics_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        state.total?.let { item { TotalOvertimeCard(it) } }

        item {
            val units = listOf(PeriodUnit.WEEK to "Woche", PeriodUnit.MONTH to "Monat", PeriodUnit.YEAR to "Jahr")
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth().testTag("stats_view_mode_toggle")
            ) {
                units.forEachIndexed { index, (option, label) ->
                    SegmentedButton(
                        selected = option == unit,
                        onClick = { onUnitChange(option) },
                        shape = SegmentedButtonDefaults.itemShape(index, units.size),
                        modifier = Modifier.testTag("stats_${option.name}")
                    ) { Text(label) }
                }
            }
        }

        // Stays visible, so that it is always clear what is shown and what swiping leads to
        stickyHeader {
            Box(Modifier.background(MaterialTheme.colorScheme.background).padding(vertical = 8.dp)) {
                AppCard(isCompact = true) {
                    PeriodSwitcher(
                        label = report.title,
                        unit = unit,
                        onMove = onMove,
                        testTag = "period",
                        subtitle = report.subtitle,
                        onToday = onToday,
                        isTodayEnabled = !state.isCurrent
                    )
                }
            }
        }

        item { KeyFigures(report) }

        if (report.weekDays.isNotEmpty()) item { WeekDaysCard(report.weekDays) }

        item { WorkplacesCard(report.commutes, report.homeOffice, report.hasPrimaryWorkplace, report.unknownPlaceDays) }

        // Export / Share Button
        item {
            FilledTonalButton(
                onClick = {
                    val sendIntent = Intent().apply {
                        action = Intent.ACTION_SEND
                        putExtra(Intent.EXTRA_TEXT, report.text)
                        type = "text/plain"
                    }
                    val shareIntent = Intent.createChooser(sendIntent, "Bericht teilen")
                    context.startActivity(shareIntent)
                },
                modifier = Modifier.fillMaxWidth().testTag("share_summary_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Share, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Bericht exportieren / teilen")
            }
        }
    }
}

/** Does not depend on the period, so it stands above its selection. */
@Composable
private fun TotalOvertimeCard(total: WorkBalance.Total) {
    AppCard(modifier = Modifier.testTag("total_overtime").semantics(mergeDescendants = true) {}, isCompact = true) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Überstunden gesamt", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                HintText("${TimeUtils.formatShortDate(total.since)} – ${TimeUtils.formatShortDate(total.until)}")
            }
            Text(
                TimeUtils.formatSignedHours(total.overtimeHours),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = overtimeColor(total.overtimeHours)
            )
        }
    }
}

@Composable
private fun overtimeColor(hours: Double) =
    if (hours >= 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error

/** Only the results, how the overtime is calculated is shown on demand. */
@Composable
private fun KeyFigures(report: PeriodReport) {
    val overview = report.overview
    val balance = overview.balance
    val overtime = balance.overtimeHours
    val account = report.vacation
    var showCalculation by rememberSaveable { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        KpiRow { modifier ->
            KpiCard(
                label = "Arbeitszeit",
                icon = Icons.Default.Schedule,
                value = TimeUtils.formatDecimalHours(overview.workedTime.roundedHours),
                hints = listOfNotNull(
                    "Soll bisher: ${TimeUtils.formatDecimalHours(balance.targetHours)}".takeIf { balance.targetHours > 0 },
                    "Abwesenheit: ${TimeUtils.formatDecimalHours(balance.creditedHours)}".takeIf { balance.creditedHours > 0 },
                    "Rundung: ${roundingText(report.roundingModes)}"
                ),
                valueColor = MaterialTheme.colorScheme.primary,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                modifier = modifier.testTag("kpi_worked_hours")
            )
            KpiCard(
                label = "Überstunden",
                icon = if (overtime >= 0) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                value = TimeUtils.formatSignedHours(overtime),
                hints = listOf(balance.countedUntil?.let { "Stand: ${TimeUtils.formatShortDate(it)}" } ?: "Noch kein Soll fällig"),
                iconTint = overtimeColor(overtime),
                valueColor = overtimeColor(overtime),
                color = (if (overtime >= 0) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.errorContainer)
                    .copy(alpha = 0.5f),
                modifier = modifier.testTag("kpi_overtime"),
                onClick = { showCalculation = !showCalculation },
                trailing = {
                    Icon(
                        if (showCalculation) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (showCalculation) "Rechnung ausblenden" else "Rechnung einblenden",
                        modifier = Modifier.size(20.dp)
                    )
                }
            )
        }
        if (showCalculation) CalculationCard(overview)
        KpiRow { modifier ->
            KpiCard(
                label = "Krankheit",
                icon = Icons.Default.EventBusy,
                value = daysText(overview.sickDays),
                hints = emptyList(),
                iconTint = MaterialTheme.colorScheme.error,
                modifier = modifier.testTag("kpi_sick_days")
            )
            KpiCard(
                label = "Urlaub",
                icon = Icons.Default.BeachAccess,
                value = daysText(overview.vacationDays),
                hints = listOfNotNull(
                    "Rest: ${TimeUtils.formatDays(account.remaining.coerceAtLeast(0.0))} von ${TimeUtils.formatDays(account.total)}",
                    account.leftoverUntil?.takeIf { account.openLeftover > 0 }?.let {
                        "davon ${TimeUtils.formatDays(account.openLeftover)} bis ${TimeUtils.formatDayAndMonth(it)}"
                    }
                ),
                modifier = modifier.testTag("kpi_vacation_days")
            )
        }
    }
}

private fun daysText(days: Double) = "${TimeUtils.formatDays(days)} ${if (days == 1.0) "Tag" else "Tage"}"

private fun roundingText(modes: Set<RoundingMode>): String {
    val mode = modes.singleOrNull() ?: return "je nach Zeitraum"
    return if (mode == RoundingMode.EXACT) "keine" else "${mode.minutes} Min."
}

@Composable
private fun CalculationCard(overview: Overview) {
    AppCard(modifier = Modifier.testTag("overtime_calculation"), isCompact = true, spacing = 4.dp) {
        val lines = overview.calculation
        lines.forEachIndexed { index, line ->
            val isResult = index == lines.lastIndex
            if (isResult) HorizontalDivider()
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.semantics(mergeDescendants = true) {}
            ) {
                val weight = if (isResult) FontWeight.Bold else null
                Text(line.label, style = MaterialTheme.typography.bodyMedium, fontWeight = weight, modifier = Modifier.weight(1f))
                Text(line.value, style = MaterialTheme.typography.bodyMedium, fontWeight = weight)
            }
        }
        val worked = overview.workedTime
        if (worked.netMinutes != worked.roundedMinutes) {
            HintText("Arbeitszeit ohne Rundung: ${TimeUtils.formatDecimalHours(worked.netHours)}")
        }
    }
}

/** Two cards of the same height, below each other if they are too narrow for the font size. */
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

/** With the normal font size. */
private val MIN_KPI_ROW_WIDTH = 320.dp
