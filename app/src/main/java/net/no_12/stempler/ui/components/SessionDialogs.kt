package net.no_12.stempler.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.data.model.CommuteTrips
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.data.model.currentHome
import net.no_12.stempler.domain.SessionInput
import net.no_12.stempler.util.Dates
import net.no_12.stempler.util.TimeUtils
import net.no_12.stempler.domain.findOverlap
import net.no_12.stempler.domain.overlapMessage

/** Which entry is being corrected or deleted. */
@Stable
class EntryEditState(
    session: MutableState<WorkSession?>,
    isCheckingEnd: MutableState<Boolean>,
    absence: MutableState<Absence?>,
    isDeleting: MutableState<Boolean>
) {
    var session by session
        private set

    /** Whether saving also confirms an estimated end that was not changed. */
    var isCheckingEnd by isCheckingEnd
        private set
    var absence by absence
        private set

    /** Whether the user is asked if the entry should be deleted. The editor stays open in the background. */
    var isDeleting by isDeleting

    fun edit(session: WorkSession, isCheckingEnd: Boolean = false) {
        this.session = session
        this.isCheckingEnd = isCheckingEnd
    }

    fun edit(absence: Absence) {
        this.absence = absence
    }

    fun close() {
        session = null
        absence = null
        isDeleting = false
    }
}

@Composable
fun rememberEntryEditState(): EntryEditState {
    val session = rememberSaveable { mutableStateOf<WorkSession?>(null) }
    val isCheckingEnd = rememberSaveable { mutableStateOf(false) }
    val absence = rememberSaveable { mutableStateOf<Absence?>(null) }
    val isDeleting = rememberSaveable { mutableStateOf(false) }
    return remember(session, isCheckingEnd, absence, isDeleting) {
        EntryEditState(session, isCheckingEnd, absence, isDeleting)
    }
}

/**
 * The dialogs for the entry chosen in [state], if there is one.
 *
 * @param sessions all recorded ones, which the corrected session must not overlap
 * @param absences at least those of the day of the corrected one
 * @param defaultTransportation see [EditSessionDialog]
 */
@Composable
fun EntryEditDialogs(
    state: EntryEditState,
    sessions: List<WorkSession>,
    absences: List<Absence>,
    locations: List<WorkLocation>,
    defaultTransportation: Transport,
    onUpdate: (before: WorkSession, after: WorkSession) -> Unit,
    onDelete: (Long) -> Unit,
    onUpdateAbsence: (Absence) -> Unit,
    onDeleteAbsence: (Long) -> Unit
) {
    state.session?.let { session ->
        EditSessionDialog(
            session = session,
            sessions = sessions,
            locations = locations,
            defaultTransportation = defaultTransportation,
            onDismiss = state::close,
            onDelete = { state.isDeleting = true },
            onSave = { updated ->
                onUpdate(session, if (state.isCheckingEnd) updated.copy(isEndEstimated = false) else updated)
                state.close()
            }
        )
        if (state.isDeleting) DeleteEntryDialog("Arbeitszeit", onDismiss = { state.isDeleting = false }) {
            onDelete(session.id)
            state.close()
        }
    }
    state.absence?.let { absence ->
        EditAbsenceDialog(
            absence = absence,
            others = absences.filter { it.date == absence.date && it.id != absence.id },
            onDismiss = state::close,
            onDelete = { state.isDeleting = true },
            onSave = {
                onUpdateAbsence(it)
                state.close()
            }
        )
        if (state.isDeleting) DeleteEntryDialog("Abwesenheit", onDismiss = { state.isDeleting = false }) {
            onDeleteAbsence(absence.id)
            state.close()
        }
    }
}

