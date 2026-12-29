package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BeachAccess
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.Absence
import com.example.data.model.UserProfile
import com.example.data.model.WorkLocation
import com.example.data.model.WorkSession
import com.example.ui.components.AbsenceCard
import com.example.ui.components.AbsenceSummaryRow
import com.example.ui.components.AddAbsenceDialog
import com.example.ui.components.DeleteAbsenceDialog
import com.example.ui.components.DeleteSessionDialog
import com.example.ui.components.EditSessionDialog
import com.example.ui.components.ManualSessionDialog
import com.example.ui.components.MonthCalendarCard
import com.example.ui.components.WorkSessionCard
import com.example.util.TimeUtils

private enum class HistoryFilter(val label: String, val emptyText: String) {
    ALL("Alle", "Noch keine Einträge vorhanden"),
    WORK("Arbeitszeiten", "Noch keine Arbeitszeiten vorhanden"),
    ABSENCES("Abwesenheiten", "Noch keine Abwesenheiten vorhanden")
}

/** Everything that is listed under one date; absences are listed under their first day. */
private class HistoryDay(val date: String, val absences: List<Absence>, val sessions: List<WorkSession>)

private fun historyDays(
    sessions: List<WorkSession>,
    absences: List<Absence>,
    filter: HistoryFilter
): List<HistoryDay> {
    val sessionsByDate = if (filter == HistoryFilter.ABSENCES) emptyMap() else sessions.groupBy { it.date }
    val absencesByDate = if (filter == HistoryFilter.WORK) emptyMap() else absences.groupBy { it.startDate }
    return (sessionsByDate.keys + absencesByDate.keys).sortedDescending().map {
        HistoryDay(it, absencesByDate[it].orEmpty(), sessionsByDate[it].orEmpty())
    }
}

@Composable
fun HistoryScreen(
    sessions: List<WorkSession>,
    absences: List<Absence>,
    today: String,
    locations: List<WorkLocation>,
    profile: UserProfile,
    onUpdateSession: (WorkSession) -> Unit,
    onDeleteSession: (Long) -> Unit,
    onManualAdd: (date: String, startMillis: Long, endMillis: Long, pauseMinutes: Int, workplace: String, transportation: String?, notes: String) -> Unit,
    onAddAbsence: (Absence) -> Unit,
    onDeleteAbsence: (Absence) -> Unit
) {
    var filter by rememberSaveable { mutableStateOf(HistoryFilter.ALL) }
    var sessionToEdit by remember { mutableStateOf<WorkSession?>(null) }
    var sessionToDelete by remember { mutableStateOf<WorkSession?>(null) }
    var absenceToDelete by remember { mutableStateOf<Absence?>(null) }
    var showManualAddDialog by remember { mutableStateOf(false) }
    var showAddAbsenceDialog by remember { mutableStateOf(false) }

    Scaffold(
        floatingActionButton = {
            AddEntryButton(
                onAddSession = { showManualAddDialog = true },
                onAddAbsence = { showAddAbsenceDialog = true }
            )
        }
    ) { padding ->
        val days = remember(sessions, absences, filter) { historyDays(sessions, absences, filter) }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("history_screen"),
            // Leaves room below the last entry for the floating button
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "calendar") {
                MonthCalendarCard(
                    sessions = sessions,
                    absences = absences,
                    profile = profile,
                    today = today
                )
            }
            item(key = "summary") {
                AbsenceSummaryRow(absences, profile, currentYear = today.take(4).toInt())
            }
            item(key = "filter") {
                FilterChips(selected = filter, onSelect = { filter = it })
            }

            if (days.isEmpty()) {
                item(key = "empty") { EmptyHint(filter.emptyText) }
            }
            days.forEach { day ->
                item(key = "header_${day.date}") { DayHeader(day.date, day.sessions, profile) }
                items(day.absences, key = { "absence_${it.id}" }) { absence ->
                    AbsenceCard(absence, profile, onDelete = { absenceToDelete = absence })
                }
                items(day.sessions, key = { "session_${it.id}" }) { session ->
                    WorkSessionCard(
                        session = session,
                        locations = locations,
                        roundingMode = profile.roundingMode,
                        onEdit = { sessionToEdit = it },
                        onDelete = { sessionToDelete = it }
                    )
                }
            }
        }
    }

    if (sessionToEdit != null) {
        EditSessionDialog(
            session = sessionToEdit!!,
            locations = locations,
            onDismiss = { sessionToEdit = null },
            onSave = { updated ->
                onUpdateSession(updated)
                sessionToEdit = null
            }
        )
    }

    if (sessionToDelete != null) {
        DeleteSessionDialog(
            onConfirm = {
                sessionToDelete?.let { onDeleteSession(it.id) }
                sessionToDelete = null
            },
            onDismiss = { sessionToDelete = null }
        )
    }

    if (showManualAddDialog) {
        ManualSessionDialog(
            initialWorkplace = locations.firstOrNull { !it.isHome }?.name ?: locations.firstOrNull()?.name ?: "Office",
            defaultTransportation = profile.defaultTransportation,
            locations = locations,
            onDismiss = { showManualAddDialog = false },
            onSave = { date, start, end, pause, place, transport, notes ->
                onManualAdd(date, start, end, pause, place, transport, notes)
                showManualAddDialog = false
            }
        )
    }

    if (showAddAbsenceDialog) {
        AddAbsenceDialog(
            onDismiss = { showAddAbsenceDialog = false },
            onSave = {
                onAddAbsence(it)
                showAddAbsenceDialog = false
            }
        )
    }

    absenceToDelete?.let { absence ->
        DeleteAbsenceDialog(
            onConfirm = {
                onDeleteAbsence(absence)
                absenceToDelete = null
            },
            onDismiss = { absenceToDelete = null }
        )
    }
}

