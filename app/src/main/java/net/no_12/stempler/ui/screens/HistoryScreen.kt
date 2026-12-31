package net.no_12.stempler.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BeachAccess
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.ui.components.AbsenceCard
import net.no_12.stempler.ui.components.AddAbsenceDialog
import net.no_12.stempler.ui.components.compactDayHeight
import net.no_12.stempler.ui.components.dayHeight
import net.no_12.stempler.ui.components.CardSelection
import net.no_12.stempler.ui.components.DeleteSelectionDialog
import net.no_12.stempler.ui.components.EntrySelection
import net.no_12.stempler.ui.components.SelectionBar
import net.no_12.stempler.ui.components.EntryEditDialogs
import net.no_12.stempler.ui.components.rememberEntryEditState
import net.no_12.stempler.ui.components.ManualSessionDialog
import net.no_12.stempler.ui.components.MonthCalendarCard
import net.no_12.stempler.ui.components.WorkSessionCard
import net.no_12.stempler.ui.components.collapsingHeight
import net.no_12.stempler.util.Dates
import net.no_12.stempler.util.TimeUtils
import net.no_12.stempler.domain.AbsenceInput
import net.no_12.stempler.domain.WorkSchedule
import net.no_12.stempler.domain.workedTime

private enum class HistoryFilter(val label: String) {
    ALL("Alle"),
    WORK("Arbeitszeiten"),
    ABSENCES("Abwesenheiten")
}

/** Everything that is listed under one date. */
private class HistoryDay(
    val date: String,
    val sessions: List<WorkSession>,
    val absences: List<Absence>
) {
    val hasEntries get() = sessions.isNotEmpty() || absences.isNotEmpty()
}

/** Every day from the year of the first entry to the end of next year, newest first. */
@Composable
private fun rememberAllDates(
    sessions: List<WorkSession>,
    absences: List<Absence>,
    today: String,
    pickedDate: String
): List<String> {
    val (firstYear, lastYear) = remember(sessions, absences, today, pickedDate) {
        fun year(date: String) = Dates.yearOf(date)
        val years = sessions.map { year(it.date) } +
            absences.map { year(it.date) } +
            year(pickedDate) + year(today) + (year(today) + 1)
        years.min() to years.max()
    }
    return remember(firstYear, lastYear) {
        Dates.daysBetween(
            Dates.yearRange(firstYear).first,
            Dates.yearRange(lastYear).second
        ).asReversed()
    }
}

/**
 * Newest first. Without a filter these are [allDates], otherwise only days with matching entries
 * and [pickedDate], so that the selected day never disappears.
 */
private fun historyDays(
    sessions: List<WorkSession>,
    absences: List<Absence>,
    filter: HistoryFilter,
    allDates: List<String>,
    pickedDate: String
): List<HistoryDay> {
    val sessionsByDate = if (filter == HistoryFilter.ABSENCES) emptyMap() else sessions.groupBy { it.date }
    val shownAbsences = if (filter == HistoryFilter.WORK) emptyList() else absences
    val absencesByDate = shownAbsences.groupBy { it.date }
    val dates = if (filter == HistoryFilter.ALL) allDates
    else (sessionsByDate.keys + absencesByDate.keys + pickedDate).sortedDescending()

    return dates.map { date ->
        HistoryDay(
            date = date,
            sessions = sessionsByDate[date].orEmpty(),
            absences = absencesByDate[date].orEmpty()
        )
    }
}

@Composable
fun HistoryTab(viewModel: HistoryViewModel = viewModel(), editViewModel: EntryEditViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HistoryScreen(
        state = state ?: return,
        onUpdateSession = editViewModel::updateSession,
        onDeleteSession = editViewModel::deleteSession,
        onManualAdd = viewModel::addSession,
        onAddAbsence = viewModel::addAbsences,
        onDeleteAbsence = editViewModel::deleteAbsence,
        onDeleteEntries = editViewModel::deleteEntries,
        onUpdateAbsence = editViewModel::updateAbsence
    )
}

