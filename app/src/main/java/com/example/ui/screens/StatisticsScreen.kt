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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.components.KpiCard
import com.example.ui.components.PeriodUnit
import com.example.ui.components.PeriodSwitcher
import com.example.ui.components.AppCard
import com.example.ui.components.WeekDaysCard
import com.example.ui.components.WorkplacesCard
import com.example.util.Commutes
import com.example.util.HomeOffice
import com.example.util.formatDays
import com.example.util.Overview
import com.example.util.TimeUtils
import com.example.util.WorkBalance
import java.text.SimpleDateFormat
import java.util.GregorianCalendar
import java.util.Locale

/** First and last day of the week, month or year [date] lies in. */
internal fun PeriodUnit.rangeAt(date: String): Pair<String, String> = when (this) {
    PeriodUnit.WEEK -> WorkBalance.weekRange(date)
    PeriodUnit.MONTH -> WorkBalance.monthRange(yearOf(date), monthOf(date))
    PeriodUnit.YEAR -> WorkBalance.yearRange(yearOf(date))
}

/** A day in the previous or next period. In the current month it is [today], so that its week is shown next. */
internal fun PeriodUnit.move(date: String, step: Int, today: String): String {
    if (this == PeriodUnit.WEEK) return WorkBalance.plusDays(date, step * 7)
    val months = yearOf(date) * 12 + monthOf(date) - 1 + step * (if (this == PeriodUnit.YEAR) 12 else 1)
    val (first, last) = WorkBalance.monthRange(months / 12, months % 12 + 1)
    return if (today in first..last) today else first
}

internal fun PeriodUnit.titleAt(date: String): String = when (this) {
    PeriodUnit.WEEK -> "KW ${WorkBalance.weekNumber(date)}"
    PeriodUnit.MONTH -> SimpleDateFormat("MMMM yyyy", Locale.GERMAN)
        .format(GregorianCalendar(yearOf(date), monthOf(date) - 1, 1).time)
    PeriodUnit.YEAR -> date.take(4)
}

private fun yearOf(date: String) = date.take(4).toInt()
private fun monthOf(date: String) = date.substring(5, 7).toInt()

@Composable
fun StatisticsTab(viewModel: StatisticsViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    StatisticsScreen(state = state ?: return, onDateChange = viewModel::setDate)
}

@Composable
fun StatisticsScreen(
    state: StatisticsUiState,
    onDateChange: (String) -> Unit
) {
    val today = state.today
    val date = state.date
    val schedule = state.schedule
    val vacationAccounts = state.vacationAccounts
    val sessions = state.sessions
    val absences = state.absences
    val locations = state.locations
    val roadDistances = state.roadDistances
    val context = LocalContext.current
    var unit by rememberSaveable { mutableStateOf(PeriodUnit.MONTH) }

    val (from, to) = unit.rangeAt(date)
    val overview = remember(today, sessions, absences, schedule, from, to) {
        Overview.calculate(sessions, absences, schedule, from, to, today)
    }
    val periodTitle = unit.titleAt(date)
    val weekDates = "${TimeUtils.formatShortDate(from)} – ${TimeUtils.formatShortDate(to)}"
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
        item {
            val units = listOf(PeriodUnit.WEEK to "Woche", PeriodUnit.MONTH to "Monat", PeriodUnit.YEAR to "Jahr")
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth().testTag("stats_view_mode_toggle")
            ) {
                units.forEachIndexed { index, (option, label) ->
                    SegmentedButton(
                        selected = option == unit,
                        onClick = { unit = option },
                        shape = SegmentedButtonDefaults.itemShape(index, units.size),
                        modifier = Modifier.testTag("stats_${option.name}")
                    ) { Text(label) }
                }
            }
        }

        item {
            val rounding = "Rundung: " + (roundingModes.singleOrNull()?.displayName ?: "je nach Zeitraum")
            AppCard(isCompact = true) {
                PeriodSwitcher(
                    label = periodTitle,
                    unit = unit,
                    onMove = { step -> onDateChange(unit.move(date, step, today)) },
                    testTag = "period",
                    subtitle = if (unit == PeriodUnit.WEEK) "$weekDates\n$rounding" else rounding
                )
            }
        }

        // Primary KPI Cards Grid (2x2)
        item {
            val overtime = overview.balance.overtimeHours
            val isPositiveOvertime = overtime >= 0.0
            val overtimeColor = if (isPositiveOvertime) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
            val overtimeContainer =
                if (isPositiveOvertime) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.errorContainer
            val account = vacationAccounts.of(yearOf(date))

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                KpiRow {
                    KpiCard(
                        label = "Gearbeitet",
                        icon = Icons.Default.Schedule,
                        value = TimeUtils.formatDecimalHours(overview.workedHoursRounded),
                        hints = listOf(
                            "Soll bisher: ${TimeUtils.formatDecimalHours(overview.balance.targetHours)}",
                            "(Exakt: ${TimeUtils.formatDecimalHours(overview.workedHoursExact)})"
                        ),
                        valueColor = MaterialTheme.colorScheme.primary,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        modifier = Modifier.weight(1f).fillMaxHeight().testTag("kpi_worked_hours")
                    )
                    KpiCard(
                        label = "Überstunden",
                        icon = if (isPositiveOvertime) Icons.Default.TrendingUp else Icons.Default.TrendingDown,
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

        if (unit == PeriodUnit.WEEK) {
            item {
                WeekDaysCard(WorkBalance.calendarDays(sessions, absences, schedule, from, to), sessions, schedule)
            }
        }

        item { WorkplacesCard(commutes, homeOffice, schedule.hasPrimaryWorkplace(from, to)) }

        // Export / Share Button
        item {
            FilledTonalButton(
                onClick = {
                    val summaryText = buildString {
                        appendLine("=== STEMPLER BERICHT ===")
                        appendLine("Zeitraum: " + if (unit == PeriodUnit.WEEK) "$periodTitle ($weekDates)" else periodTitle)
                        appendLine("Gearbeitet: ${TimeUtils.formatDecimalHours(overview.workedHoursRounded)}")
                        appendLine("Soll bisher: ${TimeUtils.formatDecimalHours(overview.balance.targetHours)}")
                        appendLine("Überstunden: ${TimeUtils.formatDecimalHours(overview.balance.overtimeHours)}")
                        overview.balance.countedUntil?.let { appendLine("Stand: ${TimeUtils.formatShortDate(it)}") }
                        appendLine("Krankheitstage: ${TimeUtils.formatDays(overview.sickDays)}")
                        appendLine("Urlaubstage: ${TimeUtils.formatDays(overview.vacationDays)}")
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
