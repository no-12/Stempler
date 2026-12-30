package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.util.HomeOffice
import com.example.util.HomeOfficeSummary
import com.example.util.formatDays

/**
 * Days for the home office allowance of the tax return.
 *
 * @param hasPrimaryWorkplace false if none is set for the whole time, then visits there are not recognized
 */
@Composable
fun HomeOfficeCard(summary: HomeOfficeSummary, hasPrimaryWorkplace: Boolean) {
    Card(modifier = Modifier.fillMaxWidth().testTag("home_office_card"), shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Homeoffice", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                formatDays(summary.days),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("home_office_days")
            )
            Hint("Überwiegend zu Hause gearbeitet und nicht in der ersten Tätigkeitsstätte gewesen.")
            if (summary.otherDays > 0) {
                Hint(
                    if (summary.otherDays == 1) "1 weiterer Tag mit Arbeit zu Hause zählt nicht."
                    else "${summary.otherDays} weitere Tage mit Arbeit zu Hause zählen nicht."
                )
            }
            if (summary.days > HomeOffice.MAX_DAYS_PER_YEAR) {
                Hint("Für die Pauschale zählen höchstens ${HomeOffice.MAX_DAYS_PER_YEAR} Tage im Jahr.")
            }
            if (!hasPrimaryWorkplace && summary.days > 0) {
                Hint(
                    "Hast du eine erste Tätigkeitsstätte, lege sie im Profil unter „Arbeitszeit“ fest. Sonst erkennt die App nicht, ob du an einem Tag auch dort warst.",
                    Modifier.testTag("home_office_primary_hint")
                )
            }
        }
    }
}
