package net.no_12.stempler.ui.screens

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import net.no_12.stempler.ui.components.KpiCard
import net.no_12.stempler.domain.PeriodUnit
import net.no_12.stempler.ui.components.PeriodSwitcher
import net.no_12.stempler.ui.components.AppCard
import net.no_12.stempler.ui.components.WeekDaysCard
import net.no_12.stempler.ui.components.WorkplacesCard
import net.no_12.stempler.ui.components.swipePeriods
import net.no_12.stempler.util.TimeUtils
import java.util.Locale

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

        // Primary KPI Cards Grid (2x2)
        item {
            val overtime = overview.balance.overtimeHours
            val isPositiveOvertime = overtime >= 0.0
            val overtimeColor = if (isPositiveOvertime) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
            val overtimeContainer =
                if (isPositiveOvertime) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.errorContainer
            val account = report.vacation
            val rounding = "Rundung: " + (report.roundingModes.singleOrNull()?.displayName ?: "je nach Zeitraum")

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                KpiRow {
                    KpiCard(
                        label = "Arbeitszeit",
                        icon = Icons.Default.Schedule,
                        value = TimeUtils.formatDecimalHours(overview.workedTime.roundedHours),
                        hints = overview.calculation + "(Exakt: ${TimeUtils.formatDecimalHours(overview.workedTime.netHours)})" + rounding,
                        valueColor = MaterialTheme.colorScheme.primary,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        modifier = Modifier.weight(1f).fillMaxHeight().testTag("kpi_worked_hours")
                    )
                    KpiCard(
                        label = "Überstunden",
                        icon = if (isPositiveOvertime) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                        value = (if (overtime > 0) "+" else "") + TimeUtils.formatDecimalHours(overtime),
                        hints = listOf(overview.balance.countedUntil?.let { "Stand: ${TimeUtils.formatShortDate(it)}" } ?: "Noch kein Soll fällig"),
                        iconTint = overtimeColor,
                        valueColor = overtimeColor,
                        color = overtimeContainer.copy(alpha = 0.5f),
                        modifier = Modifier.weight(1f).fillMaxHeight().testTag("kpi_overtime")
                    )
                }
                KpiRow {
                    KpiCard(
                        label = "Krankheit",
                        icon = Icons.Default.EventBusy,
                        value = String.format(Locale.GERMAN, "%.1f Tage", overview.sickDays),
                        hints = listOf("Lohnfortzahlung"),
                        iconTint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f).fillMaxHeight().testTag("kpi_sick_days")
                    )
                    KpiCard(
                        label = "Urlaub",
                        icon = Icons.Default.Work,
                        value = String.format(Locale.GERMAN, "%.1f Tage", overview.vacationDays),
                        hints = listOfNotNull(
                            "Rest: ${TimeUtils.formatDays(account.remaining.coerceAtLeast(0.0))} von ${TimeUtils.formatDays(account.total)}",
                            account.leftoverUntil?.takeIf { account.openLeftover > 0 }?.let {
                                "davon ${TimeUtils.formatDays(account.openLeftover)} bis ${TimeUtils.formatDayAndMonth(it)}"
                            }
                        ),
                        modifier = Modifier.weight(1f).fillMaxHeight().testTag("kpi_vacation_days")
                    )
                }
            }
        }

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

/** Two cards of the same height. */
@Composable
private fun KpiRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}
