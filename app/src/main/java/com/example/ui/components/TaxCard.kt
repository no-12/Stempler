package com.example.ui.components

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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.util.CommuteSummary
import com.example.util.HomeOffice
import com.example.util.HomeOfficeSummary
import com.example.util.formatDays

/**
 * Days and distances to copy into the tax return. Hints are only shown if something is missing,
 * everything else is explained on demand.
 *
 * @param hasPrimaryWorkplace false if none is set for the whole time, then the commutes cannot be separated
 */
@Composable
fun TaxCard(commutes: List<CommuteSummary>, homeOffice: HomeOfficeSummary, hasPrimaryWorkplace: Boolean) {
    var showInfo by rememberSaveable { mutableStateOf(false) }
    val (primary, others) = commutes.partition { it.isPrimary }
    val hasHomeOffice = homeOffice.days + homeOffice.otherDays > 0
    val showHomes = commutes.distinctBy { it.home?.id }.size > 1

    Card(modifier = Modifier.fillMaxWidth().testTag("tax_card"), shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Für die Steuererklärung",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { showInfo = !showInfo }, modifier = Modifier.size(32.dp).testTag("tax_info_toggle")) {
                    Icon(
                        if (showInfo) Icons.Filled.Info else Icons.Outlined.Info,
                        contentDescription = if (showInfo) "Erklärung ausblenden" else "Erklärung einblenden"
                    )
                }
            }
            if (commutes.isEmpty() && !hasHomeOffice) Hint("Keine Arbeitstage in diesem Zeitraum.")

            CommuteGroup("Erste Tätigkeitsstätte", primary, showHomes)
            if (hasHomeOffice) {
                TaxRow("Homeoffice", formatDays(homeOffice.days), modifier = Modifier.testTag("home_office_row"))
            }
            CommuteGroup(if (hasPrimaryWorkplace) "Auswärtige Arbeitsorte" else "Arbeitswege", others, showHomes)

            if (!hasPrimaryWorkplace && commutes.isNotEmpty()) {
                Hint(
                    "Hast du eine erste Tätigkeitsstätte, lege sie im Profil unter „Arbeitszeit“ fest. Erst dann stimmen Arbeitswege und Homeoffice-Tage.",
                    Modifier.testTag("primary_workplace_hint")
                )
            }
            if (commutes.any { it.isRoadMissing }) {
                Hint("Fehlende Strecken trägst du im Profil bei der Arbeitsstätte ein.")
            }
            if (homeOffice.days > HomeOffice.MAX_DAYS_PER_YEAR) {
                Hint("Für die Homeoffice-Pauschale zählen höchstens ${HomeOffice.MAX_DAYS_PER_YEAR} Tage im Jahr.")
            }
            if (showInfo) TaxInfo(homeOffice.otherDays)
        }
    }
}

@Composable
private fun TaxInfo(otherHomeDays: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("tax_info")) {
        HorizontalDivider()
        Hint("Die Zahlen sind eine Hilfe zum Übertragen, keine Steuerberatung. Die App deckt nicht alle Aspekte einer Steuererklärung ab.")
        Hint("Die Kilometer sind die einfache Straßenstrecke, zur ersten Tätigkeitsstätte in vollen Kilometern.")
        Hint("Tage mit nur einer Richtung zählen für die Entfernungspauschale zur Hälfte.")
        Hint("Auswärtige Arbeitsorte sind meist Reisekosten, dort zählen Hin- und Rückweg.")
        Hint(
            "Homeoffice zählt, wenn du überwiegend zu Hause gearbeitet hast und nicht in der ersten Tätigkeitsstätte warst." +
                when (otherHomeDays) {
                    0 -> ""
                    1 -> " 1 weiterer Tag mit Arbeit zu Hause zählt deshalb nicht."
                    else -> " $otherHomeDays weitere Tage mit Arbeit zu Hause zählen deshalb nicht."
                }
        )
    }
}

@Composable
private fun CommuteGroup(title: String, commutes: List<CommuteSummary>, showHomes: Boolean) {
    if (commutes.isEmpty()) return
    Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    commutes.forEach { commute ->
        Column {
            TaxRow(commute.location.label, commute.daysText, commute.distanceText, isMissing = commute.isRoadMissing)
            if (showHomes) commute.home?.let { Hint("ab ${it.label}") }
            commute.details.forEach { Hint(it) }
        }
    }
}

@Composable
private fun TaxRow(
    name: String,
    days: String?,
    distance: String? = null,
    isMissing: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        days?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        Text(
            distance.orEmpty(),
            style = MaterialTheme.typography.bodyMedium,
            color = if (isMissing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = 56.dp)
        )
    }
}

@Composable
private fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
    )
}
