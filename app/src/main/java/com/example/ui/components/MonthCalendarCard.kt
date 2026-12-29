package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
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

/** Height that shrinks from [expanded] to [compact]; [collapse] is only read during layout. */
internal fun Modifier.collapsingHeight(expanded: Dp, compact: Dp, collapse: () -> Float): Modifier =
    layout { measurable, constraints ->
        val height = lerp(expanded, compact, collapse()).roundToPx()
        val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
        layout(placeable.width, height) { placeable.place(0, 0) }
    }

internal val DAY_HEIGHT = 40.dp
internal val COMPACT_DAY_HEIGHT = 28.dp
private const val FREE_DAY_ALPHA = 0.4f

/**
 * Overview of the month of [selectedDate] with work days, absences and public holidays.
 *
 * @param collapse 0 = normal, 1 = compact
 */
@Composable
fun MonthCalendarCard(
    sessions: List<WorkSession>,
    absences: List<Absence>,
    profile: UserProfile,
    today: String,
    selectedDate: String,
    onSelect: (date: String) -> Unit,
    onMonthChange: (year: Int, month: Int) -> Unit,
    modifier: Modifier = Modifier,
    collapse: () -> Float = { 0f }
) {
    val year = selectedDate.substring(0, 4).toInt()
    val month = selectedDate.substring(5, 7).toInt()
    var showLegend by rememberSaveable { mutableStateOf(false) }
    val days = remember(sessions, absences, profile, year, month) {
        WorkBalance.calendarMonth(sessions, absences, profile, year, month)
    }

    Card(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            CalendarHeader(
                year = year,
                month = month,
                showLegend = showLegend,
                onMove = { months ->
                    val index = year * 12 + (month - 1) + months
                    onMonthChange(index / 12, index % 12 + 1)
                },
                onToday = { onSelect(today) },
                onToggleLegend = { showLegend = !showLegend }
            )
            if (showLegend) Legend()
            MonthGrid(days, today, selectedDate, onSelect, collapse)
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
    selectedDate: String,
    onSelect: (String) -> Unit,
    collapse: () -> Float
) {
    val isCompact by remember(collapse) { derivedStateOf { collapse() > 0.3f } }
    Row(Modifier.fillMaxWidth()) {
        val workDays = days.filter { it.isRegularWorkDay }.map { it.dayOfWeek }.toSet()
        listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So").forEachIndexed { index, label ->
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                        .copy(alpha = if (index + 1 in workDays) 1f else FREE_DAY_ALPHA)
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
                            isCompact = isCompact,
                            onClick = { onSelect(day.date) },
                            modifier = Modifier
                                .weight(1f)
                                .collapsingHeight(DAY_HEIGHT, COMPACT_DAY_HEIGHT, collapse)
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
    isCompact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier
) {
    val marks = day.marks()
    val shape = RoundedCornerShape(8.dp)
    // Free days step back unless there is something to see
    val isSubdued = !day.isRegularWorkDay && marks.isEmpty() && !isToday && !isSelected
    val description = "${TimeUtils.formatDateDisplay(day.date)}${if (isToday) ", heute" else ""}" +
        "${if (day.isRegularWorkDay) "" else ", kein Arbeitstag"}: " +
        day.details().joinToString()

    Box(
        modifier = modifier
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
        val number = @Composable {
            Text(
                day.date.takeLast(2).trimStart('0'),
                fontSize = 14.sp,
                lineHeight = 16.sp,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                color = LocalContentColor.current.copy(alpha = if (isSubdued) FREE_DAY_ALPHA else 1f)
            )
        }
        val letters = @Composable {
            if (marks.isNotEmpty()) {
                Text(
                    marks.joinToString("+") { it.letter },
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    letterSpacing = 0.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        if (isCompact) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                number()
                letters()
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                number()
                letters()
            }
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
