package net.no_12.stempler.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.domain.WorkBalance
import net.no_12.stempler.domain.WorkSchedule
import net.no_12.stempler.ui.asString
import net.no_12.stempler.ui.daysText
import net.no_12.stempler.ui.label

@Composable
fun AbsenceCard(
    absence: Absence,
    absencesOfDay: List<Absence>,
    schedule: WorkSchedule,
    onEdit: () -> Unit,
    selection: CardSelection? = null
) {
    val effectiveDays = WorkBalance.absenceDays(absence, schedule, absencesOfDay)

    AppCard(
        modifier = Modifier.testTag("absence_card_${absence.id}"),
        isCompact = true,
        spacing = 4.dp,
        onClick = onEdit,
        selection = selection,
        showOpenIcon = true
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1f)) {
                Badge(
                    containerColor = absence.type.mark().color(),
                    contentColor = MaterialTheme.colorScheme.onSurface
                ) {
                    Text(absence.type.label.asString(), fontWeight = FontWeight.Bold)
                }
            }
            Text(
                text = daysText(effectiveDays).asString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        if (absence.notes.isNotBlank()) HintText(absence.notes)
    }
}
