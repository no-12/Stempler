package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BeachAccess
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Absence
import com.example.data.model.AbsenceType
import com.example.data.model.UserProfile
import com.example.data.model.WorkSession
import com.example.util.CalendarDay
import com.example.util.TimeUtils
import com.example.util.WorkBalance
import java.text.SimpleDateFormat
import java.util.GregorianCalendar
import java.util.Locale

/** What a day can be marked with. The letter keeps the meaning readable without colors. */
internal enum class DayMark(val letter: String, val label: String, val light: Color, val dark: Color) {
    HOLIDAY("F", "Feiertag", Color(0xFFFBE3A2), Color(0xFF6B5310)),
    SICK("K", "Krankheit", Color(0xFFF7C6C5), Color(0xFF7A2E2E)),
    VACATION("U", "Urlaub", Color(0xFFBFE8C7), Color(0xFF1F5A30)),
    SPECIAL("S", "Sonderurlaub", Color(0xFFE3CFF5), Color(0xFF553A78)),
    WORK("A", "Arbeit", Color(0xFFCFE0F5), Color(0xFF2B4A72))
}

internal fun AbsenceType.mark(): DayMark = when (this) {
    AbsenceType.KRANKHEIT -> DayMark.SICK
    AbsenceType.URLAUB -> DayMark.VACATION
    AbsenceType.SONDERURLAUB -> DayMark.SPECIAL
}

/** All marks of the day, the first one determines the color. */
private fun CalendarDay.marks(): List<DayMark> = buildList {
    if (holiday != null) add(DayMark.HOLIDAY)
    addAll(absences.map { it.type.mark() }.distinct().sorted())
    if (workedMinutes != null) add(DayMark.WORK)
}

private fun CalendarDay.details(): List<String> = buildList {
    holiday?.let { add("Feiertag: $it") }
    absences.forEach { add(it.type.displayName + if (it.isHalfDay) " (halber Tag)" else "") }
    workedMinutes?.let { add("Arbeit: ${TimeUtils.formatDuration(it)}") }
    if (isEmpty()) add("Keine Einträge")
}

/**
 * Month overview of work days, absences and public holidays.
 * New entries are added for the selected day.
 */
@Composable
fun MonthCalendarCard(
    sessions: List<WorkSession>,
    absences: List<Absence>,
    profile: UserProfile,
    today: String,
    onAddSession: (date: String) -> Unit,
    onAddAbsence: (date: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var year by rememberSaveable { mutableIntStateOf(today.substring(0, 4).toInt()) }
    var month by rememberSaveable { mutableIntStateOf(today.substring(5, 7).toInt()) }
    var showLegend by rememberSaveable { mutableStateOf(false) }
    var selectedDate by rememberSaveable { mutableStateOf<String?>(null) }

    fun moveBy(months: Int) {
        val index = year * 12 + (month - 1) + months
        year = index / 12
        month = index % 12 + 1
        selectedDate = null
    }

    fun showToday() {
        year = today.substring(0, 4).toInt()
        month = today.substring(5, 7).toInt()
        selectedDate = today
    }

    val days = remember(sessions, absences, profile, year, month) {
        WorkBalance.calendarMonth(sessions, absences, profile, year, month)
    }

    Card(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            CalendarHeader(
                year = year,
                month = month,
                showLegend = showLegend,
                onMove = ::moveBy,
                onToday = ::showToday,
                onToggleLegend = { showLegend = !showLegend }
            )
            if (showLegend) Legend()
            MonthGrid(
                days = days,
                today = today,
                selectedDate = selectedDate,
                onSelect = { selectedDate = if (selectedDate == it) null else it }
            )
            days.firstOrNull { it.date == selectedDate }?.let { day ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DayDetails(day, modifier = Modifier.weight(1f))
                    AddEntryButton(
                        onAddSession = { onAddSession(day.date) },
                        onAddAbsence = { onAddAbsence(day.date) }
                    )
                }
            }
        }
    }
}

