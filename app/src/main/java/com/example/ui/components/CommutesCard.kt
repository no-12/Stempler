package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.util.CommuteSummary

fun formatDays(days: Int): String = if (days == 1) "1 Tag" else "$days Tage"

/** Days and distances of the commutes as needed for the tax return. */
@Composable
fun CommutesCard(commutes: List<CommuteSummary>) {
    Card(modifier = Modifier.fillMaxWidth().testTag("commutes_card"), shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Arbeitswege", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (commutes.isEmpty()) {
                Hint("Keine Arbeitswege in diesem Zeitraum.")
                return@Column
            }
            commutes.forEachIndexed { index, commute ->
                val km = commute.fullRoadKm
                Row(
                    modifier = Modifier.fillMaxWidth().testTag("commute_$index"),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            commute.location.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        commute.home?.let { Hint("ab ${it.label}") }
                    }
                    Text(formatDays(commute.days), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        if (km != null) "$km km" else "Strecke fehlt",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (km != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.End,
                        modifier = Modifier.widthIn(min = 56.dp)
                    )
                }
            }
            Hint(
                "Einfache Straßenstrecke in vollen Kilometern." +
                    if (commutes.any { it.fullRoadKm == null }) " Fehlende Strecken trägst du im Profil bei der Arbeitsstätte ein." else ""
            )
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
