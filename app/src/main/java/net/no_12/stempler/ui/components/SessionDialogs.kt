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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import net.no_12.stempler.R
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.CommuteTrips
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.data.model.currentHome
import net.no_12.stempler.domain.SessionInput
import net.no_12.stempler.domain.findOverlap
import net.no_12.stempler.ui.UiText
import net.no_12.stempler.ui.asString
import net.no_12.stempler.ui.label
import net.no_12.stempler.ui.overlapMessage
import net.no_12.stempler.ui.text
import net.no_12.stempler.util.Dates
import net.no_12.stempler.util.TimeUtils

@Stable
class EntryEditState(
    session: MutableState<WorkSession?>,
    isCheckingEnd: MutableState<Boolean>,
    absence: MutableState<Absence?>
) {
    var session by session
        private set

    var isCheckingEnd by isCheckingEnd
        private set
    var absence by absence
        private set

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
    }
}

@Composable
fun rememberEntryEditState(): EntryEditState {
    val session = rememberSaveable { mutableStateOf<WorkSession?>(null) }
    val isCheckingEnd = rememberSaveable { mutableStateOf(false) }
    val absence = rememberSaveable { mutableStateOf<Absence?>(null) }
    return remember(session, isCheckingEnd, absence) {
        EntryEditState(session, isCheckingEnd, absence)
    }
}

class EntryActions(
    val onUpdateSession: (before: WorkSession, after: WorkSession) -> Unit,
    val onDeleteSession: (Long) -> Unit,
    val onUpdateAbsence: (Absence) -> Unit,
    val onDeleteAbsence: (Long) -> Unit
)

/** Deletes without asking, it can be undone in the message below. */
@Composable
fun EntryEditDialogs(
    state: EntryEditState,
    sessions: List<WorkSession>,
    absences: List<Absence>,
    locations: List<WorkLocation>,
    defaultTransportation: Transport,
    actions: EntryActions
) {
    state.session?.let { session ->
        EditSessionDialog(
            session = session,
            sessions = sessions,
            locations = locations,
            defaultTransportation = defaultTransportation,
            onDismiss = state::close,
            onDelete = {
                actions.onDeleteSession(session.id)
                state.close()
            },
            onSave = { updated ->
                actions.onUpdateSession(session, if (state.isCheckingEnd) updated.copy(isEndEstimated = false) else updated)
                state.close()
            }
        )
    }
    state.absence?.let { absence ->
        EditAbsenceDialog(
            absence = absence,
            others = absences.filter { it.date == absence.date && it.id != absence.id },
            onDismiss = state::close,
            onDelete = {
                actions.onDeleteAbsence(absence.id)
                state.close()
            },
            onSave = {
                actions.onUpdateAbsence(it)
                state.close()
            }
        )
    }
}

/** @param defaultTransportation suggested if [session] had no commute */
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
        title = stringResource(R.string.session_edit_title),
        tagPrefix = "edit",
        saveTag = "save_edit_session_button",
        saveLabel = stringResource(R.string.save),
        initialInput = remember(session) { SessionInput.from(session) },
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
        title = stringResource(R.string.session_add_title),
        tagPrefix = "manual",
        saveTag = "save_manual_session_button",
        saveLabel = stringResource(R.string.add_entry),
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
    initial: WorkSession,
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
    var errorMessage by rememberSaveable { mutableStateOf<UiText?>(null) }

    val hasCommute = locations.firstOrNull { it.id == locationId }?.isHome == false
    // For entries from before moving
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

    // Existing overlaps must not block other changes
    fun findOverlap(session: WorkSession): WorkSession? =
        if (session.id != 0L && input.hasSameTimes(initialInput)) null
        else session.findOverlap(sessions, System.currentTimeMillis())

    AppDialog(
        title = title,
        onDismiss = onDismiss,
        confirmText = saveLabel,
        onConfirm = {
            errorMessage = input.validate(stored = initialInput)?.text
                ?: findOverlap(editedSession())?.let(::overlapMessage)
            if (errorMessage == null) onSave(editedSession())
        },
        confirmTestTag = saveTag,
        dismissTestTag = "cancel_${tagPrefix}_session_button",
        onDelete = onDelete,
        hasChanges = hasChanged(input, locationId, homeId, transportation, tripsDiffer, commuteTrips, notes)
    ) {
        if (dateEditable) {
            DateField(
                label = stringResource(R.string.date),
                date = input.date,
                onDateChange = { date ->
                    input = input.copy(date = date, endDate = input.endDate?.takeIf { it > date })
                },
                modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_date_input")
            )
        } else {
            Text(
                text = stringResource(R.string.date_value, TimeUtils.formatDateDisplay(input.date)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        TimeField(
            label = stringResource(R.string.start_time),
            time = input.startTime,
            onTimeChange = { input = input.copy(startTime = it) },
            modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_start_time_input")
        )
        TimeField(
            label = stringResource(R.string.end_time),
            time = input.endTime,
            onTimeChange = { input = input.copy(endTime = it) },
            emptyText = stringResource(R.string.session_open_end),
            modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_end_time_input")
        )
        if (input.endTime != null) {
            EndDateField(
                label = stringResource(R.string.end_date),
                startDate = input.date,
                endDate = input.endDate,
                onEndDateChange = { input = input.copy(endDate = it) },
                modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_end_date_input")
            )
        }

        OutlinedTextField(
            value = input.pauseMinutes,
            onValueChange = { input = input.copy(pauseMinutes = it) },
            label = { Text(stringResource(R.string.pause_minutes)) },
            leadingIcon = { Icon(Icons.Default.Pause, contentDescription = null) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_pause_input")
        )

        if (locationId == null) UnknownPlace(Modifier.testTag("${tagPrefix}_unknown_place"))
        else Text(stringResource(R.string.place), style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            locationOptions.forEach { option ->
                FilterChip(
                    selected = locationId == option.id,
                    onClick = { locationId = option.id },
                    label = { Text(option.label.asString()) },
                    modifier = Modifier.testTag("${tagPrefix}_chip_${option.label.asString()}")
                )
            }
        }

        if (hasCommute && homes.size > 1) {
            Text(stringResource(R.string.session_home), style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                homes.forEach { home ->
                    FilterChip(
                        selected = homeId == home.id,
                        onClick = { homeId = home.id },
                        label = { Text(home.label.asString()) },
                        modifier = Modifier.testTag("${tagPrefix}_home_${home.label.asString()}")
                    )
                }
            }
        }

        if (hasCommute) {
            Text(stringResource(R.string.transport), style = MaterialTheme.typography.labelMedium)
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
                    stringResource(R.string.trips_differ),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 8.dp)
                )
            }
            if (tripsDiffer) {
                Text(stringResource(R.string.trips_title), style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (listOf(null) + CommuteTrips.entries).forEach { trips ->
                        FilterChip(
                            selected = commuteTrips == trips,
                            onClick = { commuteTrips = trips },
                            label = { Text(trips.label.asString()) },
                            modifier = Modifier.testTag("${tagPrefix}_trips_${trips?.name ?: "BOTH"}")
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text(stringResource(R.string.notes)) },
            modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_notes_input")
        )

        errorMessage?.let {
            ErrorText(it.asString(), modifier = Modifier.testTag("${tagPrefix}_error"))
        }
    }
}
