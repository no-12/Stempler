package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.Absence
import com.example.data.model.AbsenceType
import com.example.data.model.UserProfile
import com.example.util.TimeUtils
import com.example.util.WorkBalance
import java.util.Locale

@Composable
fun AbsenceCard(absence: Absence, profile: UserProfile, onDelete: () -> Unit) {
    val effectiveDays = WorkBalance.absenceDays(absence, profile)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("absence_card_${absence.id}"),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Badge(
                        containerColor = absence.type.mark().color(),
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ) {
                        Text(absence.type.displayName, fontWeight = FontWeight.Bold)
                    }
                    if (absence.isHalfDay) {
                        Badge(containerColor = MaterialTheme.colorScheme.secondaryContainer) {
                            Text("Halber Tag")
                        }
                    }
                }

                val s = TimeUtils.formatShortDate(absence.startDate)
                val e = TimeUtils.formatShortDate(absence.endDate)
                val dateRange = if (s == e) s else "$s – $e"
                Text(
                    text = dateRange,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )

                if (absence.notes.isNotBlank()) {
                    Text(
                        text = absence.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = String.format(Locale.GERMAN, "%.1f d", effectiveDays),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(36.dp).testTag("delete_absence_btn_${absence.id}")
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Löschen",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun DeleteAbsenceDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Abwesenheit löschen") },
        text = { Text("Möchtest du diese Abwesenheit unwiderruflich entfernen?") },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("confirm_delete_absence_btn")
            ) {
                Text("Löschen")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_delete_absence_btn")
            ) {
                Text("Abbrechen")
            }
        }
    )
}
