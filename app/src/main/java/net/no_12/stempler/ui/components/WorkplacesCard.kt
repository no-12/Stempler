package net.no_12.stempler.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import net.no_12.stempler.domain.CommuteSummary
import net.no_12.stempler.domain.HomeOffice
import net.no_12.stempler.domain.HomeOfficeSummary
import net.no_12.stempler.domain.formatDays
import kotlin.math.roundToInt
import net.no_12.stempler.ui.theme.LocalShowPlaceWarnings

/**
 * Where work was done how often, with the days and distances to copy into the tax return. Hints are only
 * shown if something is missing, everything else is explained on demand.
 *
 * @param unknownPlaceDays days with work at an unknown location
 * @param hasPrimaryWorkplace false if none is set for the whole time, then the commutes cannot be separated
 */
@Composable
fun WorkplacesCard(commutes: List<CommuteSummary>, homeOffice: HomeOfficeSummary, hasPrimaryWorkplace: Boolean, unknownPlaceDays: Int) {
    var showInfo by rememberSaveable { mutableStateOf(false) }
    val (primary, others) = commutes.partition { it.isPrimary }
    // Shares are relative to the days of all places, one day can have several
    val allDays = commutes.sumOf { it.totalDays } + homeOffice.totalDays + unknownPlaceDays
    val showHomes = commutes.distinctBy { it.home?.id }.size > 1

    AppCard(
        modifier = Modifier.testTag("workplaces_card"),
        title = "Arbeitsorte & Steuererklärung",
        actions = {
            IconButton(onClick = { showInfo = !showInfo }, modifier = Modifier.size(32.dp).testTag("tax_info_toggle")) {
                Icon(
                    if (showInfo) Icons.Filled.Info else Icons.Outlined.Info,
                    contentDescription = if (showInfo) "Erklärung ausblenden" else "Erklärung einblenden"
                )
            }
        }
    ) {
        if (allDays == 0) HintText("Keine Arbeitstage in diesem Zeitraum.")

        CommuteGroup("Erste Tätigkeitsstätte", primary, allDays, showHomes)
        if (homeOffice.totalDays > 0) {
            Column(modifier = Modifier.testTag("home_office_row")) {
                WorkplaceRow("Homeoffice", homeOffice.totalDays, allDays)
                homeOffice.detail?.let { HintText(it) }
            }
        }
        CommuteGroup(if (hasPrimaryWorkplace) "Auswärtige Arbeitsorte" else "Arbeitswege", others, allDays, showHomes)

        if (unknownPlaceDays > 0) {
            Column(modifier = Modifier.testTag("unknown_place_row")) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    UnknownPlace(Modifier.weight(1f), MaterialTheme.typography.bodyMedium)
                    Text(formatDays(unknownPlaceDays), style = MaterialTheme.typography.bodyMedium)
                }
                if (LocalShowPlaceWarnings.current) HintText("Trage den Ort im Kalender nach. Bis dahin können Arbeitswege und Homeoffice-Tage unvollständig sein.")
            }
        }

        if (!hasPrimaryWorkplace && commutes.isNotEmpty()) {
            HintText(
                "Hast du eine erste Tätigkeitsstätte, lege sie in den Einstellungen unter „Arbeitszeit“ fest. Erst dann stimmen Arbeitswege und Homeoffice-Tage.",
                Modifier.testTag("primary_workplace_hint")
            )
        }
        if (commutes.any { it.isRoadMissing }) {
            HintText("Fehlende Strecken trägst du in den Einstellungen beim Arbeitsort ein.")
        }
        if (homeOffice.days > HomeOffice.MAX_DAYS_PER_YEAR) {
            HintText("Für die Homeoffice-Pauschale zählen höchstens ${HomeOffice.MAX_DAYS_PER_YEAR} Tage im Jahr.")
        }
        if (showInfo) TaxInfo()
    }
}

@Composable
private fun TaxInfo() {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("tax_info")) {
        HorizontalDivider()
        HintText("Die Zahlen sind eine Hilfe zum Übertragen, keine Steuerberatung. Die App deckt nicht alle Aspekte einer Steuererklärung ab.")
        HintText("Die Kilometer sind die einfache Straßenstrecke, zur ersten Tätigkeitsstätte in vollen Kilometern.")
        HintText("Tage mit nur einer Richtung zählen für die Entfernungspauschale zur Hälfte.")
        HintText("Auswärtige Arbeitsorte sind meist Reisekosten, dort zählen Hin- und Rückweg.")
        HintText("Für die Homeoffice-Pauschale zählen Tage, an denen du überwiegend zu Hause gearbeitet hast und nicht in der ersten Tätigkeitsstätte warst.")
    }
}

@Composable
private fun CommuteGroup(title: String, commutes: List<CommuteSummary>, allDays: Int, showHomes: Boolean) {
    if (commutes.isEmpty()) return
    Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    commutes.forEach { commute ->
        Column {
            WorkplaceRow(commute.location.label, commute.totalDays, allDays, commute.distanceText, commute.isRoadMissing)
            if (showHomes) commute.home?.let { HintText("ab ${it.label}") }
            commute.details.forEach { HintText(it) }
        }
    }
}

@Composable
private fun WorkplaceRow(name: String, days: Int, allDays: Int, distance: String? = null, isMissing: Boolean = false) {
    val share = days.toFloat() / allDays
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        distance?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isMissing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            formatDays(days),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = 64.dp)
        )
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        LinearProgressIndicator(
            progress = { share },
            modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)),
            trackColor = MaterialTheme.colorScheme.surface
        )
        Text(
            "${(share * 100).roundToInt()} %",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = 64.dp)
        )
    }
}
