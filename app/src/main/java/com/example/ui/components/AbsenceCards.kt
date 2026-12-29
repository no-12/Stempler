package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BeachAccess
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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

/** Vacation and sick days of [currentYear]. */
@Composable
fun AbsenceSummaryRow(absences: List<Absence>, profile: UserProfile, currentYear: Int) {
    // Special leave does not reduce the vacation allowance
    val (vacationDaysTaken, sickDaysTaken) = remember(absences, profile, currentYear) {
        val (from, to) = WorkBalance.yearRange(currentYear)
        WorkBalance.absenceDays(absences, AbsenceType.URLAUB, profile, from, to) to
            WorkBalance.absenceDays(absences, AbsenceType.KRANKHEIT, profile, from, to)
    }
    val remainingVacation = (profile.yearlyVacationAllowance - vacationDaysTaken).coerceAtLeast(0.0)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Vacation Card
        Card(
            modifier = Modifier.weight(1f).testTag("card_vacation_summary"),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            ),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.BeachAccess,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Urlaub $currentYear", style = MaterialTheme.typography.labelMedium)
                }
                Text(
                    text = String.format(Locale.GERMAN, "%.1f Tage", vacationDaysTaken),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Rest: ${String.format(Locale.GERMAN, "%.1f", remainingVacation)} von ${profile.yearlyVacationAllowance} Tagen",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Sick Days Card
        Card(
            modifier = Modifier.weight(1f).testTag("card_sick_summary"),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
            ),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Healing,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Krankheit $currentYear", style = MaterialTheme.typography.labelMedium)
                }
                Text(
                    text = String.format(Locale.GERMAN, "%.1f Tage", sickDaysTaken),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    text = "Krankmeldungen erfasst",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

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
