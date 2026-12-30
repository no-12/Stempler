package com.example.ui.screens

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
import com.example.data.model.Absence
import com.example.data.model.RoadDistance
import com.example.data.model.WorkLocation
import com.example.data.model.WorkSession
import com.example.ui.components.AbsenceCard
import com.example.ui.components.AddAbsenceDialog
import com.example.ui.components.COMPACT_DAY_HEIGHT
import com.example.ui.components.DAY_HEIGHT
import com.example.ui.components.DeleteAbsenceDialog
import com.example.ui.components.DeleteSessionDialog
import com.example.ui.components.EditSessionDialog
import com.example.ui.components.ManualSessionDialog
import com.example.ui.components.MonthCalendarCard
import com.example.ui.components.WorkSessionCard
import com.example.ui.components.collapsingHeight
import com.example.util.TimeUtils
import com.example.util.WorkBalance
import com.example.util.WorkSchedule

private enum class HistoryFilter(val label: String) {
    ALL("Alle"),
    WORK("Arbeitszeiten"),
    ABSENCES("Abwesenheiten")
}

/**
 * Everything that is listed under one date. Absences are listed under their first day,
 * [ongoingAbsences] started earlier.
 */
private class HistoryDay(
    val date: String,
    val sessions: List<WorkSession>,
    val absences: List<Absence>,
    val ongoingAbsences: List<Absence>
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
        fun year(date: String) = date.take(4).toInt()
        val years = sessions.map { year(it.date) } +
            absences.flatMap { listOf(year(it.startDate), year(it.endDate)) } +
            year(pickedDate) + year(today) + (year(today) + 1)
        years.min() to years.max()
    }
    return remember(firstYear, lastYear) {
        WorkBalance.daysBetween(
            WorkBalance.yearRange(firstYear).first,
            WorkBalance.yearRange(lastYear).second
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
    val absencesByDate = shownAbsences.groupBy { it.startDate }
    val dates = if (filter == HistoryFilter.ALL) allDates
    else (sessionsByDate.keys + absencesByDate.keys + pickedDate).sortedDescending()

    return dates.map { date ->
        HistoryDay(
            date = date,
            sessions = sessionsByDate[date].orEmpty(),
            absences = absencesByDate[date].orEmpty(),
            ongoingAbsences = shownAbsences.filter { it.startDate < date && date <= it.endDate }
        )
    }
}

@Composable
fun HistoryTab(viewModel: HistoryViewModel = viewModel(), editViewModel: SessionEditViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HistoryScreen(
        state = state ?: return,
        onUpdateSession = editViewModel::updateSession,
        onDeleteSession = editViewModel::deleteSession,
        onManualAdd = viewModel::addSession,
        onAddAbsence = viewModel::addAbsence,
        onDeleteAbsence = viewModel::deleteAbsence
    )
}

@Composable
fun HistoryScreen(
    state: HistoryUiState,
    onUpdateSession: (before: WorkSession, after: WorkSession) -> Unit,
    onDeleteSession: (Long) -> Unit,
    onManualAdd: (WorkSession) -> Unit,
    onAddAbsence: (Absence) -> Unit,
    onDeleteAbsence: (Absence) -> Unit
) {
    val locations = state.locations
    var sessionToEdit by rememberSaveable { mutableStateOf<WorkSession?>(null) }
    var sessionToDelete by rememberSaveable { mutableStateOf<WorkSession?>(null) }
    var absenceToDelete by rememberSaveable { mutableStateOf<Absence?>(null) }
    var newSessionDate by rememberSaveable { mutableStateOf<String?>(null) }
    var newAbsenceDate by rememberSaveable { mutableStateOf<String?>(null) }

    HistoryContent(
        sessions = state.sessions,
        absences = state.absences,
        today = state.today,
        locations = locations,
        roadDistances = state.roadDistances,
        schedule = state.schedule,
        onAddSession = { newSessionDate = it },
        onEditSession = { sessionToEdit = it },
        onDeleteSession = { sessionToDelete = it },
        onAddAbsence = { newAbsenceDate = it },
        onDeleteAbsence = { absenceToDelete = it }
    )

    sessionToEdit?.let { session ->
        EditSessionDialog(
            session = session,
            locations = locations,
            onDismiss = { sessionToEdit = null },
            onSave = { updated ->
                onUpdateSession(session, updated)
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

    val activeLocations = locations.filter { !it.isArchived }
    val defaultLocation = activeLocations.firstOrNull { !it.isHome } ?: activeLocations.firstOrNull()
    if (defaultLocation != null) newSessionDate?.let { date ->
        ManualSessionDialog(
            initialDate = date,
            initialLocationId = defaultLocation.id,
            defaultTransportation = state.profile.defaultTransportation,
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

/** The calendar and the list always show the same day: the selected one is at the top of the list. */
@Composable
internal fun HistoryContent(
    sessions: List<WorkSession>,
    absences: List<Absence>,
    today: String,
    locations: List<WorkLocation>,
    roadDistances: List<RoadDistance>,
    schedule: WorkSchedule,
    onAddSession: (date: String) -> Unit,
    onEditSession: (WorkSession) -> Unit,
    onDeleteSession: (WorkSession) -> Unit,
    onAddAbsence: (date: String) -> Unit,
    onDeleteAbsence: (Absence) -> Unit
) {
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
            listState.scrollToItem(days.indexOfFirst { it.date == target }.coerceAtLeast(0))
            jumpTarget = null
        }
    }
    LaunchedEffect(listState, density) {
        val maxHiddenPx = with(density) { 12.dp.toPx() }
        snapshotFlow { listState.topDate(maxHiddenPx) }.collect { date ->
            if (date != null && jumpTarget == null) selectedDate = date
        }
    }

    val collapse = remember(density) {
        // Five weeks are typical, the exact number does not matter for the scroll feeling
        CalendarCollapse(with(density) { ((DAY_HEIGHT - COMPACT_DAY_HEIGHT) * 5 + FILTER_HEIGHT).toPx() })
    }

    val calendar = @Composable { modifier: Modifier, fraction: () -> Float ->
        MonthCalendarCard(
            sessions = sessions,
            absences = absences,
            schedule = schedule,
            today = today,
            selectedDate = selectedDate,
            onSelect = ::jumpTo,
            onMonthChange = { year, month ->
                val (first, last) = WorkBalance.monthRange(year, month)
                jumpTo(
                    if (today in first..last) today
                    else days.firstOrNull { it.date in first..last && it.hasEntries }?.date ?: first
                )
            },
            modifier = modifier,
            collapse = fraction
        )
    }
    val filterChips = @Composable { modifier: Modifier ->
        FilterChips(
            selected = filter,
            onSelect = {
                filter = it
                jumpTo(selectedDate)
            },
            modifier = modifier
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
                        isSelected = day.date == selectedDate
                    )
                    day.absences.forEach { absence ->
                        AbsenceCard(absence, absences, schedule, onDelete = { onDeleteAbsence(absence) })
                    }
                    day.sessions.forEach { session ->
                        WorkSessionCard(
                            session = session,
                            locations = locations,
                            roadDistances = roadDistances,
                            roundingMode = schedule.roundingAt(session.date),
                            onEdit = onEditSession,
                            onDelete = onDeleteSession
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
                    filterChips(Modifier.height(FILTER_HEIGHT))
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
                if (showFilter) {
                    filterChips(
                        Modifier
                            .collapsingHeight(FILTER_HEIGHT, 0.dp) { collapse.fraction }
                            .clipToBounds()
                            .graphicsLayer { alpha = 1f - collapse.fraction }
                    )
                }
                list(Modifier.weight(1f).fillMaxWidth())
            }
        }
        AddEntryMenu(
            date = selectedDate,
            onAddSession = { onAddSession(selectedDate) },
            onAddAbsence = { onAddAbsence(selectedDate) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        )
    }
}

@Composable
private fun FilterChips(selected: HistoryFilter, onSelect: (HistoryFilter) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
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
}

@Composable
private fun DayHeader(
    day: HistoryDay,
    schedule: WorkSchedule,
    isSelected: Boolean
) {
    val summary = buildList {
        if (day.sessions.isNotEmpty()) {
            val netMinutes = day.sessions.map { TimeUtils.calculateNetMinutes(it) }
            val rounded = netMinutes.sumOf { TimeUtils.roundMinutes(it, schedule.roundingAt(day.date)) }
            add("${TimeUtils.formatDuration(netMinutes.sum())} | ${TimeUtils.formatDecimalHours(rounded / 60.0)}")
        }
        schedule.holidayAt(day.date)?.let { add(it) }
        if (day.ongoingAbsences.isNotEmpty() && schedule.isWorkDay(day.date)) {
            day.ongoingAbsences.forEach {
                add("${it.type.displayName} bis ${TimeUtils.formatShortDate(it.endDate)}")
            }
        }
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
    "${TimeUtils.getDayOfWeekDisplay(date).take(2)}, ${TimeUtils.formatDateDisplay(date)}"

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
