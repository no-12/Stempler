package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Absence
import com.example.data.model.RoadDistance
import com.example.data.model.WorkLocation
import com.example.data.model.WorkSession
import com.example.ui.MainViewModel
import com.example.ui.components.CommutesCard
import com.example.ui.components.HomeOfficeCard
import com.example.ui.components.formatDays
import com.example.ui.rememberToday
import com.example.util.Commutes
import com.example.util.HomeOffice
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

        // Period Navigator
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (isYearlyView) {
                                onPeriodChange(selectedYear - 1, selectedMonth)
                            } else {
                                if (selectedMonth == 1) {
                                    onPeriodChange(selectedYear - 1, 12)
                                } else {
                                    onPeriodChange(selectedYear, selectedMonth - 1)
                                }
                            }
                        },
                        modifier = Modifier.testTag("prev_period_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Vorheriger Zeitraum")
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (isYearlyView) "Jahr $selectedYear" else "${monthData.monthName} $selectedYear",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Rundung: " + (roundingModes.singleOrNull()?.displayName ?: "je nach Zeitraum"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(
                        onClick = {
                            if (isYearlyView) {
                                onPeriodChange(selectedYear + 1, selectedMonth)
                            } else {
                                if (selectedMonth == 12) {
                                    onPeriodChange(selectedYear + 1, 1)
                                } else {
                                    onPeriodChange(selectedYear, selectedMonth + 1)
                                }
                            }
                        },
                        modifier = Modifier.testTag("next_period_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Nächster Zeitraum")
                    }
                }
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

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Row 1: Worked Hours & Overtime
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Gearbeitete Stunden
                    Card(
                        modifier = Modifier.weight(1f).testTag("kpi_worked_hours"),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Gearbeitet", style = MaterialTheme.typography.labelMedium)
                            }
                            Text(
                                text = TimeUtils.formatDecimalHours(workedHours),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Soll bisher: ${TimeUtils.formatDecimalHours(targetHours)}\n(Exakt: ${TimeUtils.formatDecimalHours(workedHoursExact)})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Überstunden
                    val isPositiveOvertime = overtime >= 0.0
                    Card(
                        modifier = Modifier.weight(1f).testTag("kpi_overtime"),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isPositiveOvertime) {
                                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f)
                            } else {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                            }
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (isPositiveOvertime) Icons.Default.TrendingUp else Icons.Default.TrendingDown,
                                    contentDescription = null,
                                    tint = if (isPositiveOvertime) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Überstunden", style = MaterialTheme.typography.labelMedium)
                            }
                            val prefix = if (overtime > 0) "+" else ""
                            Text(
                                text = "$prefix${TimeUtils.formatDecimalHours(overtime)}",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isPositiveOvertime) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = balanceUntil?.let { "Stand: ${TimeUtils.formatShortDate(it)}" } ?: "Noch kein Soll fällig",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Row 2: Sick Days & Vacation Days
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Krankheitstage
                    Card(
                        modifier = Modifier.weight(1f).testTag("kpi_sick_days"),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.EventBusy,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Krankheit", style = MaterialTheme.typography.labelMedium)
                            }
                            Text(
                                text = String.format(Locale.GERMAN, "%.1f Tage", sickDays),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Lohnfortzahlung",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Urlaubstage
                    Card(
                        modifier = Modifier.weight(1f).testTag("kpi_vacation_days"),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Work,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Urlaub", style = MaterialTheme.typography.labelMedium)
                            }
                            Text(
                                text = String.format(Locale.GERMAN, "%.1f Tage", vacationDays),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            val account = vacationAccounts.of(selectedYear)
                            Text(
                                text = "Rest: ${TimeUtils.formatDays(account.remaining.coerceAtLeast(0.0))} von ${TimeUtils.formatDays(account.total)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (account.openLeftover > 0 && account.leftoverUntil != null) {
                                Text(
                                    text = "davon ${TimeUtils.formatDays(account.openLeftover)} bis ${TimeUtils.formatDayAndMonth(account.leftoverUntil)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Workplace Distribution ("Wo wurde wie oft gearbeitet?")
        item {
            val distribution = if (isYearlyView) yearData.locationDistribution else monthData.locationDistribution
            val totalSessionsCount = distribution.values.sum().coerceAtLeast(1)

            Card(
                modifier = Modifier.fillMaxWidth().testTag("workplace_distribution_card"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Wo wurde wie oft gearbeitet?",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    if (distribution.isEmpty()) {
                        Text(
                            text = "Keine Arbeitseinsätze in diesem Zeitraum.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        distribution.entries.sortedByDescending { it.value }.forEach { (locationId, count) ->
                            val location = locations.firstOrNull { it.id == locationId }
                            val fraction = count.toFloat() / totalSessionsCount.toFloat()
                            val percentage = (fraction * 100).toInt()

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = if (location?.isHome == true) {
                                                Icons.Default.Home
                                            } else {
                                                Icons.Default.Business
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = location?.label.orEmpty(),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Text(
                                        text = "$count Tage ($percentage %)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                LinearProgressIndicator(
                                    progress = { fraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        item { CommutesCard(commutes, schedule.hasPrimaryWorkplace(from, to)) }

        item { HomeOfficeCard(homeOffice, schedule.hasPrimaryWorkplace(from, to)) }

        // Commute Transport Breakdown (Transportmittel)
        item {
            val periodPrefix = if (isYearlyView) {
                String.format(Locale.ROOT, "%04d", selectedYear)
            } else {
                String.format(Locale.ROOT, "%04d-%02d", selectedYear, selectedMonth)
            }
            val periodSessions = sessions.filter { it.date.startsWith(periodPrefix) && !it.transportation.isNullOrBlank() }
            val transportCounts = mutableMapOf("Auto" to 0, "Fahrrad" to 0, "Öffentliche Verkehrsmittel" to 0)
            periodSessions.forEach { s ->
                s.transportation?.let { t ->
                    transportCounts[t] = (transportCounts[t] ?: 0) + 1
                }
            }
            val totalCommutes = transportCounts.values.sum().coerceAtLeast(1)

            Card(
                modifier = Modifier.fillMaxWidth().testTag("transport_distribution_card"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Gewählte Transportmittel (Anreise)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    if (periodSessions.isEmpty()) {
                        Text(
                            text = "Keine Anreisen außerhalb von Home Office im gewählten Zeitraum.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        // Display alphabetically: Auto, Fahrrad, Öffentliche Verkehrsmittel
                        listOf("Auto", "Fahrrad", "Öffentliche Verkehrsmittel").forEach { mode ->
                            val count = transportCounts[mode] ?: 0
                            val fraction = count.toFloat() / totalCommutes.toFloat()
                            val pct = (fraction * 100).toInt()

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${TimeUtils.getTransportEmoji(mode)} $mode",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "$count Fahrten ($pct %)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { fraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = MaterialTheme.colorScheme.secondary,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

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
                        appendLine("\nArbeitsstätten-Verteilung:")
                        val dist = if (isYearlyView) yearData.locationDistribution else monthData.locationDistribution
                        dist.forEach { (locationId, count) ->
                            val place = locations.firstOrNull { it.id == locationId }?.label.orEmpty()
                            appendLine("• $place: $count Tage")
                        }
                        val (toPrimary, toOthers) = commutes.partition { it.isPrimary }
                        listOf("Wege zur ersten Tätigkeitsstätte" to toPrimary, "Auswärtige Arbeitsorte" to toOthers).forEach { (title, group) ->
                            if (group.isNotEmpty()) appendLine("\n$title (einfache Straßenstrecke):")
                            group.forEach { commute ->
                                appendLine("• ${commute.label}: ${formatDays(commute.days)}, ${commute.roadText ?: "Strecke fehlt"}")
                                appendLine("  ${commute.transportText}")
                            }
                        }
                        appendLine("\nHomeoffice-Tage (überwiegend zu Hause): ${formatDays(homeOffice.days)}")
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
