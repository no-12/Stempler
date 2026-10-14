package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BeachAccess
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.Absence
import com.example.data.model.AbsenceType
import com.example.data.model.UserProfile
import com.example.ui.components.AddAbsenceDialog
import com.example.util.TimeUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun AbsenceScreen(
    absences: List<Absence>,
    profile: UserProfile,
    onAddAbsence: (Absence) -> Unit,
    onDeleteAbsence: (Absence) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var absenceToDelete by remember { mutableStateOf<Absence?>(null) }

    val currentYear = Calendar.getInstance().get(Calendar.YEAR)
    val yearPrefix = currentYear.toString()

    // Calculate vacation and sick days in current year
    var vacationDaysTaken = 0.0
    var sickDaysTaken = 0.0

    absences.filter { it.startDate.startsWith(yearPrefix) || it.endDate.startsWith(yearPrefix) }.forEach { abs ->
        val days = calculateDays(abs.startDate, abs.endDate)
        val multiplier = if (abs.isHalfDay) 0.5 else 1.0
        when (abs.type) {
            AbsenceType.URLAUB -> vacationDaysTaken += (days * multiplier)
            AbsenceType.KRANKHEIT -> sickDaysTaken += (days * multiplier)
            AbsenceType.SONDERURLAUB -> vacationDaysTaken += (days * multiplier)
        }
    }

    val remainingVacation = (profile.yearlyVacationAllowance - vacationDaysTaken).coerceAtLeast(0.0)

    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddDialog = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Abwesenheit erfassen") },
                modifier = Modifier.testTag("add_absence_fab")
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("absence_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Summary Cards (Urlaub & Krankheit)
            item {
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

            item {
                Text(
                    text = "Erfasste Abwesenheiten",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            if (absences.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = "Keine Abwesenheiten eingetragen",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Erfasse Urlaubs- oder Krankheitstage über den Button unten rechts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(absences, key = { it.id }) { item ->
                    val days = calculateDays(item.startDate, item.endDate)
                    val effectiveDays = if (item.isHalfDay) days * 0.5 else days.toDouble()

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("absence_card_${item.id}"),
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
                                        containerColor = when (item.type) {
                                            AbsenceType.URLAUB -> MaterialTheme.colorScheme.primaryContainer
                                            AbsenceType.KRANKHEIT -> MaterialTheme.colorScheme.errorContainer
                                            AbsenceType.SONDERURLAUB -> MaterialTheme.colorScheme.tertiaryContainer
                                        }
                                    ) {
                                        Text(item.type.displayName, fontWeight = FontWeight.Bold)
                                    }
                                    if (item.isHalfDay) {
                                        Badge(containerColor = MaterialTheme.colorScheme.secondaryContainer) {
                                            Text("Halber Tag")
                                        }
                                    }
                                }

                                val s = TimeUtils.formatShortDate(item.startDate)
                                val e = TimeUtils.formatShortDate(item.endDate)
                                val dateRange = if (s == e) s else "$s – $e"
                                Text(
                                    text = dateRange,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )

                                if (item.notes.isNotBlank()) {
                                    Text(
                                        text = item.notes,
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
                                    onClick = { absenceToDelete = item },
                                    modifier = Modifier.size(36.dp).testTag("delete_absence_btn_${item.id}")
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
            }
        }
    }

    if (showAddDialog) {
        AddAbsenceDialog(
            onDismiss = { showAddDialog = false },
            onSave = {
                onAddAbsence(it)
                showAddDialog = false
            }
        )
    }

    if (absenceToDelete != null) {
        AlertDialog(
            onDismissRequest = { absenceToDelete = null },
            title = { Text("Abwesenheit löschen") },
            text = { Text("Möchtest du diese Abwesenheit unwiderruflich entfernen?") },
            confirmButton = {
                Button(
                    onClick = {
                        absenceToDelete?.let { onDeleteAbsence(it) }
                        absenceToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_absence_btn")
                ) {
                    Text("Löschen")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { absenceToDelete = null },
                    modifier = Modifier.testTag("cancel_delete_absence_btn")
                ) {
                    Text("Abbrechen")
                }
            }
        )
    }
}

private fun calculateDays(startStr: String, endStr: String): Int {
    return try {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val s = sdf.parse(startStr) ?: return 1
        val e = sdf.parse(endStr) ?: s
        val diff = (e.time - s.time) / (1000 * 60 * 60 * 24)
        (diff.toInt() + 1).coerceAtLeast(1)
    } catch (e: Exception) {
        1
    }
}