@Composable
fun HistoryScreen(
    state: HistoryUiState,
    onUpdateSession: (before: WorkSession, after: WorkSession) -> Unit,
    onDeleteSession: (Long) -> Unit,
    onManualAdd: (WorkSession) -> Unit,
    onAddAbsence: (AbsenceInput) -> Unit,
    onDeleteAbsence: (Long) -> Unit,
    onDeleteEntries: (EntrySelection) -> Unit,
    onUpdateAbsence: (Absence) -> Unit
) {
    val locations = state.locations
    val entryEdit = rememberEntryEditState()
    var newSessionDate by rememberSaveable { mutableStateOf<String?>(null) }
    var newAbsenceDate by rememberSaveable { mutableStateOf<String?>(null) }

    HistoryContent(
        sessions = state.sessions,
        absences = state.absences,
        today = state.today,
        now = state.now,
        locations = locations,
        schedule = state.schedule,
        onAddSession = { newSessionDate = it },
        onEditSession = { entryEdit.edit(it) },
        onAddAbsence = { newAbsenceDate = it },
        onEditAbsence = { entryEdit.edit(it) },
        onDeleteEntries = onDeleteEntries
    )

    EntryEditDialogs(
        entryEdit, state.sessions, state.absences, locations, state.profile.defaultTransportation,
        onUpdateSession, onDeleteSession, onUpdateAbsence, onDeleteAbsence
    )

    val activeLocations = locations.filter { !it.isArchived }
    val defaultLocation = activeLocations.firstOrNull { !it.isHome } ?: activeLocations.firstOrNull()
    if (defaultLocation != null) newSessionDate?.let { date ->
        ManualSessionDialog(
            initialDate = date,
            initialLocationId = defaultLocation.id,
            defaultTransportation = state.profile.defaultTransportation,
            sessions = state.sessions,
            locations = locations,
            onDismiss = { newSessionDate = null },
            onSave = {
                onManualAdd(it)
                newSessionDate = null
            }
        )
    }

    newAbsenceDate?.let { date ->
        AddAbsenceDialog(
            initialDate = date,
            onDismiss = { newAbsenceDate = null },
            onSave = {
                onAddAbsence(it)
                newAbsenceDate = null
            }
        )
    }
}

private const val DAY_KEY_PREFIX = "day_"
private val FILTER_HEIGHT = 48.dp

/** Makes the calendar compact while scrolling down and restores it while scrolling up. */
private class CalendarCollapse(private val rangePx: Float) : NestedScrollConnection {
    var fraction by mutableFloatStateOf(0f)
        private set

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        val old = fraction
        fraction = (old - available.y / rangePx).coerceIn(0f, 1f)
        return Offset(0f, (old - fraction) * rangePx)
    }
}

/**
 * Date of the topmost day whose header is visible. If the next header is still in the lower half,
 * it is the day that fills the top of the list.
 */
private fun LazyListState.topDate(maxHiddenPx: Float): String? {
    val days = layoutInfo.visibleItemsInfo.filter { (it.key as? String)?.startsWith(DAY_KEY_PREFIX) == true }
    val top = days.firstOrNull { it.offset >= -maxHiddenPx && it.offset < layoutInfo.viewportSize.height / 2 }
        ?: days.lastOrNull { it.offset < 0 }
        ?: days.firstOrNull()
    return (top?.key as? String)?.removePrefix(DAY_KEY_PREFIX)
}

/**
 * The calendar and the list always show the same day: the selected one is at the top of the list.
 *
 * @param now up to which a running session counts
 */
