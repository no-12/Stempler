package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.util.CommuteSummary

/**
 * Days and distances of the commutes as needed for the tax return.
 *
 * @param hasPrimaryWorkplace false if none is set for the whole time, then the commutes cannot be separated
 */
@Composable
fun CommutesCard(commutes: List<CommuteSummary>, hasPrimaryWorkplace: Boolean) {
    Card(modifier = Modifier.fillMaxWidth().testTag("commutes_card"), shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Arbeitswege", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (commutes.isEmpty()) {
                Hint("Keine Arbeitswege in diesem Zeitraum.")
                return@Column
            }
            if (hasPrimaryWorkplace) {
                val (primary, others) = commutes.partition { it.isPrimary }
                CommuteGroup("Erste Tätigkeitsstätte", "Für die Entfernungspauschale, in vollen Kilometern.", primary)
                CommuteGroup("Auswärtige Arbeitsorte", "Meist Reisekosten, dort zählen Hin- und Rückweg.", others)
            } else {
                commutes.forEach { CommuteRow(it) }
                Hint(
                    "Hast du eine erste Tätigkeitsstätte, lege sie im Profil unter „Arbeitszeit“ fest. Dann trennt die App sie von auswärtigen Arbeitsorten.",
                    Modifier.testTag("primary_workplace_hint")
                )
            }
            if (commutes.any { it.isPrimary && it.oneWayDays > 0 }) {
                Hint("Tage mit nur einer Richtung zählen für die Entfernungspauschale zur Hälfte.")
            }
            Hint(
                "Die Kilometer neben den Tagen sind die einfache Straßenstrecke." +
                    if (commutes.any { it.isRoadMissing }) " Fehlende Strecken trägst du im Profil bei der Arbeitsstätte ein." else ""
            )
        }
    }
}

@Composable
private fun CommuteGroup(title: String, hint: String, commutes: List<CommuteSummary>) {
    if (commutes.isEmpty()) return
    Column {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Hint(hint)
    }
    commutes.forEach { CommuteRow(it) }
}

@Composable
private fun CommuteRow(commute: CommuteSummary) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                commute.location.label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            commute.daysText?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            Text(
                commute.distanceText.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = if (commute.isRoadMissing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
                modifier = Modifier.widthIn(min = 56.dp)
            )
        }
        commute.home?.let { Hint("ab ${it.label}") }
        commute.details.forEach { Hint(it) }
    }
}

@Composable
internal fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
    )
}