/** @param defaultTransportation suggested if [session] had no commute and gets a location that has one */
@Composable
fun EditSessionDialog(
    session: WorkSession,
    sessions: List<WorkSession>,
    locations: List<WorkLocation>,
    defaultTransportation: Transport,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onSave: (WorkSession) -> Unit
) {
    val hadCommute = locations.firstOrNull { it.id == session.locationId }?.isHome == false
    SessionFormDialog(
        title = "Arbeitszeit bearbeiten",
        tagPrefix = "edit",
        saveTag = "save_edit_session_button",
        saveLabel = "Speichern",
        initialInput = remember(session) { SessionInput.from(session) },
        // Only stored if the chosen location has a commute
        initial = if (hadCommute) session else session.copy(transportation = defaultTransportation),
        dateEditable = false,
        sessions = sessions,
        locations = locations,
        toSession = { input, edited -> input.applyTo(edited) },
        onDismiss = onDismiss,
        onDelete = onDelete,
        onSave = onSave
    )
}

@Composable
fun ManualSessionDialog(
    initialLocationId: Long,
    defaultTransportation: Transport,
    sessions: List<WorkSession>,
    locations: List<WorkLocation>,
    initialDate: String = Dates.today(),
    onDismiss: () -> Unit,
    onSave: (WorkSession) -> Unit
) {
    SessionFormDialog(
        title = "Arbeitszeit eintragen",
        tagPrefix = "manual",
        saveTag = "save_manual_session_button",
        saveLabel = "Eintragen",
        initialInput = remember {
            SessionInput(initialDate, "08:00", null, "16:30", "30")
        },
        initial = WorkSession(
            date = initialDate, startTimeMillis = 0, locationId = initialLocationId, transportation = defaultTransportation
        ),
        dateEditable = true,
        sessions = sessions,
        locations = locations,
        toSession = { input, edited ->
            input.toSession(edited.locationId).copy(
                homeId = edited.homeId,
                transportation = edited.transportation,
                commuteTrips = edited.commuteTrips,
                notes = edited.notes
            )
        },
        onDismiss = onDismiss,
        onSave = onSave
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionFormDialog(
    title: String,
    tagPrefix: String,
    saveTag: String,
    saveLabel: String,
    initialInput: SessionInput,
    initial: WorkSession, // everything but the times
    dateEditable: Boolean,
    sessions: List<WorkSession>,
    locations: List<WorkLocation>,
    toSession: (input: SessionInput, edited: WorkSession) -> WorkSession,
    onDismiss: () -> Unit,
    onSave: (WorkSession) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var input by rememberSaveable { mutableStateOf(initialInput) }
    var locationId by rememberSaveable { mutableStateOf(initial.locationId) }
    var homeId by rememberSaveable { mutableStateOf(initial.homeId ?: locations.currentHome()?.id) }
    var transportation by rememberSaveable { mutableStateOf(initial.transportation) }
    var tripsDiffer by rememberSaveable { mutableStateOf(initial.commuteTrips != null) }
    var commuteTrips by rememberSaveable { mutableStateOf(initial.commuteTrips) }
    var notes by rememberSaveable { mutableStateOf(initial.notes) }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }

    // An unknown location has no commute
    val hasCommute = locations.firstOrNull { it.id == locationId }?.isHome == false
    // Previous homes stay selectable for entries from the time before moving
    val homes = locations.filter { it.isHome }
    val locationOptions = locations.filter { !it.isArchived || it.isHome || it.id == initial.locationId }

    fun editedSession() = toSession(
        input,
        initial.copy(
            locationId = locationId,
            homeId = homeId.takeIf { hasCommute },
            transportation = transportation.takeIf { hasCommute },
            commuteTrips = commuteTrips.takeIf { tripsDiffer && hasCommute },
            notes = notes
        )
    )

    // Entries that already overlap can still be changed otherwise, for example their notes
    fun findOverlap(session: WorkSession): WorkSession? =
        if (session.id != 0L && input.hasSameTimes(initialInput)) null
        else session.findOverlap(sessions, System.currentTimeMillis())

    AppDialog(
        title = title,
        onDismiss = onDismiss,
        confirmText = saveLabel,
        onConfirm = {
            errorMessage = input.validate(stored = initialInput)
                ?: findOverlap(editedSession())?.let(::overlapMessage)
            if (errorMessage == null) onSave(editedSession())
        },
        confirmTestTag = saveTag,
        dismissTestTag = "cancel_${tagPrefix}_session_button",
        onDelete = onDelete
    ) {
        if (dateEditable) {
            DateField(
                label = "Datum",
                date = input.date,
                onDateChange = { date ->
                    // ISO dates can be compared as text
                    input = input.copy(date = date, endDate = input.endDate?.takeIf { it > date })
                },
                modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_date_input")
            )
        } else {
            Text(
                text = "Datum: ${TimeUtils.formatDateDisplay(input.date)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        TimeField(
            label = "Startzeit",
            time = input.startTime,
            onTimeChange = { input = input.copy(startTime = it) },
            modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_start_time_input")
        )
        TimeField(
            label = "Endzeit",
            time = input.endTime,
            onTimeChange = { input = input.copy(endTime = it) },
            emptyText = "läuft…",
            modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_end_time_input")
        )
        if (input.endTime != null) {
            EndDateField(
                label = "Enddatum (optional)",
                startDate = input.date,
                endDate = input.endDate,
                onEndDateChange = { input = input.copy(endDate = it) },
                modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_end_date_input")
            )
        }

        OutlinedTextField(
            value = input.pauseMinutes,
            onValueChange = { input = input.copy(pauseMinutes = it) },
            label = { Text("Pausendauer (Minuten)") },
            leadingIcon = { Icon(Icons.Default.Pause, contentDescription = null) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_pause_input")
        )

        if (locationId == null) UnknownPlace(Modifier.testTag("${tagPrefix}_unknown_place"))
        else Text("Arbeitsort", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            locationOptions.forEach { option ->
                FilterChip(
                    selected = locationId == option.id,
                    onClick = { locationId = option.id },
                    label = { Text(option.label) },
                    modifier = Modifier.testTag("${tagPrefix}_chip_${option.label}")
                )
            }
        }

        if (hasCommute && homes.size > 1) {
            Text("Zuhause (für die Entfernung)", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                homes.forEach { home ->
                    FilterChip(
                        selected = homeId == home.id,
                        onClick = { homeId = home.id },
                        label = { Text(home.label) },
                        modifier = Modifier.testTag("${tagPrefix}_home_${home.label}")
                    )
                }
            }
        }

        // Transportmittel (nur wenn nicht von Zuhause / Home)
        if (hasCommute) {
            Text("Transportmittel", style = MaterialTheme.typography.labelMedium)
            TransportChips(transportation, { transportation = it }, tagPrefix)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(value = tripsDiffer, role = Role.Checkbox, onValueChange = { tripsDiffer = it })
                    .testTag("${tagPrefix}_trips_differ")
            ) {
                Checkbox(checked = tripsDiffer, onCheckedChange = null)
                Text(
                    "Weg weicht ab",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 8.dp)
                )
            }
            if (tripsDiffer) {
                Text("Weg zwischen Zuhause und Arbeitsort", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (listOf(null) + CommuteTrips.entries).forEach { trips ->
                        FilterChip(
                            selected = commuteTrips == trips,
                            onClick = { commuteTrips = trips },
                            label = { Text(trips?.label ?: "Hin und zurück") },
                            modifier = Modifier.testTag("${tagPrefix}_trips_${trips?.name ?: "BOTH"}")
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("Notizen (optional)") },
            modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_notes_input")
        )

        errorMessage?.let {
            ErrorText(it, modifier = Modifier.testTag("${tagPrefix}_error"))
        }
    }
}

@Composable
private fun DeleteEntryDialog(kind: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AppDialog(
        title = "$kind löschen",
        onDismiss = onDismiss,
        confirmText = "Löschen",
        onConfirm = onConfirm,
        isDestructive = true,
        confirmTestTag = "confirm_delete_button",
        dismissTestTag = "cancel_delete_button"
    ) {
        Text("Möchtest du diesen Eintrag löschen?")
    }
}