@Composable
internal fun HistoryContent(
    sessions: List<WorkSession>,
    absences: List<Absence>,
    today: String,
    now: Long,
    locations: List<WorkLocation>,
    schedule: WorkSchedule,
    onAddSession: (date: String) -> Unit,
    onEditSession: (WorkSession) -> Unit,
    onAddAbsence: (date: String) -> Unit,
    onEditAbsence: (Absence) -> Unit,
    onDeleteEntries: (EntrySelection) -> Unit
) {
    // Null unless entries are being selected
    var markedEntries by rememberSaveable { mutableStateOf<EntrySelection?>(null) }
    val selection = remember(markedEntries, sessions, absences) { markedEntries?.existing(sessions, absences) }
    var confirmDeletion by rememberSaveable { mutableStateOf(false) }
    if (selection != null) BackHandler { markedEntries = null }

    var filter by rememberSaveable { mutableStateOf(HistoryFilter.ALL) }
    var selectedDate by rememberSaveable { mutableStateOf(today) }
    // Stays in the filtered list even without entries until another day is picked
    var pickedDate by rememberSaveable { mutableStateOf(today) }
    // Day the list still has to jump to
    var jumpTarget by remember { mutableStateOf<String?>(selectedDate) }

    val density = LocalDensity.current
    val listState = rememberLazyListState()
    val allDates = rememberAllDates(sessions, absences, today, pickedDate)
    val days = remember(sessions, absences, filter, allDates, pickedDate) {
        historyDays(sessions, absences, filter, allDates, pickedDate)
    }

    fun jumpTo(date: String) {
        pickedDate = date
        selectedDate = date
        jumpTarget = date
    }

    LaunchedEffect(jumpTarget) {
        jumpTarget?.let { target ->
            try {
                listState.scrollToItem(days.indexOfFirst { it.date == target }.coerceAtLeast(0))
            } finally {
                // Also if the user is dragging the list, which cancels the jump. A newer target has its own jump.
                if (jumpTarget == target) jumpTarget = null
            }
        }
    }
    LaunchedEffect(listState, density) {
        val maxHiddenPx = with(density) { 12.dp.toPx() }
        snapshotFlow { listState.topDate(maxHiddenPx) }.collect { date ->
            if (date != null && jumpTarget == null) selectedDate = date
        }
    }

    val collapsedPerWeek = dayHeight() - compactDayHeight()
    val collapse = remember(density, collapsedPerWeek) {
        // Five weeks are typical, the exact number does not matter for the scroll feeling
        CalendarCollapse(with(density) { (collapsedPerWeek * 5 + FILTER_HEIGHT).toPx() })
    }

    val calendar = @Composable { modifier: Modifier, fraction: () -> Float ->
        MonthCalendarCard(
            sessions = sessions,
            absences = absences,
            schedule = schedule,
            today = today,
            now = now,
            selectedDate = selectedDate,
            onSelect = ::jumpTo,
            onMonthChange = { month ->
                val (first, last) = Dates.monthRange(month)
                jumpTo(
                    if (today in first..last) today
                    else days.firstOrNull { it.date in first..last && it.hasEntries }?.date ?: first
                )
            },
            modifier = modifier,
            collapse = fraction
        )
    }
    val filterRow = @Composable { modifier: Modifier ->
        FilterRow(
            selected = filter,
            onSelect = {
                filter = it
                jumpTo(selectedDate)
            },
            onStartSelection = { markedEntries = EntrySelection() },
            modifier = modifier
        )
    }
    val selectionBar = @Composable { selection: EntrySelection ->
        SelectionBar(
            selection,
            onDelete = { confirmDeletion = true },
            onCancel = { markedEntries = null },
            modifier = Modifier.height(FILTER_HEIGHT)
        )
    }
    val list = @Composable { modifier: Modifier ->
        LazyColumn(
            state = listState,
            modifier = modifier.testTag("history_list"),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(days, key = { DAY_KEY_PREFIX + it.date }) { day ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DayHeader(
                        day = day,
                        schedule = schedule,
                        now = now,
                        isSelected = day.date == selectedDate
                    )
                    day.absences.forEach { absence ->
                        AbsenceCard(
                            absence, day.absences, schedule,
                            onEdit = { onEditAbsence(absence) },
                            selection = CardSelection(
                                isActive = selection != null,
                                isSelected = selection != null && absence.id in selection.absenceIds,
                                onToggle = { markedEntries = (selection ?: EntrySelection()).toggle(absence) }
                            )
                        )
                    }
                    day.sessions.forEach { session ->
                        WorkSessionCard(
                            session = session,
                            locations = locations,
                            workedTime = session.workedTime(schedule.roundingAt(session.date), now),
                            onEdit = onEditSession,
                            selection = CardSelection(
                                isActive = selection != null,
                                isSelected = selection != null && session.id in selection.sessionIds,
                                onToggle = { markedEntries = (selection ?: EntrySelection()).toggle(session) }
                            )
                        )
                    }
                }
            }
            // Lets the last day reach the top as well
            item(key = "end") { Spacer(Modifier.fillParentMaxHeight()) }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().testTag("history_screen")) {
        if (maxWidth > maxHeight && maxWidth >= 560.dp) {
            // Landscape: not enough height for both below each other
            Row(
                modifier = Modifier.fillMaxSize().padding(start = 16.dp, top = 16.dp, end = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    calendar(Modifier) { 0f }
                    if (selection != null) selectionBar(selection) else filterRow(Modifier.height(FILTER_HEIGHT))
                }
                list(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            val showFilter by remember(collapse) { derivedStateOf { collapse.fraction < 0.95f } }
            Column(Modifier.fillMaxSize().nestedScroll(collapse).padding(horizontal = 16.dp)) {
                // Dragging the calendar scrolls the list too
                calendar(
                    Modifier
                        .padding(top = 16.dp, bottom = 4.dp)
                        .scrollable(listState, Orientation.Vertical, reverseDirection = true)
                ) { collapse.fraction }
                if (selection != null) selectionBar(selection)
                else if (showFilter) {
                    filterRow(
                        Modifier
                            .collapsingHeight(FILTER_HEIGHT, 0.dp) { collapse.fraction }
                            .clipToBounds()
                            .graphicsLayer { alpha = 1f - collapse.fraction }
                    )
                }
                list(Modifier.weight(1f).fillMaxWidth())
            }
        }
        if (selection == null) AddEntryMenu(
            date = selectedDate,
            onAddSession = { onAddSession(selectedDate) },
            onAddAbsence = { onAddAbsence(selectedDate) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        )
    }

    if (confirmDeletion && selection != null) {
        DeleteSelectionDialog(
            selection,
            onConfirm = {
                confirmDeletion = false
                markedEntries = null
                onDeleteEntries(selection)
            },
            onDismiss = { confirmDeletion = false }
        )
    }
}

@Composable
private fun FilterRow(
    selected: HistoryFilter,
    onSelect: (HistoryFilter) -> Unit,
    onStartSelection: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HistoryFilter.values().forEach { filter ->
                FilterChip(
                    selected = filter == selected,
                    onClick = { onSelect(filter) },
                    label = { Text(filter.label) },
                    modifier = Modifier.testTag("history_filter_${filter.name}")
                )
            }
        }
        IconButton(onClick = onStartSelection, modifier = Modifier.testTag("start_selection")) {
            Icon(Icons.Default.Checklist, contentDescription = "Einträge auswählen")
        }
    }
}

@Composable
private fun DayHeader(
    day: HistoryDay,
    schedule: WorkSchedule,
    now: Long,
    isSelected: Boolean
) {
    val summary = buildList {
        // A single entry shows its time itself
        if (day.sessions.size > 1) {
            val workedTime = day.sessions.workedTime(schedule, now)
            add(TimeUtils.formatDuration(workedTime.netMinutes))
            if (workedTime.roundedMinutes != workedTime.netMinutes) {
                add("gerundet ${TimeUtils.formatDuration(workedTime.roundedMinutes)}")
            }
        }
        schedule.holidayAt(day.date)?.let { add(it) }
    }

    // Days without anything to show stay in the background
    val isHighlighted = isSelected || day.hasEntries || summary.isNotEmpty()

    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).testTag("history_day_${day.date}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = dayLabel(day.date),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.Normal,
                color = if (isHighlighted) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (summary.isNotEmpty()) {
                Text(
                    text = summary.joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun dayLabel(date: String) =
    "${TimeUtils.formatDayOfWeek(date)}, ${TimeUtils.formatDateDisplay(date)}"

/** Floating button that adds an entry for the selected day, which the menu names. */
@Composable
private fun AddEntryMenu(
    date: String,
    onAddSession: () -> Unit,
    onAddAbsence: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showMenu by remember { mutableStateOf(false) }
    Box(modifier) {
        ExtendedFloatingActionButton(
            text = { Text("Eintragen") },
            icon = { Icon(Icons.Default.Add, contentDescription = null) },
            onClick = { showMenu = true },
            containerColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.testTag("history_add")
        )
        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
            Text(
                text = dayLabel(date),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp).testTag("add_entry_date")
            )
            DropdownMenuItem(
                text = { Text("Arbeitszeit") },
                leadingIcon = { Icon(Icons.Default.Timer, contentDescription = null) },
                onClick = {
                    showMenu = false
                    onAddSession()
                },
                modifier = Modifier.testTag("add_session_item")
            )
            DropdownMenuItem(
                text = { Text("Urlaub, Krankheit, Sonderurlaub") },
                leadingIcon = { Icon(Icons.Default.BeachAccess, contentDescription = null) },
                onClick = {
                    showMenu = false
                    onAddAbsence()
                },
                modifier = Modifier.testTag("add_absence_item")
            )
        }
    }
}