@Composable
private fun AddEntryButton(onAddSession: () -> Unit, onAddAbsence: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        ExtendedFloatingActionButton(
            onClick = { expanded = true },
            icon = { Icon(Icons.Default.Add, contentDescription = null) },
            text = { Text("Eintragen") },
            modifier = Modifier.testTag("history_fab_add")
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("Arbeitszeit") },
                leadingIcon = { Icon(Icons.Default.Timer, contentDescription = null) },
                onClick = {
                    expanded = false
                    onAddSession()
                },
                modifier = Modifier.testTag("add_session_item")
            )
            DropdownMenuItem(
                text = { Text("Urlaub, Krankheit, Sonderurlaub") },
                leadingIcon = { Icon(Icons.Default.BeachAccess, contentDescription = null) },
                onClick = {
                    expanded = false
                    onAddAbsence()
                },
                modifier = Modifier.testTag("add_absence_item")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterChips(selected: HistoryFilter, onSelect: (HistoryFilter) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HistoryFilter.values().forEach { filter ->
            FilterChip(
                selected = filter == selected,
                onClick = { onSelect(filter) },
                label = { Text(filter.label) },
                modifier = Modifier.testTag("history_filter_${filter.name}")
            )
        }
    }
}

@Composable
private fun EmptyHint(text: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = Icons.Default.History,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(48.dp)
        )
        Text(text, style = MaterialTheme.typography.titleMedium)
        Text(
            text = "Tippe auf 'Eintragen' oder starte die Stempeluhr.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DayHeader(dateStr: String, dateSessions: List<WorkSession>, profile: UserProfile) {
    var dayNetExact = 0
    var dayNetRounded = 0
    dateSessions.forEach {
        val net = TimeUtils.calculateNetMinutes(it)
        dayNetExact += net
        dayNetRounded += TimeUtils.roundMinutes(net, profile.roundingMode)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = TimeUtils.formatDateDisplay(dateStr),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            val dow = TimeUtils.getDayOfWeekDisplay(dateStr)
            if (dow.isNotBlank()) {
                Text(
                    text = dow,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        if (dateSessions.isNotEmpty()) {
            Text(
                text = "Tag: ${TimeUtils.formatDuration(dayNetExact)} | ${TimeUtils.formatDecimalHours(dayNetRounded / 60.0)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