/** Month navigation and calendar actions in a single line. */
@Composable
private fun CalendarHeader(
    year: Int,
    month: Int,
    showLegend: Boolean,
    onMove: (Int) -> Unit,
    onToday: () -> Unit,
    onToggleLegend: () -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onMove(-1) }, modifier = Modifier.size(40.dp).testTag("calendar_previous")) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Vorheriger Monat")
        }
        Text(
            SimpleDateFormat("MMMM yyyy", Locale.GERMAN).format(GregorianCalendar(year, month - 1, 1).time),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).testTag("calendar_title")
        )
        IconButton(onClick = { onMove(1) }, modifier = Modifier.size(40.dp).testTag("calendar_next")) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Nächster Monat")
        }
        TextButton(
            onClick = onToday,
            contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = Modifier.testTag("calendar_today")
        ) {
            Text("Heute")
        }
        IconButton(onClick = onToggleLegend, modifier = Modifier.size(40.dp).testTag("calendar_legend_toggle")) {
            Icon(
                if (showLegend) Icons.Filled.Info else Icons.Outlined.Info,
                contentDescription = if (showLegend) "Legende ausblenden" else "Legende einblenden"
            )
        }
    }
}

@Composable
private fun MonthGrid(
    days: List<CalendarDay>,
    today: String,
    selectedDate: String?,
    onSelect: (String) -> Unit
) {
    Row(Modifier.fillMaxWidth()) {
        listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So").forEach {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    val cells: List<CalendarDay?> = List(days.first().dayOfWeek - 1) { null } + days
    Column {
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { index ->
                    val day = week.getOrNull(index)
                    if (day == null) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        DayCell(
                            day = day,
                            isToday = day.date == today,
                            isSelected = day.date == selectedDate,
                            onClick = { onSelect(day.date) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    day: CalendarDay,
    isToday: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier
) {
    val marks = day.marks()
    val shape = RoundedCornerShape(8.dp)
    val description = "${TimeUtils.formatDateDisplay(day.date)}${if (isToday) ", heute" else ""}: " +
        day.details().joinToString()

    Box(
        modifier = modifier
            .height(40.dp)
            .clickable(onClick = onClick)
            .testTag("calendar_day_${day.date}")
            .clearAndSetSemantics {
                contentDescription = description
                selected = isSelected
                role = Role.Button
                onClick { onClick(); true }
            }
            .padding(2.dp)
            .clip(shape)
            .background(marks.firstOrNull()?.color() ?: Color.Transparent)
            .then(
                when {
                    isSelected -> Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, shape)
                    isToday -> Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
                    else -> Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                day.date.takeLast(2).trimStart('0'),
                fontSize = 14.sp,
                lineHeight = 16.sp,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal
            )
            if (marks.isNotEmpty()) {
                Text(
                    marks.joinToString("+") { it.letter },
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun DayDetails(day: CalendarDay, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 4.dp).testTag("calendar_details")) {
        Text(
            // The year is already shown in the header
            "${TimeUtils.getDayOfWeekDisplay(day.date)}, " +
                TimeUtils.formatDateDisplay(day.date).removeSuffix(" ${day.date.take(4)}"),
            style = MaterialTheme.typography.labelLarge
        )
        day.details().forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun AddEntryButton(onAddSession: () -> Unit, onAddAbsence: () -> Unit) {
    var showMenu by remember { mutableStateOf(false) }
    Box {
        Button(onClick = { showMenu = true }, modifier = Modifier.testTag("calendar_add")) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Eintragen")
        }
        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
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

/** One tinted label per mark; its bold first letter is the one shown in the day cells. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend() {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.testTag("calendar_legend")
    ) {
        listOf(DayMark.WORK, DayMark.VACATION, DayMark.SICK, DayMark.SPECIAL, DayMark.HOLIDAY).forEach { mark ->
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Black)) { append(mark.label.take(1)) }
                    append(mark.label.drop(1))
                },
                fontSize = 11.sp,
                lineHeight = 14.sp,
                letterSpacing = 0.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(mark.color())
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
internal fun DayMark.color(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) light else dark
