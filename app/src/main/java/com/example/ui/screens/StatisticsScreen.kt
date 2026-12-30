package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.KpiCard
import com.example.ui.components.PeriodUnit
import com.example.ui.components.PeriodSwitcher
import com.example.ui.components.AppCard
import com.example.data.model.Absence
import com.example.data.model.RoadDistance
import com.example.data.model.WorkLocation
import com.example.data.model.WorkSession
import com.example.ui.MainViewModel
import com.example.ui.components.WorkplacesCard
import com.example.ui.rememberToday
import com.example.util.Commutes
import com.example.util.HomeOffice
import com.example.util.formatDays
import com.example.util.TimeUtils
import com.example.util.WorkBalance
import com.example.util.VacationAccounts
import com.example.util.WorkSchedule
import java.util.Locale

@Composable
fun StatisticsScreen(
    viewModel: MainViewModel,
    sessions: List<WorkSession>,
    locations: List<WorkLocation>,
    roadDistances: List<RoadDistance>,
    absences: List<Absence>,
    schedule: WorkSchedule,
    vacationAccounts: VacationAccounts,
    selectedYear: Int,
    selectedMonth: Int,
    onPeriodChange: (year: Int, month: Int) -> Unit
) {
    val context = LocalContext.current
    var isYearlyView by remember { mutableStateOf(false) }

    val today = rememberToday()
    val monthData = remember(today, sessions, absences, schedule, selectedYear, selectedMonth) {
        viewModel.calculateMonthlyOverview(sessions, absences, schedule, selectedYear, selectedMonth)
    }

    val yearData = remember(today, sessions, absences, schedule, selectedYear) {
        viewModel.calculateYearlyOverview(sessions, absences, schedule, selectedYear)
    }

    val (from, to) = if (isYearlyView) WorkBalance.yearRange(selectedYear)
    else WorkBalance.monthRange(selectedYear, selectedMonth)
    val roundingModes = remember(schedule, from, to) { schedule.roundingModes(from, to) }
    val commutes = remember(sessions, locations, roadDistances, schedule, from, to) {
        Commutes.summarize(sessions, locations, roadDistances, schedule, from, to)
    }
    val homeOffice = remember(sessions, locations, schedule, from, to) {
        HomeOffice.summarize(sessions, locations, schedule, from, to)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("statistics_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Toggle Month / Year
        item {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth().testTag("stats_view_mode_toggle")
            ) {
                SegmentedButton(
                    selected = !isYearlyView,
                    onClick = { isYearlyView = false },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                ) {
                    Text("Monatsüberblick")
                }
                SegmentedButton(
                    selected = isYearlyView,
                    onClick = { isYearlyView = true },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                ) {
                    Text("Jahresüberblick")
                }
            }
        }

        item {
            AppCard(isCompact = true) {
                PeriodSwitcher(
                    label = if (isYearlyView) "$selectedYear" else "${monthData.monthName} $selectedYear",
                    unit = if (isYearlyView) PeriodUnit.YEAR else PeriodUnit.MONTH,
                    onMove = { step ->
                        if (isYearlyView) onPeriodChange(selectedYear + step, selectedMonth)
                        else {
                            val index = selectedYear * 12 + (selectedMonth - 1) + step
                            onPeriodChange(index / 12, index % 12 + 1)
                        }
                    },
                    testTag = "period",
                    subtitle = "Rundung: " + (roundingModes.singleOrNull()?.displayName ?: "je nach Zeitraum")
                )
            }
        }

        // Primary KPI Cards Grid (2x2)
        item {
            val workedHours = if (isYearlyView) yearData.totalWorkedHoursRounded else monthData.totalWorkedHoursRounded
            val workedHoursExact = if (isYearlyView) yearData.totalWorkedHoursExact else monthData.totalWorkedHoursExact
            val targetHours = if (isYearlyView) yearData.targetHours else monthData.targetHours
            val overtime = if (isYearlyView) yearData.overtimeHours else monthData.overtimeHours
            val balanceUntil = if (isYearlyView) yearData.balanceUntil else monthData.balanceUntil
            val sickDays = if (isYearlyView) yearData.totalSickDays else monthData.sickDaysCount
            val vacationDays = if (isYearlyView) yearData.totalVacationDays else monthData.vacationDaysCount

            val isPositiveOvertime = overtime >= 0.0
            val overtimeColor = if (isPositiveOvertime) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
            val overtimeContainer =
                if (isPositiveOvertime) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.errorContainer
            val account = vacationAccounts.of(selectedYear)

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                KpiRow {
                    KpiCard(
                        label = "Gearbeitet",
                        icon = Icons.Default.Schedule,
                        value = TimeUtils.formatDecimalHours(workedHours),
                        hints = listOf(
                            "Soll bisher: ${TimeUtils.formatDecimalHours(targetHours)}",
                            "(Exakt: ${TimeUtils.formatDecimalHours(workedHoursExact)})"
                        ),
                        valueColor = MaterialTheme.colorScheme.primary,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        modifier = Modifier.weight(1f).fillMaxHeight().testTag("kpi_worked_hours")
                    )
                    KpiCard(
                        label = "Überstunden",
                        icon = if (isPositiveOvertime) Icons.Default.TrendingUp else Icons.Default.TrendingDown,
                        value = (if (overtime > 0) "+" else "") + TimeUtils.formatDecimalHours(overtime),
                        hints = listOf(balanceUntil?.let { "Stand: ${TimeUtils.formatShortDate(it)}" } ?: "Noch kein Soll fällig"),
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
                        value = String.format(Locale.GERMAN, "%.1f Tage", sickDays),
                        hints = listOf("Lohnfortzahlung"),
                        iconTint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f).fillMaxHeight().testTag("kpi_sick_days")
                    )
                    KpiCard(
                        label = "Urlaub",
                        icon = Icons.Default.Work,
                        value = String.format(Locale.GERMAN, "%.1f Tage", vacationDays),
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

        item { WorkplacesCard(commutes, homeOffice, schedule.hasPrimaryWorkplace(from, to)) }

        // Export / Share Button
        item {
            FilledTonalButton(
                onClick = {
                    val summaryText = buildString {
                        appendLine("=== ZEITERFASSUNG BERICHT ===")
                        if (isYearlyView) {
                            appendLine("Zeitraum: Jahr $selectedYear")
                            appendLine("Gearbeitet: ${TimeUtils.formatDecimalHours(yearData.totalWorkedHoursRounded)}")
                            appendLine("Soll bisher: ${TimeUtils.formatDecimalHours(yearData.targetHours)}")
                            appendLine("Überstunden: ${TimeUtils.formatDecimalHours(yearData.overtimeHours)}")
                            yearData.balanceUntil?.let { appendLine("Stand: ${TimeUtils.formatShortDate(it)}") }
                            appendLine("Krankheitstage: ${yearData.totalSickDays} Tage")
                            appendLine("Urlaubstage: ${yearData.totalVacationDays} Tage")
                        } else {
                            appendLine("Zeitraum: ${monthData.monthName} $selectedYear")
                            appendLine("Gearbeitet: ${TimeUtils.formatDecimalHours(monthData.totalWorkedHoursRounded)}")
                            appendLine("Soll bisher: ${TimeUtils.formatDecimalHours(monthData.targetHours)}")
                            appendLine("Überstunden: ${TimeUtils.formatDecimalHours(monthData.overtimeHours)}")
                            monthData.balanceUntil?.let { appendLine("Stand: ${TimeUtils.formatShortDate(it)}") }
                            appendLine("Krankheitstage: ${monthData.sickDaysCount} Tage")
                            appendLine("Urlaubstage: ${monthData.vacationDaysCount} Tage")
                        }
                        val (toPrimary, toOthers) = commutes.partition { it.isPrimary }
                        listOf("Erste Tätigkeitsstätte" to toPrimary, "Auswärtige Arbeitsorte" to toOthers).forEach { (title, group) ->
                            if (group.isNotEmpty()) appendLine("\n$title (einfache Straßenstrecke):")
                            group.forEach { commute ->
                                appendLine("• ${commute.label}: ${listOfNotNull(formatDays(commute.totalDays), commute.distanceText).joinToString()}")
                                commute.details.forEach { appendLine("  $it") }
                            }
                        }
                        if (homeOffice.totalDays > 0) {
                            appendLine("\nHomeoffice: ${formatDays(homeOffice.totalDays)}")
                            homeOffice.detail?.let { appendLine("  $it") }
                        }
                    }

                    val sendIntent = Intent().apply {
                        action = Intent.ACTION_SEND
                        putExtra(Intent.EXTRA_TEXT, summaryText)
                        type = "text/plain"
                    }
                    val shareIntent = Intent.createChooser(sendIntent, "Monatsbericht teilen")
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
